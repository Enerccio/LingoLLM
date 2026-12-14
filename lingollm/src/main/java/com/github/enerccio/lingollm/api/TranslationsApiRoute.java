package com.github.enerccio.lingollm.api;

import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiDocs;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.llm.commons.domain.security.model.ApiScope;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A call of LingoLLM's on the platform's HTTP API about a translation exercise of a language profile
 * ({@link TranslationsApi}); one bean per {@link Operation} in {@code services-config.xml}.
 */
public class TranslationsApiRoute implements ApiRoute {

    static final String TAG = "Translations";
    static final String TRANSLATION = "translation";

    private static final String ONE = "/languages/{" + LanguageApiRoute.PARAMETER + "}/translations/{" + TRANSLATION
            + "}";

    private static final String A_TRANSLATION = "The exercise: `uuid`, `topic`, `level`, `graded`, `score`,"
            + " `maxScore`, `summary`, `created` and `sentences` (`sentence` to translate, the learner's `answer`, and"
            + " once graded `verdict` CORRECT / PARTIAL / WRONG, `correction`, `explanation` and `sample`).";

    /** What the call does. */
    public enum Operation {
        GET(new ApiDocs.Route("GET", ONE, ApiScope.READ, TAG, "A translation exercise", A_TRANSLATION, false,
                ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT)),
        ANSWER(new ApiDocs.Route("PUT", ONE + "/answers", ApiScope.WRITE, TAG, "Keep the translations",
                "`{\"answers\": [\"...\", null]}` in the order of the sentences; 409 once the exercise is graded. "
                        + A_TRANSLATION, true, ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT)),
        GRADE(new ApiDocs.Route("POST", ONE + "/grade", ApiScope.WRITE, TAG, "Grade the translations",
                "Every sentence translated; `{\"model\": <AI uuid>}` optional. 409 while a sentence has no answer or once it is graded."
                        + " Answers 202 with the job. " + LessonsApiRoute.A_JOB, true, ApiDocs.Body.NONE,
                ApiDocs.Answer.OBJECT));

        final ApiDocs.Route route;

        Operation(ApiDocs.Route route) {
            this.route = route;
        }
    }

    @Autowired
    private TranslationsApi api;

    private final Operation operation;

    public TranslationsApiRoute(Operation operation) {
        this.operation = operation;
    }

    @Override
    public ApiDocs.Route route() {
        return operation.route;
    }

    @Override
    public Map<String, String> pathParameters() {
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put(LanguageApiRoute.PARAMETER, "The uuid of a language profile");
        parameters.put(TRANSLATION, "The uuid of a translation exercise of the profile");
        return parameters;
    }

    @Override
    public ApiResponse handle(ApiCall call) throws Exception {
        String profile = call.parameter(LanguageApiRoute.PARAMETER);
        String translation = call.parameter(TRANSLATION);
        byte[] body = call.request().body();
        return switch (operation) {
            case GET -> ApiResponse.json(200, api.get(profile, translation));
            case ANSWER -> ApiResponse.json(200, api.answer(profile, translation, body));
            case GRADE -> ApiResponse.json(202, api.grade(profile, translation, body));
        };
    }
}
