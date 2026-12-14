package com.github.enerccio.lingollm.domain.webhook;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.StudyGrade;
import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.model.TranslationSentence;
import com.github.enerccio.lingollm.domain.factories.impl.PlainGroupFactory;
import com.github.enerccio.lingollm.domain.factories.impl.SingleChoiceFactory;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionGroup;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgeCallback;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgedQuestion;
import com.github.enerccio.lingollm.domain.service.TestQuestionGroupService;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.TestService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.impl.StatisticsServiceImpl;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.domain.security.permissions.PermissionType;
import com.github.enerccio.llm.commons.domain.service.WebhookService;
import com.github.enerccio.llm.commons.domain.webhook.WebhookEventType;
import com.github.enerccio.llm.commons.domain.webhook.WebhookSender;
import com.github.enerccio.llm.commons.domain.webhook.WebhookWorker;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * LingoLLM's webhook events: what the learner does (a card answered, a lesson finished, a test judged, a translation graded,
 * WaniKani or Bunpro synchronized) and the scheduled ones (reviews waiting, a streak at risk, the week's summary). A
 * receiver on this machine answers.
 */
class LingoLLMWebhookTest extends LingoLLMTestBase {

    @Autowired
    private WebhookService webhookService;

    @Autowired
    private WebhookWorker worker;

    @Autowired
    private LingoLLMWebhookEvents events;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private WordService wordService;

    @Autowired
    private StudyService studyService;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private TestService testService;

    @Autowired
    private TestQuestionGroupService groupService;

    @Autowired
    private TestQuestionService questionService;

    @Autowired
    private TestResultService resultService;

    @Autowired
    private TestQuestionResultService answerService;

    @Autowired
    private TestJudgingService judgingService;

    private HttpServer server;
    private final List<JsonObject> received = new CopyOnWriteArrayList<>();
    private final List<String> signatures = new CopyOnWriteArrayList<>();
    private Clock originalClock;
    private Language profile;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/hook", exchange -> {
            signatures.add(exchange.getRequestHeaders().getFirst(WebhookSender.header("Signature")));
            received.add(JsonParser.parseString(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject());
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.start();
        originalClock = ((StatisticsServiceImpl) statisticsService).getClock();

        var user = login();
        setPermission(user, PermissionType.NOTIFICATIONS, true);
        updatePermission(user, PermissionType.NOTIFICATIONS, permission -> permission.setNotificationsAllowLocal(true));
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        l.setUserGrade(CEFR.A1);
        l.setNameOverride("German at work");
        profile = languageService.save(l);
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
        ((StatisticsServiceImpl) statisticsService).setClock(originalClock);
    }

    private void clock(LocalDateTime at) {
        ((StatisticsServiceImpl) statisticsService).setClock(Clock.fixed(at.atZone(ZoneId.systemDefault()).toInstant(),
                ZoneId.systemDefault()));
    }

    private void hook(LingoLLMWebhookEvent... wanted) throws Exception {
        Set<String> codes = Arrays.stream(wanted).map(LingoLLMWebhookEvent::getCode).collect(Collectors.toSet());
        webhookService.create(uniqueName("hook"), "http://127.0.0.1:" + server.getAddress().getPort() + "/hook", true, codes,
                Map.of());
    }

    private List<JsonObject> of(LingoLLMWebhookEvent event) throws Exception {
        worker.deliverDue(Long.MAX_VALUE);
        return received.stream().filter(json -> json.get("type").getAsString().equals(event.getCode())).toList();
    }

    private Word word(String name) throws Exception {
        Word word = new Word();
        word.setName(name);
        word.setReading("");
        word.setLanguage(profile);
        return wordService.save(word);
    }

    private static void assertProfile(JsonObject data, Language profile) {
        JsonObject json = data.getAsJsonObject("profile");
        assertThat(json.get("id").getAsString()).isEqualTo(profile.getUuid());
        assertThat(json.get("name").getAsString()).isEqualTo("German at work");
        assertThat(json.get("language").getAsString()).isEqualTo("GERMAN");
    }

    @Test
    void theEventsAreLingoLLMsWithTheirHours() {
        assertThat(webhookService.eventTypes()).extracting(WebhookEventType::getCode).containsExactly("study.answered",
                "lesson.finished", "test.finished", "translation.graded", "practice.synced", "topic.ready", "reviews.due",
                "streak.at_risk", "summary.weekly");
        assertThat(LingoLLMWebhookEvent.REVIEWS_DUE.getDefaultHour()).isEqualTo(9);
        assertThat(LingoLLMWebhookEvent.STREAK_AT_RISK.getDefaultHour()).isEqualTo(20);
        assertThat(WebhookSender.header("Event")).isEqualTo("X-Lingollm-Event");
    }

    @Test
    void aCardAnsweredAndALessonFinished() throws Exception {
        hook(LingoLLMWebhookEvent.STUDY_ANSWERED, LingoLLMWebhookEvent.LESSON_FINISHED);
        Word katze = word("Katze");
        studyService.grade(profile, new SrsReview(katze, SrsDirection.FORWARD), StudyGrade.NORMAL);

        List<JsonObject> answered = of(LingoLLMWebhookEvent.STUDY_ANSWERED);
        assertThat(answered).hasSize(1);
        JsonObject data = answered.getFirst().getAsJsonObject("data");
        assertProfile(data, profile);
        assertThat(data.getAsJsonObject("item").get("type").getAsString()).isEqualTo("WORD");
        assertThat(data.getAsJsonObject("item").get("name").getAsString()).isEqualTo("Katze");
        assertThat(data.getAsJsonObject("item").get("id").getAsString()).isEqualTo(katze.getUuid());
        assertThat(data.get("grade").getAsString()).isEqualTo("NORMAL");
        assertThat(data.get("correct").getAsBoolean()).isTrue();
        assertThat(data.get("levelBefore").getAsString()).isEqualTo("NONE");
        assertThat(data.get("levelAfter").getAsString()).isEqualTo("APPRENTICE_1");
        assertThat(data.get("source").getAsString()).isEqualTo("STUDY");
        assertThat(signatures).doesNotContainNull();

        Lesson lesson = new Lesson();
        lesson.setLanguage(profile);
        lesson.setTitle("Animals");
        lesson.setDay(LocalDate.of(2026, 12, 9));
        lesson = lessonService.save(lesson);
        lessonService.finish(lesson);
        lessonService.finish(lesson);
        List<JsonObject> finished = of(LingoLLMWebhookEvent.LESSON_FINISHED);
        assertThat(finished).hasSize(1);
        JsonObject lessonData = finished.getFirst().getAsJsonObject("data");
        assertProfile(lessonData, profile);
        assertThat(lessonData.getAsJsonObject("lesson").get("title").getAsString()).isEqualTo("Animals");
        assertThat(lessonData.getAsJsonObject("lesson").get("id").getAsString()).isEqualTo(lesson.getUuid());
    }

    @Test
    void judgingTheAnswersFinishesTheTest() throws Exception {
        hook(LingoLLMWebhookEvent.TEST_FINISHED);
        com.github.enerccio.lingollm.domain.model.impl.Test t = new com.github.enerccio.lingollm.domain.model.impl.Test();
        t.setName("Exercises");
        t.setType(TestType.LESSON);
        t.setLanguage(profile);
        com.github.enerccio.lingollm.domain.model.impl.Test test = testService.save(t);
        TestQuestionGroup group = new TestQuestionGroup();
        group.setLanguage(profile);
        group.setParentTest(test);
        group.setOrdinal(0);
        group.setFactory(PlainGroupFactory.class.getName());
        group = groupService.save(group);
        TestQuestion question = new TestQuestion();
        question.setLanguage(profile);
        question.setParentTest(test);
        question.setQuestionGroup(group);
        question.setOrdinal(0);
        question.setTestQuestionFactory(SingleChoiceFactory.class.getName());
        question = questionService.save(question);
        var handler = new SingleChoiceFactory().createHandler(test, question);
        handler.setLlmData(JsonParser.parseString(
                "{\"instructions\": {\"rawString\": \"Pick\"}, \"choices\": [{\"rawString\": \"a\"}, "
                        + "{\"rawString\": \"b\"}], \"correctAnswer\": 1}").getAsJsonObject());
        handler.save();
        TestResult result = resultService.start(test);
        answerService.record(result, question, "1", false);
        result.setFinished(true);
        result = resultService.save(result);

        // judged by the server alone, outside a transaction: the result's link to its test is not loaded any more
        CompletableFuture<List<JudgedQuestion>> judged = new CompletableFuture<>();
        judgingService.judge(profile, result, null, new JudgeCallback() {
            @Override
            public void onJudged(List<JudgedQuestion> j) {
                judged.complete(j);
            }

            @Override
            public void onError(Throwable error) {
                judged.completeExceptionally(error);
            }
        });
        assertThat(judged.get(10, TimeUnit.SECONDS)).extracting(JudgedQuestion::verdict)
                .containsExactly(TestVerdict.CORRECT);

        List<JsonObject> finished = of(LingoLLMWebhookEvent.TEST_FINISHED);
        assertThat(finished).hasSize(1);
        JsonObject data = finished.getFirst().getAsJsonObject("data");
        assertThat(data.getAsJsonObject("test").get("id").getAsString()).isEqualTo(test.getUuid());
        assertThat(data.getAsJsonObject("test").get("name").getAsString()).isEqualTo("Exercises");
        assertThat(data.get("score").getAsInt()).isEqualTo(2);
    }

    @Test
    void aTestATranslationAndASynchronization() throws Exception {
        hook(LingoLLMWebhookEvent.TEST_FINISHED, LingoLLMWebhookEvent.TRANSLATION_GRADED, LingoLLMWebhookEvent.PRACTICE_SYNCED);
        com.github.enerccio.lingollm.domain.model.impl.Test test = new com.github.enerccio.lingollm.domain.model.impl.Test();
        test.setName("Placement");
        test.setType(TestType.GRADE);
        TestResult result = new TestResult();
        result.setTest(test);
        result.setScore(7);
        result.setMaxScore(10);
        result.setQuestionCount(5);
        result.setCorrectCount(3);
        result.setPartialCount(1);
        result.setLevel(CEFR.A2);
        events.testFinished(profile, test, result);

        Translation translation = new Translation();
        translation.setLanguage(profile);
        translation.setTopic("The weather");
        translation.setSentences(List.of(
                new TranslationSentence("It rains.", "Es regnet.", "Es regnet.", TestVerdict.CORRECT, null, null, List.of()),
                new TranslationSentence("It is cold.", "Es ist kalt.", "Es kalt.", TestVerdict.WRONG, "Es ist kalt.", "A verb.",
                        List.of())));
        translation.setSummary("Mind the verbs.");
        events.translationGraded(translation);

        events.practiceSynced(profile, "WaniKani", 0, 0);
        events.practiceSynced(profile, "WaniKani", 12, 3);

        JsonObject tested = of(LingoLLMWebhookEvent.TEST_FINISHED).getFirst().getAsJsonObject("data");
        assertProfile(tested, profile);
        assertThat(tested.getAsJsonObject("test").get("type").getAsString()).isEqualTo("GRADE");
        assertThat(tested.get("score").getAsInt()).isEqualTo(7);
        assertThat(tested.get("level").getAsString()).isEqualTo("A2");
        JsonObject graded = of(LingoLLMWebhookEvent.TRANSLATION_GRADED).getFirst().getAsJsonObject("data");
        assertThat(graded.get("topic").getAsString()).isEqualTo("The weather");
        assertThat(graded.get("score").getAsInt()).isEqualTo(2);
        assertThat(graded.get("maxScore").getAsInt()).isEqualTo(4);
        assertThat(graded.getAsJsonArray("verdicts").toString()).isEqualTo("[\"CORRECT\",\"WRONG\"]");
        // a synchronization that changed nothing is no event
        List<JsonObject> synced = of(LingoLLMWebhookEvent.PRACTICE_SYNCED);
        assertThat(synced).hasSize(1);
        assertThat(synced.getFirst().getAsJsonObject("data").get("reviews").getAsInt()).isEqualTo(12);
        assertThat(synced.getFirst().getAsJsonObject("data").get("itemsUpdated").getAsInt()).isEqualTo(3);
    }

    @Test
    void reviewsWaitingComeAtTheirHourOnceADay() throws Exception {
        hook(LingoLLMWebhookEvent.REVIEWS_DUE);
        LocalDateTime morning = LocalDateTime.of(2026, 12, 9, 8, 0);
        clock(morning);
        Word hund = word("Hund");
        hund.setSrsLevel(SrsLevel.APPRENTICE_2);
        hund.setLastReviewed(Date.from(Instant.parse("2026-12-01T10:00:00Z")));
        hund.setNextReview(Date.from(Instant.parse("2026-12-02T10:00:00Z")));
        wordService.save(hund);

        worker.runScheduled(morning);
        assertThat(of(LingoLLMWebhookEvent.REVIEWS_DUE)).isEmpty();
        clock(morning.plusHours(2));
        worker.runScheduled(morning.plusHours(2));
        worker.runScheduled(morning.plusHours(5));
        List<JsonObject> due = of(LingoLLMWebhookEvent.REVIEWS_DUE);
        assertThat(due).hasSize(1);
        JsonObject data = due.getFirst().getAsJsonObject("data");
        assertThat(data.get("review").getAsInt()).isEqualTo(1);
        assertThat(data.getAsJsonArray("profiles")).hasSize(1);
        assertThat(data.getAsJsonArray("profiles").get(0).getAsJsonObject().get("id").getAsString()).isEqualTo(profile.getUuid());
    }

    @Test
    void aStreakAtRiskAndTheWeeksSummary() throws Exception {
        hook(LingoLLMWebhookEvent.STREAK_AT_RISK, LingoLLMWebhookEvent.WEEKLY_SUMMARY);
        // active yesterday (a Tuesday), nothing yet today
        clock(LocalDateTime.of(2026, 12, 8, 12, 0));
        statisticsService.recordLogin(profile);
        LocalDateTime evening = LocalDateTime.of(2026, 12, 9, 21, 0);
        clock(evening);

        worker.runScheduled(evening);
        worker.runScheduled(evening.plusMinutes(30));
        List<JsonObject> risk = of(LingoLLMWebhookEvent.STREAK_AT_RISK);
        assertThat(risk).hasSize(1);
        JsonObject atRisk = risk.getFirst().getAsJsonObject("data").getAsJsonArray("profiles").get(0).getAsJsonObject();
        assertThat(atRisk.get("streak").getAsInt()).isEqualTo(1);

        // the week's summary once a week, about the week before (Monday to Sunday)
        List<JsonObject> weekly = of(LingoLLMWebhookEvent.WEEKLY_SUMMARY);
        assertThat(weekly).hasSize(1);
        JsonObject summary = weekly.getFirst().getAsJsonObject("data");
        assertThat(summary.get("from").getAsString()).isEqualTo("2026-11-30");
        assertThat(summary.get("to").getAsString()).isEqualTo("2026-12-06");
        assertThat(summary.getAsJsonArray("profiles")).hasSize(1);
        clock(LocalDateTime.of(2026, 12, 14, 7, 0));
        worker.runScheduled(LocalDateTime.of(2026, 12, 14, 7, 0));
        assertThat(of(LingoLLMWebhookEvent.WEEKLY_SUMMARY)).hasSize(2);

        // active today: no warning
        received.clear();
        clock(LocalDateTime.of(2026, 12, 15, 12, 0));
        statisticsService.recordLogin(profile);
        worker.runScheduled(LocalDateTime.of(2026, 12, 15, 22, 0));
        assertThat(of(LingoLLMWebhookEvent.STREAK_AT_RISK)).isEmpty();
    }
}
