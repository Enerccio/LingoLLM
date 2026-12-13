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
 * A call of LingoLLM's on the platform's HTTP API about the lessons of a language profile ({@link LessonsApi}); one
 * bean per {@link Operation} in {@code services-config.xml}.
 */
public class LessonsApiRoute implements ApiRoute {

    static final String TAG = "Lessons";
    static final String LESSON = "lesson";
    static final String JOB = "job";

    private static final String LESSONS = "/languages/{" + LanguageApiRoute.PARAMETER + "}/lessons";
    private static final String ONE_LESSON = LESSONS + "/{" + LESSON + "}";
    private static final String ONE_JOB = "/languages/{" + LanguageApiRoute.PARAMETER + "}/lesson-jobs/{" + JOB + "}";

    static final String A_JOB = "A job has `id`, `type` (WRITE, JUDGE, TOPIC, REPORT, GRADE), `state` (working,"
            + " done, failed, cancelled), `done` / `total` (exercises written), `lesson` (its uuid once known),"
            + " `subject` (the topic or translation of a TOPIC, REPORT or GRADE job) and `error`.";

    /** What the call does. */
    public enum Operation {
        LIST(new ApiDocs.Route("GET", LESSONS, ApiScope.READ, TAG, "The lessons of a language profile",
                "`today` (the uuid of today's lesson or null), `nextKind` (DAILY or EXTRA), `mistakes` (items to"
                        + " practise again) and `lessons`, newest first: `uuid`, `title`, `kind`, `kindLabel`, `day`,"
                        + " `finished`, `items`, `created`.", false, ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT)),
        GET(new ApiDocs.Route("GET", ONE_LESSON, ApiScope.READ, TAG, "One lesson",
                "As in the list, with `explanation` (Markdown), `itemList` (`type`, `role` NEW / REVIEW, `name`,"
                        + " `reading`, `meaning`, `outcome` once finished), `exercises` (`groups` and `questions`: `uuid`,"
                        + " `group`, `kind` SINGLE / MULTIPLE / ORDER / WRITING / UNSUPPORTED, `instructions`, `passage`,"
                        + " `target`, `choices` and `segments` with their `index`, the recorded `answer` and `dontKnow`,"
                        + " `result` once judged: `verdict`, `feedback`, `correct`, `yours`, `gradedBy` SERVER / LLM) and `attempt` (`finished`, `judged`, `score`, `maxScore`, `correct`,"
                        + " `partial`, `summary`).", false, ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT)),
        WRITE(new ApiDocs.Route("POST", LESSONS, ApiScope.WRITE, TAG, "Write a lesson",
                "`{\"kind\": \"NEXT\" | \"MISTAKES\" | \"PRACTICE\", \"source\": <lesson uuid for PRACTICE>, \"focus\": ...,"
                        + " \"model\": <AI uuid>}`, all optional. The model writes it in a minute or two: answers 202"
                        + " with the job. 409 when there is nothing to learn or no model to use. " + A_JOB, true,
                ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT)),
        ANSWER(new ApiDocs.Route("PUT", ONE_LESSON + "/answers", ApiScope.WRITE, TAG, "Record answers of the exercises",
                "`{\"answers\": [{\"question\": <uuid>, \"answer\": ..., \"dontKnow\": false}]}` into the attempt that"
                        + " is not finished (a new one after a finished attempt). Answers the lesson.", true,
                ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT)),
        FINISH(new ApiDocs.Route("POST", ONE_LESSON + "/finish", ApiScope.WRITE, TAG, "Finish the exercises",
                "Finishes the attempt and has it judged (written answers by the model, `{\"model\": <AI uuid>}` is"
                        + " optional); the first judged attempt finishes the lesson and reviews its items. Answers the"
                        + " job. " + A_JOB, true, ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT)),
        CHECK(new ApiDocs.Route("POST", ONE_LESSON + "/check", ApiScope.WRITE, TAG, "Record and check one answer",
                "`{\"question\": <uuid>, \"answer\": ..., \"dontKnow\": false}` into the open attempt; answers"
                        + " `verdict` at once (CORRECT, PARTIAL, WRONG; null for a written answer, which the model judges"
                        + " when the exercises are finished), `correct`, `yours` and `otherOrders` (a wrong word order"
                        + " that may still be right).", true, ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT)),
        JOB(new ApiDocs.Route("GET", ONE_JOB, ApiScope.READ, TAG, "A job", A_JOB, false, ApiDocs.Body.NONE,
                ApiDocs.Answer.OBJECT)),
        CANCEL(new ApiDocs.Route("DELETE", ONE_JOB, ApiScope.WRITE, TAG, "Stop a job", A_JOB, true,
                ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT));

        final ApiDocs.Route route;

        Operation(ApiDocs.Route route) {
            this.route = route;
        }
    }

    @Autowired
    private LessonsApi api;

    private final Operation operation;

    public LessonsApiRoute(Operation operation) {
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
        if (operation.route.path().contains("{" + LESSON + "}")) {
            parameters.put(LESSON, "The uuid of a lesson of the profile");
        }
        if (operation.route.path().contains("{" + JOB + "}")) {
            parameters.put(JOB, "The id of a job");
        }
        return parameters;
    }

    @Override
    public ApiResponse handle(ApiCall call) throws Exception {
        String profile = call.parameter(LanguageApiRoute.PARAMETER);
        String lesson = call.parameter(LESSON);
        String job = call.parameter(JOB);
        byte[] body = call.request().body();
        return switch (operation) {
            case LIST -> ApiResponse.json(200, api.list(profile));
            case GET -> ApiResponse.json(200, api.get(profile, lesson));
            case WRITE -> ApiResponse.json(202, api.write(profile, body));
            case ANSWER -> ApiResponse.json(200, api.answer(profile, lesson, body));
            case FINISH -> ApiResponse.json(202, api.finish(profile, lesson, body));
            case CHECK -> ApiResponse.json(200, api.check(profile, lesson, body));
            case JOB -> ApiResponse.json(200, api.job(profile, job));
            case CANCEL -> ApiResponse.json(200, api.cancel(profile, job));
        };
    }
}
