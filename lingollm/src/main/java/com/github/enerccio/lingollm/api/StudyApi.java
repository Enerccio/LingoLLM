package com.github.enerccio.lingollm.api;

import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.StudyGrade;
import com.github.enerccio.lingollm.domain.collections.StudySet;
import com.github.enerccio.lingollm.domain.model.GrammarSentence;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.domain.service.StudyService.StudyCounts;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.dto.SrsState;
import com.github.enerccio.lingollm.domain.service.dto.StudyCardOrder;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.dialogs.StudyDialog;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.KanaInput;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.RomajiKana;
import com.github.enerccio.lingollm.ui.workspace.LanguageUIBase;
import com.github.enerccio.lingollm.ui.workspace.StudyCards;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.loc.Localization;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * The Study tab over the HTTP API ({@link StudyApiRoute}), made for a phone that studies without a connection: it
 * fetches a whole session (every card with its question, answer, grammar sentences and definition), runs it by itself
 * (the order, failed cards coming again, undo, the checks of typed grammar answers) and sends the grades back in
 * batches, each answer with an id of its own so an answer sent twice is graded once.
 * <p>
 * A card is named by its {@code id}: a copy with its own progress by its uuid, else by the key of its item and way
 * ({@link DeckCard#getKey()}), both Base64 (URL-safe) so the id is plain text. An answer finds its card among
 * {@link StudyService#allCards} at the time it arrives; the schedule of the next review starts then, not when it was
 * given on the phone.
 */
public class StudyApi {

    /** How many answer ids a profile remembers ({@link Language#getSyncedAnswers()}). */
    static final int SYNCED_ANSWERS = 300;

    /** The most answers one call may send. */
    static final int MAX_ANSWERS = 500;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private DeckService deckService;

    @Autowired
    private StudyService studyService;

    @Autowired
    private WordService wordService;

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private Localization loc;

    /** The language profile of the call (the session's, as the language selector sets it in the UI). */
    @Autowired
    private Language currentLanguage;

    /** The decks to study and <i>All due cards</i> with what a session takes now. */
    public JsonObject batches(String profileUuid) throws Exception {
        Language profile = profile(profileUuid);
        StudyCards studyCards = studyCards(profile);
        Date now = studyService.now();
        int newCards = studyService.newCardLimit(profile);
        JsonArray decks = new JsonArray();
        List<SrsReview> deckCards = studyCards.allDeckCards();
        List<SrsReview> all = studyService.allCards(profile, deckCards, now);
        decks.add(batch(null, loc.getValue(LL_L.LABEL_ALL_DUE_CARDS), all, now, newCards));
        for (Deck deck : deckService.findAllForUser(profile)) {
            decks.add(batch(deck, deck.getName(), studyCards.cards(deck), now, newCards));
        }
        JsonObject json = new JsonObject();
        json.addProperty("newCards", newCards);
        json.add("decks", decks);
        return json;
    }

    private JsonObject batch(Deck deck, String name, List<SrsReview> cards, Date now, int newCards) {
        StudyCounts counts = studyService.count(cards, now, newCards);
        JsonObject json = new JsonObject();
        json.addProperty("deck", deck == null ? null : deck.getUuid());
        json.addProperty("name", name);
        json.addProperty("cards", cards.size());
        json.addProperty("review", counts.review());
        json.addProperty("learn", counts.learn());
        // the names of older apps
        json.addProperty("due", counts.review());
        json.addProperty("new", counts.learn());
        return json;
    }

    /**
     * A session of the deck (of <i>All due cards</i> without one): its cards of the set ({@code learn}: never reviewed,
     * {@code review}: reviewed before and due, none: both) in the order of the deck or profile with at most the new
     * cards of a session, whether failed cards come again and what the phone needs to show them.
     */
    public JsonObject session(String profileUuid, String deckUuid, String setName) throws Exception {
        StudySet set = studySet(setName);
        Language profile = profile(profileUuid);
        StudyCards studyCards = studyCards(profile);
        Date now = studyService.now();
        String name;
        boolean repeat;
        List<SrsReview> all;
        StudyCardOrder order;
        if (StringUtils.isBlank(deckUuid)) {
            name = loc.getValue(LL_L.LABEL_ALL_DUE_CARDS);
            repeat = studyService.isRepeatFailedByDefault(profile);
            all = studyService.allCards(profile, studyCards.allDeckCards(), now);
            order = StudyCardOrder.of(profile);
        } else {
            Deck deck = deckService.findForUser(deckUuid);
            if (deck == null || deck.isDeleted() || deck.getLanguage() == null
                    || !Objects.equals(deck.getLanguage().getId(), profile.getId())) {
                throw new ApiException(404, "No such deck");
            }
            name = deck.getName();
            repeat = studyService.isRepeatFailed(deck);
            all = studyCards.cards(deck);
            order = StudyCardOrder.of(deck);
        }
        List<SrsReview> cards = studyService.sessionCards(profile, all, now, studyService.newCardLimit(profile), order,
                set);
        boolean onHiragana = profile.isOnyomiInHiragana();
        JsonArray array = new JsonArray();
        for (SrsReview card : cards) {
            array.add(card(card, onHiragana));
        }
        JsonObject json = new JsonObject();
        json.addProperty("deck", StringUtils.trimToNull(deckUuid));
        json.addProperty("set", set == null ? null : set.name().toLowerCase(Locale.ROOT));
        json.addProperty("name", name);
        json.addProperty("repeatFailed", repeat);
        json.addProperty("kanaInput", KanaInput.isOn(profile));
        if (KanaInput.isOn(profile)) {
            // romaji to hiragana, the table the browser's kana input uses
            json.add("kanaTable", RomajiKana.tableJson());
        }
        json.addProperty("created", LanguageProfilesApi.instant(now));
        json.add("cards", array);
        return json;
    }

    /**
     * Grades the answers in their order: {@code {"answers": [{"id": <answer id>, "card": <card id>, "grade": "NORMAL",
     * "answered": <ISO instant>}]}}. An answer whose id was graded before is a {@code duplicate}, one whose card is not
     * there any more {@code unknown}; the others are {@code graded}, with the level before and after.
     */
    public JsonObject answer(String profileUuid, byte[] body) throws Exception {
        Language profile = profile(profileUuid);
        JsonObject json = LanguageProfilesApi.parse(body);
        JsonElement answers = json.get("answers");
        if (answers == null || !answers.isJsonArray()) {
            throw new IllegalArgumentException("answers must be a list");
        }
        if (answers.getAsJsonArray().size() > MAX_ANSWERS) {
            throw new IllegalArgumentException("At most " + MAX_ANSWERS + " answers in one call");
        }
        record Answer(String id, String card, StudyGrade grade) {
        }
        List<Answer> parsed = new ArrayList<>();
        for (JsonElement element : answers.getAsJsonArray()) {
            if (!element.isJsonObject()) {
                throw new IllegalArgumentException("An answer must be an object");
            }
            JsonObject answer = element.getAsJsonObject();
            String id = StringUtils.trimToNull(LanguageProfilesApi.string(answer.get("id"), "id"));
            String card = StringUtils.trimToNull(LanguageProfilesApi.string(answer.get("card"), "card"));
            String grade = LanguageProfilesApi.string(answer.get("grade"), "grade");
            if (id == null || card == null || grade == null) {
                throw new IllegalArgumentException("An answer needs id, card and grade");
            }
            if (id.length() > 64 || id.contains(" ")) {
                throw new IllegalArgumentException("Not an answer id: " + id);
            }
            if (answer.has("answered")) {
                instant(answer.get("answered"));
            }
            parsed.add(new Answer(id, card, grade(grade)));
        }

        Deque<String> synced = new ArrayDeque<>(syncedAnswers(profile));
        Map<String, SrsReview> cards = cardsById(profile);
        JsonArray results = new JsonArray();
        for (Answer answer : parsed) {
            JsonObject result = new JsonObject();
            result.addProperty("id", answer.id());
            if (synced.contains(answer.id())) {
                result.addProperty("status", "duplicate");
            } else {
                SrsReview card = cards.get(answer.card());
                if (card == null) {
                    result.addProperty("status", "unknown");
                } else {
                    SrsLevel before = card.level();
                    SrsReview saved = studyService.grade(profile, card, answer.grade());
                    // the other way of the same word, a default stored by this grade: the next answer finds it saved
                    cards.replaceAll((key, other) -> other.item() == card.item() && !other.isCopy()
                            ? new SrsReview(saved.item(), other.direction()) : other);
                    if (card.isCopy()) {
                        cards.put(answer.card(), saved);
                    }
                    result.addProperty("status", "graded");
                    result.addProperty("before", before.name());
                    result.addProperty("after", saved.level().name());
                }
                synced.addLast(answer.id());
                while (synced.size() > SYNCED_ANSWERS) {
                    synced.removeFirst();
                }
            }
            results.add(result);
        }
        Language loaded = languageService.find(profile.getId());
        loaded.setSyncedAnswers(String.join(" ", synced));
        languageService.save(loaded);
        JsonObject reply = new JsonObject();
        reply.add("answers", results);
        return reply;
    }

    /**
     * Takes a grade back: {@code {"card": <card id>, "before": {"level": ..., "nextReview": ..., "lastReviewed": ...}}}
     * (the card's state as the session got it, or as the answer left it before). The level and schedule are put back
     * and the newest record of the card in the review history is deleted.
     */
    public JsonObject undo(String profileUuid, byte[] body) throws Exception {
        Language profile = profile(profileUuid);
        JsonObject json = LanguageProfilesApi.parse(body);
        String id = StringUtils.trimToNull(LanguageProfilesApi.string(json.get("card"), "card"));
        JsonElement before = json.get("before");
        if (id == null || before == null || !before.isJsonObject()) {
            throw new IllegalArgumentException("card and before are required");
        }
        JsonObject state = before.getAsJsonObject();
        SrsLevel level = level(LanguageProfilesApi.string(state.get("level"), "level"));
        Date nextReview = date(state.get("nextReview"));
        Date lastReviewed = date(state.get("lastReviewed"));
        SrsReview card = cardsById(profile).get(id);
        if (card == null) {
            // graded since, so no longer due: one of the stored items
            card = storedCard(profile, id);
        }
        if (card == null) {
            throw new ApiException(404, "No such card");
        }
        SrsReview saved = studyService.undo(profile, card, new SrsState(level, nextReview, lastReviewed));
        JsonObject reply = new JsonObject();
        reply.addProperty("card", id);
        reply.addProperty("level", saved.level().name());
        return reply;
    }

    /** The set a session asks for ({@code learn}, {@code review}), {@code null} for both. */
    static StudySet studySet(String name) {
        if (StringUtils.isBlank(name)) {
            return null;
        }
        try {
            return StudySet.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Not a set of cards: " + name);
        }
    }

    /** Every card of the profile an answer can be about, by its id. */
    private Map<String, SrsReview> cardsById(Language profile) throws Exception {
        Map<String, SrsReview> cards = new LinkedHashMap<>();
        for (SrsReview card : studyService.allCards(profile, studyCards(profile).allDeckCards(), studyService.now())) {
            cards.putIfAbsent(id(card), card);
        }
        return cards;
    }

    /** The stored word, glyph or grammar point of the profile the id names (forward or reverse), null when none. */
    private SrsReview storedCard(Language profile, String id) throws Exception {
        List<SrsEntity> items = new ArrayList<>();
        items.addAll(wordService.findAllForUser(profile));
        items.addAll(glyphService.findAllForUser(profile));
        items.addAll(grammarService.findAllForUser(profile));
        for (SrsEntity item : items) {
            for (SrsDirection direction : item.isReversible() ? SrsDirection.values()
                    : new SrsDirection[]{SrsDirection.FORWARD}) {
                SrsReview card = new SrsReview(item, direction);
                if (id.equals(id(card))) {
                    return card;
                }
            }
        }
        return null;
    }

    private StudyCards studyCards(Language profile) {
        LanguageUIBase owner = (LanguageUIBase) profile.getLanguage().create(null);
        owner.setLanguage(profile);
        return new StudyCards(owner);
    }

    /** The card as the phone shows it. */
    JsonObject card(SrsReview card, boolean onHiragana) {
        SrsEntity item = card.item();
        JsonObject json = new JsonObject();
        json.addProperty("id", id(card));
        String type = switch (item) {
            case Word _ -> "WORD";
            case Glyph _ -> "GLYPH";
            default -> "GRAMMAR";
        };
        json.addProperty("type", type);
        if (item instanceof Glyph glyph && glyph.getScript() != null) {
            json.addProperty("script", glyph.getScript().name());
        }
        json.addProperty("direction", card.direction().name());
        json.addProperty("copy", card.isCopy());
        json.addProperty("item", item.getUuid() == null || item.getId() == null ? null : item.getUuid());
        json.addProperty("kind", kind(card));
        json.addProperty("prompt", loc.getValue(StudyDialog.prompt(card)));
        json.add("front", strings(StudyDialog.front(card, onHiragana)));
        json.add("back", strings(StudyDialog.back(card, onHiragana)));
        json.addProperty("level", card.level().name());
        json.addProperty("levelLabel", loc.getValue(card.level().getLabel()));
        JsonObject before = new JsonObject();
        before.addProperty("level", card.level().name());
        before.addProperty("nextReview", LanguageProfilesApi.instant(card.due()));
        before.addProperty("lastReviewed", LanguageProfilesApi.instant(card.lastReviewed()));
        json.add("before", before);
        if (item instanceof Grammar grammar) {
            json.add("grammar", grammar(grammar));
        }
        return json;
    }

    private String kind(SrsReview card) {
        String what = switch (card.item()) {
            case Glyph glyph -> glyph.getScript() == null ? loc.getValue(LL_L.ENUM_DOMAIN_GLYPH)
                    : loc.getValue(glyph.getScript().getLabel());
            case Word _ -> loc.getValue(LL_L.ENUM_DOMAIN_WORD);
            default -> loc.getValue(LL_L.ENUM_DOMAIN_GRAMMAR);
        };
        return card.item().isReversible() ? what + " · " + loc.getValue(card.direction().getLabel()) : what;
    }

    /** A grammar point with its article and the sentences of a typed review (only those that can be shown). */
    static JsonObject grammar(Grammar grammar) {
        JsonObject json = new JsonObject();
        json.addProperty("name", grammar.getName());
        json.addProperty("reading", StringUtils.trimToNull(StudyDialog.reading(grammar, false)));
        json.addProperty("meaning", StringUtils.trimToNull(grammar.getMeaning()));
        json.addProperty("clue", StringUtils.trimToNull(grammar.getClue()));
        json.addProperty("explanation", StringUtils.trimToNull(grammar.getExplanation()));
        JsonArray sentences = new JsonArray();
        for (GrammarSentence sentence : grammar.getSentences()) {
            if (sentence.isValid()) {
                sentences.add(sentence(sentence));
            }
        }
        json.add("sentences", sentences);
        return json;
    }

    static JsonObject sentence(GrammarSentence sentence) {
        JsonObject json = new JsonObject();
        json.addProperty("sentence", sentence.sentence());
        JsonArray segments = new JsonArray();
        for (GrammarSentence.Segment segment : sentence.segments()) {
            JsonObject part = new JsonObject();
            part.addProperty("text", segment.text());
            part.addProperty("blank", segment.blank());
            segments.add(part);
        }
        json.add("segments", segments);
        json.addProperty("answer", sentence.answer());
        json.add("translation", strings(sentence.translationPieces()));
        json.addProperty("hint", StringUtils.trimToNull(sentence.hint()));
        json.addProperty("reading", StringUtils.trimToNull(sentence.reading()));
        json.addProperty("cue", StringUtils.trimToNull(sentence.cue()));
        json.add("alternatives", strings(sentence.alternatives()));
        JsonArray nearMisses = new JsonArray();
        for (GrammarSentence.NearMiss miss : sentence.nearMisses()) {
            JsonObject near = new JsonObject();
            near.addProperty("answer", miss.answer());
            near.addProperty("nudge", StringUtils.trimToNull(miss.nudge()));
            nearMisses.add(near);
        }
        json.add("nearMisses", nearMisses);
        return json;
    }

    /** The id of the card: its copy's uuid, else the key of its item and way, as URL-safe Base64. */
    static String id(SrsReview card) {
        String key = card.isCopy() ? "C" + card.copy().getUuid() : "K" + switch (card.item()) {
            case Word word -> DeckCard.of(word, card.direction()).getKey();
            case Glyph glyph -> DeckCard.of(glyph, card.direction()).getKey();
            case Grammar grammar -> DeckCard.of(grammar).getKey();
            default -> card.item().getUuid() + "\u0000" + card.direction();
        };
        return Base64.getUrlEncoder().withoutPadding().encodeToString(key.getBytes(StandardCharsets.UTF_8));
    }

    private static JsonArray strings(List<String> values) {
        JsonArray array = new JsonArray();
        values.forEach(array::add);
        return array;
    }

    private static List<String> syncedAnswers(Language profile) {
        String value = profile.getSyncedAnswers();
        return StringUtils.isBlank(value) ? List.of() : Arrays.asList(value.trim().split(" "));
    }

    private static StudyGrade grade(String name) {
        try {
            return StudyGrade.valueOf(name);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("No such grade: " + name);
        }
    }

    private static SrsLevel level(String name) {
        try {
            return SrsLevel.valueOf(name);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new IllegalArgumentException("No such level: " + name);
        }
    }

    private static Date date(JsonElement value) {
        Instant instant = instant(value);
        return instant == null ? null : Date.from(instant);
    }

    private static Instant instant(JsonElement value) {
        String text = LanguageProfilesApi.string(value, "time");
        if (text == null) {
            return null;
        }
        try {
            return Instant.parse(text);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Not an ISO instant: " + text);
        }
    }

    /** The profile of the user, made the profile of the call (new items are stored in it). */
    Language profile(String uuid) throws Exception {
        Language profile = StringUtils.isBlank(uuid) ? null : languageService.findForUser(uuid);
        if (profile == null || profile.isDeleted()) {
            throw new ApiException(404, "No such language profile");
        }
        currentLanguage.setId(profile.getId());
        currentLanguage.setUuid(profile.getUuid());
        currentLanguage.setLanguage(profile.getLanguage());
        currentLanguage.setNameOverride(profile.getNameOverride());
        return profile;
    }

    /** Only for the tests: the id of a card. */
    static String idOf(SrsEntity item, SrsDirection direction) {
        return id(new SrsReview(item, direction));
    }
}
