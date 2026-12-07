package com.github.enerccio.lingollm.api;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.factories.TestQuestionFactory;
import com.github.enerccio.lingollm.domain.factories.impl.PlainGroupFactory;
import com.github.enerccio.lingollm.domain.factories.impl.SingleChoiceFactory;
import com.github.enerccio.lingollm.domain.factories.impl.WordOrderQuestionFactory;
import com.github.enerccio.lingollm.domain.model.GrammarSentence;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionGroup;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.DeckCardService;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.ReviewRecordService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.TestQuestionGroupService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.languages.common.TestQuestionHandler;
import com.github.enerccio.llm.commons.api.ApiDispatcher;
import com.github.enerccio.llm.commons.api.ApiRequest;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.domain.security.model.ApiScope;
import com.github.enerccio.llm.commons.domain.security.service.ApiKeyService;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Studying and the lessons over the HTTP API, as the phone uses them. */
class StudyLessonsApiTest extends LingoLLMTestBase {

    @Autowired
    private ApiDispatcher dispatcher;

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private WordService wordService;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private DeckService deckService;

    @Autowired
    private DeckCardService deckCardService;

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private com.github.enerccio.lingollm.domain.service.StudyService studyService;

    @Autowired
    private ReviewRecordService reviewRecordService;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private TestService testService;

    @Autowired
    private TestQuestionService questionService;

    @Autowired
    private TestQuestionGroupService groupService;

    private ApiResponse call(String token, String method, String path, String body) {
        Map<String, String> query = new HashMap<>();
        int question = path.indexOf('?');
        if (question >= 0) {
            for (String pair : path.substring(question + 1).split("&")) {
                String[] parts = pair.split("=", 2);
                query.put(parts[0], parts.length > 1 ? parts[1] : "");
            }
            path = path.substring(0, question);
        }
        return dispatcher.handle(new ApiRequest(method, ApiDispatcher.PREFIX + path, query, "Bearer " + token,
                body == null ? null : body.getBytes(StandardCharsets.UTF_8)));
    }

    private static JsonObject json(ApiResponse response) {
        return JsonParser.parseString(response.bodyText()).getAsJsonObject();
    }

    private Language profile(Languages template) throws Exception {
        Language language = new Language();
        language.setLanguage(template);
        language.setNameOverride(template.name());
        return languageService.save(language);
    }

    private static JsonObject cardOf(JsonArray cards, String front, String direction) {
        for (JsonElement element : cards) {
            JsonObject card = element.getAsJsonObject();
            if (card.getAsJsonArray("front").get(0).getAsString().equals(front)
                    && card.get("direction").getAsString().equals(direction)) {
                return card;
            }
        }
        throw new AssertionError("No card " + front + " " + direction + " in " + cards);
    }

