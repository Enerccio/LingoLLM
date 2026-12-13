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
 * A call of LingoLLM's on the platform's HTTP API about the topics of a language profile ({@link TopicsApi}); one bean
 * per {@link Operation} in {@code services-config.xml}.
 */
public class TopicsApiRoute implements ApiRoute {

    static final String TAG = "Topics";
    static final String TOPIC = "topic";

    private static final String TOPICS = "/languages/{" + LanguageApiRoute.PARAMETER + "}/topics";
    private static final String ONE_TOPIC = TOPICS + "/{" + TOPIC + "}";

    private static final String A_TOPIC = "The topic: `uuid`, `title`, `focus`, `lessons` (of the plan), `lesson` (the"
            + " index the learner is at), `finished`, `status` (LESSON, WAITING, FAILED, FINISHED), `progress` (0 to 1),"
            + " `step` (the current index into `steps`), `error`, `overnight`, `steps` (`kind` PART / EXERCISES /"
            + " REVIEW / TRANSLATE / WAITING / DONE, `lesson`, `section`, `finishesLesson`, `progress`), `parts` (`title`,"
            + " `goal` and, once written, `lesson` (uuid), `lessonTitle`, `finished`, `score`, `maxScore`, `reviews`,"
            + " `translation` (uuid), `sections` with `title`, `text` (Markdown) and `questions` (uuids)) and `report`"
            + " (`summary`, `strengths`, `weaknesses`, `repeat`, `nextTopic`) once written.";

    /** What the call does. */
    public enum Operation {
        LIST(new ApiDocs.Route("GET", TOPICS, ApiScope.READ, TAG, "The topics of a language profile",
                "`maxLessons` and `topics`, unfinished first: `uuid`, `title`, `focus`, `lessons`, `lesson`, `finished`,"
                        + " `status`, `progress`, `created`.", false, ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT)),
        GET(new ApiDocs.Route("GET", ONE_TOPIC, ApiScope.READ, TAG, "One topic", A_TOPIC, false, ApiDocs.Body.NONE,
                ApiDocs.Answer.OBJECT)),
        CREATE(new ApiDocs.Route("POST", TOPICS, ApiScope.WRITE, TAG, "Plan a topic",
                "`{\"focus\": ..., \"lessons\": 1-5, \"model\": <AI uuid>}`: the model plans the lessons and writes the"
                        + " first. Answers 202 with the job (`subject`: the topic once planned). "
                        + LessonsApiRoute.A_JOB, true, ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT)),
        ADVANCE(new ApiDocs.Route("POST", ONE_TOPIC + "/advance", ApiScope.WRITE, TAG, "Move on to the next step",
                "`{\"step\": n}`, the step after the current one; a step already reached changes nothing. Answers the"
                        + " topic. The exercises of a step are answered with the lesson's `check` call and the last ones"
                        + " of a lesson judged with its `finish`.", true, ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT)),
        REVIEW(new ApiDocs.Route("GET", ONE_TOPIC + "/review", ApiScope.READ, TAG, "The cards to review after a lesson",
                "`?lesson=` the index of the lesson in the plan (the current step's when not given): a study session"
                        + " (as `study/session`) of a few due cards of earlier lessons and topics, graded with"
                        + " `study/answers`.", false, ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT)),
        WRITE(new ApiDocs.Route("POST", ONE_TOPIC + "/write", ApiScope.WRITE, TAG, "Write the next lesson now",
                "Instead of overnight; `{\"model\": <AI uuid>}` optional. 409 when no lesson is needed. Answers 202"
                        + " with the job. " + LessonsApiRoute.A_JOB, true, ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT)),
        REPORT(new ApiDocs.Route("POST", ONE_TOPIC + "/report", ApiScope.WRITE, TAG, "Write the report",
                "Of a finished topic (again); `{\"model\": <AI uuid>}` optional. Answers 202 with the job. "
                        + LessonsApiRoute.A_JOB, true, ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT));

        final ApiDocs.Route route;

        Operation(ApiDocs.Route route) {
            this.route = route;
        }
    }

    @Autowired
    private TopicsApi api;

    private final Operation operation;

    public TopicsApiRoute(Operation operation) {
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
        if (operation.route.path().contains("{" + TOPIC + "}")) {
            parameters.put(TOPIC, "The uuid of a topic of the profile");
        }
        return parameters;
    }

    @Override
    public ApiResponse handle(ApiCall call) throws Exception {
        String profile = call.parameter(LanguageApiRoute.PARAMETER);
        String topic = call.parameter(TOPIC);
        byte[] body = call.request().body();
        return switch (operation) {
            case LIST -> ApiResponse.json(200, api.list(profile));
            case GET -> ApiResponse.json(200, api.get(profile, topic));
            case CREATE -> ApiResponse.json(202, api.create(profile, body));
            case ADVANCE -> ApiResponse.json(200, api.advance(profile, topic, body));
            case REVIEW -> ApiResponse.json(200, api.review(profile, topic, call.request().query("lesson")));
            case WRITE -> ApiResponse.json(202, api.write(profile, topic, body));
            case REPORT -> ApiResponse.json(202, api.report(profile, topic, body));
        };
    }
}
