package com.github.enerccio.lingollm.api;

import com.github.enerccio.llm.commons.api.ApiCall;
import com.github.enerccio.llm.commons.api.ApiDocs;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.api.ApiRoute;
import com.github.enerccio.llm.commons.domain.security.model.ApiScope;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

/**
 * A call of LingoLLM's on the platform's HTTP API about studying the cards of a language profile ({@link StudyApi});
 * one bean per {@link Operation} in {@code services-config.xml}.
 */
public class StudyApiRoute implements ApiRoute {

    static final String TAG = "Study";

    private static final String STUDY = "/languages/{" + LanguageApiRoute.PARAMETER + "}/study";

    private static final String A_CARD = "A card has `id` (what an answer names), `type` (WORD, GLYPH, GRAMMAR), `script`,"
            + " `direction`, `copy`, `item` (the uuid of a stored item), `kind` and `prompt` (texts in the user's language),"
            + " `front` and `back` (lines; the first is big), `level`, `levelLabel`, `before` (`level`, `nextReview`,"
            + " `lastReviewed`: what an undo puts back) and for grammar `grammar` (`name`, `reading`, `meaning`, `clue`,"
            + " `explanation` in Markdown, `sentences` for a typed review: `segments` with the `blank` parts, `answer`,"
            + " `translation` cut at its bold parts, `hint`, `reading`, `cue`, `alternatives`, `nearMisses`).";

    /** What the call does. */
    public enum Operation {
        BATCHES(new ApiDocs.Route("GET", STUDY, ApiScope.READ, TAG, "What can be studied now",
                "`newCards` (the new cards of a session) and `decks`: first All due cards (`deck` null), then every deck,"
                        + " each with `name`, `cards`, `review` (the cards reviewed before that are due) and `learn` (the"
                        + " cards never reviewed, at most `newCards` new ones): what a session of each set takes now;"
                        + " `due` and `new` are the same numbers.", false,
                ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT)),
        SESSION(new ApiDocs.Route("GET", STUDY + "/session", ApiScope.READ, TAG, "A study session",
                "The cards of a session of the deck (All due cards without `deck`) and the set (`set`: `learn` the cards"
                        + " never reviewed, `review` those reviewed before that are due, both without it) in its order with"
                        + " at most the new cards of a session: `name`, `set`, `repeatFailed`, `kanaInput` (and `kanaTable`, romaji to hiragana),"
                        + " `cards`. " + A_CARD + " The phone runs the session itself and sends the grades.", false,
                ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT, Map.of("deck", "The uuid of a deck of the profile",
                "set", "`learn` or `review`; both without it"))),
        ANSWER(new ApiDocs.Route("POST", STUDY + "/answers", ApiScope.WRITE, TAG, "Grade studied cards",
                "`{\"answers\": [{\"id\": ..., \"card\": ..., \"grade\": \"NORMAL\", \"answered\": ...}]}`: the first answer"
                        + " of each card of a session (FAIL, HARD, NORMAL, EASY), at most " + StudyApi.MAX_ANSWERS
                        + ", graded in their order. `id` is the phone's own (no spaces, at most 64 characters): an"
                        + " answer sent again is a `duplicate`. Answers `answers` with `id`, `status` (`graded` with"
                        + " `before` and `after`, `duplicate`, `unknown`).", true, ApiDocs.Body.NONE,
                ApiDocs.Answer.OBJECT)),
        UNDO(new ApiDocs.Route("POST", STUDY + "/undo", ApiScope.WRITE, TAG, "Take a grade back",
                "`{\"card\": ..., \"before\": {\"level\": ..., \"nextReview\": ..., \"lastReviewed\": ...}}`: the level and"
                        + " schedule are put back and the newest review of the card is forgotten. Answers `card` and"
                        + " `level`.", true, ApiDocs.Body.NONE, ApiDocs.Answer.OBJECT));

        final ApiDocs.Route route;

        Operation(ApiDocs.Route route) {
            this.route = route;
        }
    }

    @Autowired
    private StudyApi api;

    private final Operation operation;

    public StudyApiRoute(Operation operation) {
        this.operation = operation;
    }

    @Override
    public ApiDocs.Route route() {
        return operation.route;
    }

    @Override
    public Map<String, String> pathParameters() {
        return Map.of(LanguageApiRoute.PARAMETER, "The uuid of a language profile");
    }

    @Override
    public ApiResponse handle(ApiCall call) throws Exception {
        String profile = call.parameter(LanguageApiRoute.PARAMETER);
        return switch (operation) {
            case BATCHES -> ApiResponse.json(200, api.batches(profile));
            case SESSION -> ApiResponse.json(200, api.session(profile, call.request().query("deck"),
                    call.request().query("set")));
            case ANSWER -> ApiResponse.json(200, api.answer(profile, call.request().body()));
            case UNDO -> ApiResponse.json(200, api.undo(profile, call.request().body()));
        };
    }
}