    @org.junit.jupiter.api.Test
    void aSessionIsFetchedGradedOnceAndTakenBack() throws Exception {
        loginAdmin();
        Language profile = profile(Languages.JAPANESE);
        Date now = studyService.now();
        Word word = new Word();
        word.setLanguage(profile);
        word.setName("海");
        word.setReading("うみ");
        word.setMeanings(List.of("sea"));
        word.setSrsLevel(SrsLevel.APPRENTICE_2);
        word.setNextReview(new Date(now.getTime() - Duration.ofHours(1).toMillis()));
        word = wordService.save(word);
        Grammar grammar = new Grammar();
        grammar.setLanguage(profile);
        grammar.setName("ている");
        grammar.setMeaning("-ing");
        grammar.setExplanation("## ている");
        grammar.setSentences(List.of(new GrammarSentence("雨が降っている。", "ている", "It is **raining**.")));
        grammar = grammarService.save(grammar);
        Deck deck = new Deck();
        deck.setName("Mine");
        deck.setLanguage(profile);
        deck = deckService.save(deck);
        deckCardService.addItems(deck, List.of(grammar), List.of(SrsDirection.FORWARD));

        String reader = apiKeyService.create("read", List.of(ApiScope.READ), null).token();
        String writer = apiKeyService.create("write", List.of(ApiScope.WRITE), null).token();
        String base = "/languages/" + profile.getUuid() + "/study";

        JsonObject batches = json(call(reader, "GET", base, null));
        JsonArray decks = batches.getAsJsonArray("decks");
        assertThat(decks.get(0).getAsJsonObject().get("deck").isJsonNull()).isTrue();
        assertThat(decks.get(0).getAsJsonObject().get("name").getAsString()).isEqualTo("All due cards");
        assertThat(decks.get(1).getAsJsonObject().get("deck").getAsString()).isEqualTo(deck.getUuid());
        assertThat(decks.get(1).getAsJsonObject().get("new").getAsInt()).isEqualTo(1);
        assertThat(decks.get(1).getAsJsonObject().get("learn").getAsInt()).isEqualTo(1);
        // 海 was never reviewed: it is learned, not reviewed
        assertThat(decks.get(0).getAsJsonObject().get("learn").getAsInt()).isEqualTo(2);
        assertThat(decks.get(0).getAsJsonObject().get("review").getAsInt()).isZero();
        assertThat(json(call(reader, "GET", base + "/session?set=review", null)).getAsJsonArray("cards")).isEmpty();
        JsonObject learnSession = json(call(reader, "GET", base + "/session?set=learn", null));
        assertThat(learnSession.get("set").getAsString()).isEqualTo("learn");
        assertThat(learnSession.getAsJsonArray("cards")).hasSize(2);
        assertThat(call(reader, "GET", base + "/session?set=nope", null).status()).isEqualTo(400);

        JsonObject session = json(call(reader, "GET", base + "/session", null));
        assertThat(session.get("kanaInput").getAsBoolean()).isTrue();
        assertThat(session.getAsJsonObject("kanaTable").get("ka").getAsString()).isEqualTo("か");
        JsonArray cards = session.getAsJsonArray("cards");
        JsonObject sea = cardOf(cards, "海", "FORWARD");
        assertThat(sea.get("item").getAsString()).isEqualTo(word.getUuid());
        assertThat(sea.getAsJsonArray("back").get(0).getAsString()).isEqualTo("うみ");
        assertThat(sea.getAsJsonObject("before").get("level").getAsString()).isEqualTo("APPRENTICE_2");
        JsonObject point = cardOf(cards, "ている", "FORWARD");
        JsonObject sentence = point.getAsJsonObject("grammar").getAsJsonArray("sentences").get(0).getAsJsonObject();
        assertThat(sentence.getAsJsonArray("segments").get(1).getAsJsonObject().get("blank").getAsBoolean()).isTrue();
        assertThat(sentence.getAsJsonArray("translation").get(1).getAsString()).isEqualTo("raining");
        assertThat(point.getAsJsonObject("grammar").get("explanation").getAsString()).isEqualTo("## ている");

        JsonObject deckSession = json(call(reader, "GET", base + "/session?deck=" + deck.getUuid(), null));
        assertThat(deckSession.getAsJsonArray("cards")).hasSize(1);
        assertThat(call(reader, "GET", base + "/session?deck=nope", null).status()).isEqualTo(404);

        String answers = "{\"answers\": [{\"id\": \"a1\", \"card\": \"" + sea.get("id").getAsString()
                + "\", \"grade\": \"NORMAL\", \"answered\": \"2026-12-03T10:00:00Z\"},"
                + " {\"id\": \"a2\", \"card\": \"nothing\", \"grade\": \"FAIL\"}]}";
        assertThat(call(reader, "POST", base + "/answers", answers).status()).isEqualTo(403);
        JsonArray graded = json(call(writer, "POST", base + "/answers", answers)).getAsJsonArray("answers");
        assertThat(graded.get(0).getAsJsonObject().get("status").getAsString()).isEqualTo("graded");
        assertThat(graded.get(0).getAsJsonObject().get("after").getAsString()).isEqualTo("APPRENTICE_3");
        assertThat(graded.get(1).getAsJsonObject().get("status").getAsString()).isEqualTo("unknown");
        assertThat(wordService.find(word.getId()).getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_3);

        // sent again (the reply was lost): nothing graded twice
        JsonArray again = json(call(writer, "POST", base + "/answers", answers)).getAsJsonArray("answers");
        assertThat(again.get(0).getAsJsonObject().get("status").getAsString()).isEqualTo("duplicate");
        assertThat(wordService.find(word.getId()).getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_3);
        assertThat(reviewRecordService.count(profile, statisticsService.today(), statisticsService.today()).total()).isEqualTo(1);

        assertThat(call(writer, "POST", base + "/answers", "{\"answers\": [{\"id\": \"x\", \"card\": \"y\", \"grade\": \"SO-SO\"}]}")
                .status()).isEqualTo(400);

        String undo = "{\"card\": \"" + sea.get("id").getAsString() + "\", \"before\": "
                + sea.getAsJsonObject("before") + "}";
        JsonObject undone = json(call(writer, "POST", base + "/undo", undo));
        assertThat(undone.get("level").getAsString()).isEqualTo("APPRENTICE_2");
        assertThat(wordService.find(word.getId()).getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_2);
        assertThat(reviewRecordService.count(profile, statisticsService.today(), statisticsService.today()).total()).isZero();
    }

