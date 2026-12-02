package com.github.enerccio.lingollm.api;

import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiDocs;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.llm.commons.domain.security.model.ApiScope;
import com.github.enerccio.lingollm.domain.service.LearningUsageService;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * A call of LingoLLM's on the platform's HTTP API about the language profiles ({@link LanguageProfilesApi}); one bean
 * per {@link Operation} in {@code services-config.xml}.
 */
public class LanguageApiRoute implements ApiRoute {

    static final String TAG = "Language profiles";
    static final String PARAMETER = "language";

    private static final String FIELDS = LanguageProfilesApi.FIELDS.entrySet().stream()
            .sorted(Map.Entry.comparingByKey())
            .map(entry -> "`" + entry.getKey() + "` " + entry.getValue())
            .collect(Collectors.joining("; "));

    private static final String PROFILE = "A profile has `uuid`, `template`, `name`, `note`, `level`, `levelDetails`,"
            + " `model`, `models` (the model of each task, null for the model of the profile), `studyRepeatFailed`, `studyNewCards`, `kanaInput` (null for other than Japanese), `lastUsed` (the"
            + " profile the UI opens at login) and `created` / `modified` (ISO instants).";

    private static final String COUNTS = "The counts of a day or a period: `logins`, `lessons` (finished),"
            + " `reviews` (`right`, `wrong`, `total` of the graded answers), `reviewsBySource` (`STUDY`, `LESSON`,"
            + " `RANDOM_TEST`) and `reviewsByType` (`WORD`, `GLYPH`, `GRAMMAR`) with the same counts, `learned`"
            + " (`started`: items answered for the first time, `levelUps`, `levelDowns`, `burned`), `srsChanges`"
            + " (`total`, `words`, `grammar`, `glyphs` by script), `tests` (started), `stories` (written) and"
            + " `chatMessages` (written by the learner). Days are the server's.";

    private static final Map<String, String> DAYS_QUERY = Map.of("days",
            "How many days up to today, 1 to " + LearningUsageService.MAX_DAYS + " (default "
                    + LanguageProfilesApi.DEFAULT_USAGE_DAYS + ")");

    /** What the call does. */
    public enum Operation {
        TEMPLATES(new ApiDocs.Route("GET", "/language-templates", ApiScope.READ, TAG,
                "The languages a profile can be made for",
                "Each with its `id` (the `template` of a profile) and its `name`.", false, ApiDocs.Body.NONE,
                ApiDocs.Answer.ARRAY)),
        LIST(new ApiDocs.Route("GET", "/languages", ApiScope.READ, TAG, "The language profiles of the user",
                PROFILE, false, ApiDocs.Body.NONE, ApiDocs.Answer.ARRAY)),
        GET(new ApiDocs.Route("GET", "/languages/{" + PARAMETER + "}", ApiScope.READ, TAG, "One language profile",
                PROFILE + " 404 for a profile the user does not have.", false, ApiDocs.Body.NONE,
                ApiDocs.Answer.OBJECT)),
        CREATE(new ApiDocs.Route("POST", "/languages", ApiScope.WRITE, TAG, "Make a language profile",
                "The body is a JSON object with `template` (an `id` of `/language-templates`) and the fields to set: "
                        + FIELDS + ". Answers 201 with the profile.", true, ApiDocs.Body.NONE,
                ApiDocs.Answer.OBJECT)),
        UPDATE(new ApiDocs.Route("PATCH", "/languages/{" + PARAMETER + "}", ApiScope.WRITE, TAG,
                "Change a language profile",
                "The body is a JSON object with only the fields to change (null clears one): " + FIELDS
                        + ". The read-only fields may be sent back unchanged; the template can't change. Answers with"
                        + " the profile.", true, ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT)),
        DELETE(new ApiDocs.Route("DELETE", "/languages/{" + PARAMETER + "}", ApiScope.WRITE, TAG,
                "Delete a language profile",
                "With everything that belongs to it (lessons, tests, words, grammar, decks, notes, statistics), to the"
                        + " trash. Answers `{\"uuid\": ..., \"deleted\": true}`.", true, ApiDocs.Body.NONE,
                ApiDocs.Answer.OBJECT)),
        USAGE(new ApiDocs.Route("GET", "/usage", ApiScope.READ, TAG, "What the learner did, day by day",
                "Over all the profiles: `from`, `to`, `totals`, `profiles` (each `uuid`, `template`, `name`,"
                        + " `loginStreak` and its `totals`) and `days` (oldest first, every day of the period: the"
                        + " sums, `day` and under `profiles` the profiles used that day, each with its `uuid`). " + COUNTS,
                false, ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT, DAYS_QUERY)),
        PROFILE_USAGE(new ApiDocs.Route("GET", "/languages/{" + PARAMETER + "}/usage", ApiScope.READ, TAG,
                "What the learner did in one profile, day by day",
                "`profile` (`uuid`, `template`, `name`), `from`, `to`, `loginStreak`, `totals` and `days` (oldest first,"
                        + " every day of the period, each with its `day`). " + COUNTS, false, ApiDocs.Body.NONE,
                ApiDocs.Answer.OBJECT, DAYS_QUERY));

        final ApiDocs.Route route;

        Operation(ApiDocs.Route route) {
            this.route = route;
        }
    }

    @Autowired
    private LanguageProfilesApi api;

    private final Operation operation;

    public LanguageApiRoute(Operation operation) {
        this.operation = operation;
    }

    @Override
    public ApiDocs.Route route() {
        return operation.route;
    }

    @Override
    public Map<String, String> pathParameters() {
        return operation.route.path().contains("{" + PARAMETER + "}")
                ? Map.of(PARAMETER, "The uuid of a language profile") : Map.of();
    }

    @Override
    public ApiResponse handle(ApiCall call) throws Exception {
        String uuid = call.parameter(PARAMETER);
        return switch (operation) {
            case TEMPLATES -> ApiResponse.json(200, api.templates());
            case LIST -> ApiResponse.json(200, api.list());
            case GET -> ApiResponse.json(200, api.get(uuid));
            case CREATE -> ApiResponse.json(201, api.create(call.request().body()));
            case UPDATE -> ApiResponse.json(200, api.update(uuid, call.request().body()));
            case DELETE -> ApiResponse.json(200, api.delete(uuid));
            case USAGE -> ApiResponse.json(200, api.usage(call.request().query("days")));
            case PROFILE_USAGE -> ApiResponse.json(200, api.usage(uuid, call.request().query("days")));
        };
    }
}
