package com.github.enerccio.lingollm.api;

import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiDocs;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.llm.commons.domain.security.model.ApiScope;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * A call of LingoLLM's on the platform's HTTP API about the notes of a language profile ({@link NotesApi}); one bean
 * per {@link Operation} in {@code services-config.xml}.
 */
public class NotesApiRoute implements ApiRoute {

    static final String TAG = "Notes";
    static final String NOTE = "note";

    private static final String NOTES = "/languages/{" + LanguageApiRoute.PARAMETER + "}/notes";
    private static final String ONE_NOTE = NOTES + "/{" + NOTE + "}";

    private static final String FIELDS = NotesApi.FIELDS.entrySet().stream()
            .sorted(Map.Entry.comparingByKey())
            .map(entry -> "`" + entry.getKey() + "` " + entry.getValue())
            .collect(Collectors.joining("; "));

    private static final String A_NOTE = "A note has `uuid`, `title`, `category`, `text`, `forLessonPlanner` and"
            + " `created` / `modified` (ISO instants). 404 for a profile or note the user does not have.";

    /** What the call does. */
    public enum Operation {
        LIST(new ApiDocs.Route("GET", NOTES, ApiScope.READ, TAG, "The notes of a language profile",
                "The newest change first. " + A_NOTE, false, ApiDocs.Body.NONE, ApiDocs.Answer.ARRAY,
                Map.of("category", "Only the notes of the category: GRAMMAR, WORDS or OTHER"))),
        GET(new ApiDocs.Route("GET", ONE_NOTE, ApiScope.READ, TAG, "One note", A_NOTE, false, ApiDocs.Body.NONE,
                ApiDocs.Answer.OBJECT)),
        CREATE(new ApiDocs.Route("POST", NOTES, ApiScope.WRITE, TAG, "Write a note in a language profile",
                "The body is a JSON object with the fields: " + FIELDS + ". Answers 201 with the note.", true,
                ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT)),
        UPDATE(new ApiDocs.Route("PATCH", ONE_NOTE, ApiScope.WRITE, TAG, "Change a note",
                "The body is a JSON object with only the fields to change (null clears `text`): " + FIELDS
                        + ". The read-only fields may be sent back unchanged. Answers with the note.", true,
                ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT)),
        DELETE(new ApiDocs.Route("DELETE", ONE_NOTE, ApiScope.WRITE, TAG, "Delete a note",
                "To the trash. Answers `{\"uuid\": ..., \"deleted\": true}`.", true, ApiDocs.Body.NONE,
                ApiDocs.Answer.OBJECT));

        final ApiDocs.Route route;

        Operation(ApiDocs.Route route) {
            this.route = route;
        }
    }

    @Autowired
    private NotesApi api;

    private final Operation operation;

    public NotesApiRoute(Operation operation) {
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
        if (operation.route.path().contains("{" + NOTE + "}")) {
            parameters.put(NOTE, "The uuid of a note of the profile");
        }
        return parameters;
    }

    @Override
    public ApiResponse handle(ApiCall call) throws Exception {
        String profile = call.parameter(LanguageApiRoute.PARAMETER);
        String note = call.parameter(NOTE);
        return switch (operation) {
            case LIST -> ApiResponse.json(200, api.list(profile, call.request().query("category")));
            case GET -> ApiResponse.json(200, api.get(profile, note));
            case CREATE -> ApiResponse.json(201, api.create(profile, call.request().body()));
            case UPDATE -> ApiResponse.json(200, api.update(profile, note, call.request().body()));
            case DELETE -> ApiResponse.json(200, api.delete(profile, note));
        };
    }
}