    private TestQuestion save(Test test, TestQuestionGroup group, int ordinal, TestQuestionFactory factory, String json)
            throws Exception {
        TestQuestion question = new TestQuestion();
        question.setLanguage(test.getLanguage());
        question.setParentTest(test);
        question.setQuestionGroup(group);
        question.setOrdinal(ordinal);
        question.setTestQuestionFactory(factory.getClass().getName());
        question = questionService.save(question);
        TestQuestionHandler<?> handler = factory.createHandler(test, question);
        handler.setLlmData(JsonParser.parseString(json).getAsJsonObject());
        handler.save();
        return question;
    }

    @org.junit.jupiter.api.Test
    void aLessonIsReadAnsweredAndFinished() throws Exception {
        loginAdmin();
        Language profile = profile(Languages.GERMAN);
        Grammar weil = new Grammar();
        weil.setLanguage(profile);
        weil.setName("weil");
        weil.setMeaning("because");
        grammarService.save(weil);
        Test test = new Test();
        test.setLanguage(profile);
        test.setType(TestType.LESSON);
        test.setName("Weil");
        test = testService.save(test);
        TestQuestionGroup group = new TestQuestionGroup();
        group.setLanguage(profile);
        group.setParentTest(test);
        group.setOrdinal(0);
        group.setFactory(PlainGroupFactory.class.getName());
        group = groupService.save(group);
        TestQuestion choice = save(test, group, 0, new SingleChoiceFactory(), """
                {"instructions": {"rawString": "Pick"}, "choices": [{"rawString": "weil"}, {"rawString": "denn"},
                 {"rawString": "ob"}], "correctAnswer": 0}""");
        TestQuestion order = save(test, group, 1, new WordOrderQuestionFactory(), """
                {"instructions": {"rawString": "Order"}, "segments": [{"rawString": "Ich"}, {"rawString": "bleibe"},
                 {"rawString": "hier"}]}""");
        Lesson lesson = new Lesson();
        lesson.setLanguage(profile);
        lesson.setDay(statisticsService.today());
        lesson.setKind(LessonKind.DAILY);
        lesson.setTitle("Weil");
        lesson.setExplanation("## weil");
        lesson.setTest(test);
        lesson.setItems(List.of(new LessonItemRef(LessonItemRef.Type.GRAMMAR, LessonItemRef.Role.NEW, null, "weil",
                null, "because")));
        lesson.setQuestionItems(List.of(0, 0));
        lesson = lessonService.save(lesson);

        String reader = apiKeyService.create("read", List.of(ApiScope.READ), null).token();
        String writer = apiKeyService.create("write", List.of(ApiScope.WRITE), null).token();
        String base = "/languages/" + profile.getUuid() + "/lessons";

        JsonObject list = json(call(reader, "GET", base, null));
        assertThat(list.get("today").getAsString()).isEqualTo(lesson.getUuid());
        assertThat(list.get("nextKind").getAsString()).isEqualTo("EXTRA");
        assertThat(list.getAsJsonArray("lessons").get(0).getAsJsonObject().get("title").getAsString()).isEqualTo("Weil");

        ApiResponse got = call(reader, "GET", base + "/" + lesson.getUuid(), null);
        assertThat(got.bodyText()).doesNotContain("correctAnswer");
        JsonObject detail = json(got);
        assertThat(detail.get("explanation").getAsString()).isEqualTo("## weil");
        assertThat(detail.getAsJsonArray("itemList").get(0).getAsJsonObject().get("meaning").getAsString())
                .isEqualTo("because");
        JsonArray questions = detail.getAsJsonObject("exercises").getAsJsonArray("questions");
        JsonObject first = questions.get(0).getAsJsonObject();
        assertThat(first.get("kind").getAsString()).isEqualTo("SINGLE");
        assertThat(first.getAsJsonObject("instructions").get("text").getAsString()).isEqualTo("Pick");
        assertThat(first.getAsJsonArray("choices")).hasSize(3);
        assertThat(questions.get(1).getAsJsonObject().get("kind").getAsString()).isEqualTo("ORDER");
        assertThat(detail.has("attempt")).isFalse();

        assertThat(call(writer, "POST", base + "/" + lesson.getUuid() + "/finish", null).status()).isEqualTo(409);
        String answers = "{\"answers\": [{\"question\": \"" + choice.getUuid() + "\", \"answer\": \"0\"},"
                + " {\"question\": \"" + order.getUuid() + "\", \"answer\": \"[0,2,1]\"}]}";
        assertThat(call(reader, "PUT", base + "/" + lesson.getUuid() + "/answers", answers).status()).isEqualTo(403);
        JsonObject answered = json(call(writer, "PUT", base + "/" + lesson.getUuid() + "/answers", answers));
        assertThat(answered.getAsJsonObject("attempt").get("finished").getAsBoolean()).isFalse();
        assertThat(answered.getAsJsonObject("exercises").getAsJsonArray("questions").get(0).getAsJsonObject()
                .get("answer").getAsString()).isEqualTo("0");

        // nothing for the model: judged at once
        JsonObject job = json(call(writer, "POST", base + "/" + lesson.getUuid() + "/finish", null));
        assertThat(job.get("state").getAsString()).isEqualTo("done");
        String jobPath = "/languages/" + profile.getUuid() + "/lesson-jobs/" + job.get("id").getAsString();
        assertThat(json(call(reader, "GET", jobPath, null)).get("state").getAsString()).isEqualTo("done");
        assertThat(call(reader, "GET", "/languages/" + profile.getUuid() + "/lesson-jobs/nope", null).status())
                .isEqualTo(404);

        JsonObject finished = json(call(reader, "GET", base + "/" + lesson.getUuid(), null));
        assertThat(finished.get("finished").getAsBoolean()).isTrue();
        assertThat(finished.getAsJsonObject("attempt").get("judged").getAsBoolean()).isTrue();
        JsonArray judged = finished.getAsJsonObject("exercises").getAsJsonArray("questions");
        assertThat(judged.get(0).getAsJsonObject().getAsJsonObject("result").get("verdict").getAsString())
                .isEqualTo("CORRECT");
        JsonObject wrong = judged.get(1).getAsJsonObject().getAsJsonObject("result");
        assertThat(wrong.get("verdict").getAsString()).isEqualTo("WRONG");
        assertThat(wrong.get("correct").getAsString()).isEqualTo("Ich bleibe hier");
        assertThat(wrong.get("yours").getAsString()).isEqualTo("Ich hier bleibe");
        assertThat(finished.getAsJsonArray("itemList").get(0).getAsJsonObject().has("outcome")).isTrue();

        // writing a lesson needs a model
        assertThat(call(writer, "POST", base, "{}").status()).isEqualTo(409);
    }
}
