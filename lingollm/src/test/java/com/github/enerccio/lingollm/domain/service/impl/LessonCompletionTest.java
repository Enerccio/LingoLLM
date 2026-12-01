package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.GradedBy;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.model.LessonItemOutcome;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionResult;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonGenerationService;
import com.github.enerccio.lingollm.domain.service.LessonGenerationService.LessonCallback;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgeCallback;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgedQuestion;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.llm.MockLLMRequest;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The answers of a lesson's exercises are judged (by the server, a written one by the model), and completing the
 * lesson moves the SRS level of every item by them. Practice (new exercises of a lesson, a lesson of the mistakes)
 * leaves the levels as they are.
 */
class LessonCompletionTest extends LingoLLMTestBase {

    private static final String SINGLE = "SingleChoiceHandler";
    private static final String WORD_ORDER = "WordOrderQuestionHandler";
    private static final String WRITING = "WritingQuestionHandler";

    @Autowired
    private LessonGenerationService generationService;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private TestJudgingService judgingService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private WordService wordService;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private TestQuestionService questionService;

    @Autowired
    private TestResultService resultService;

    @Autowired
    private TestQuestionResultService answerService;

    @Autowired
    private StatisticsService statisticsService;

    private Language language;
    private AI ai;

    @BeforeEach
    void profile() throws Exception {
        login();
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        l.setUserGrade(CEFR.A2);
        language = languageService.save(l);
        ai = createAI();
    }

    private static Word word(String name) {
        Word word = new Word();
        word.setName(name);
        word.setReading("");
        word.setLevel(CEFR.A1);
        word.setMeanings(List.of(name.toLowerCase()));
        return word;
    }

    private void review(String name) throws Exception {
        Word word = word(name);
        word.setLanguage(language);
        word.setSrsLevel(SrsLevel.APPRENTICE_2);
        word.setNextReview(Date.from(Instant.now().minus(Duration.ofHours(1))));
        wordService.save(word);
        Thread.sleep(5);
    }

    private static JsonObject text(String raw) {
        JsonObject text = new JsonObject();
        text.addProperty("rawString", raw);
        return text;
    }

    private static JsonObject question(String type) {
        JsonObject question = new JsonObject();
        question.addProperty("type", type);
        question.add("instructions", text(type.equals(WRITING) ? "Write about the bird." : "Choose"));
        switch (type) {
            case SINGLE -> {
                JsonArray choices = new JsonArray();
                choices.add(text("a"));
                choices.add(text("b"));
                question.add("choices", choices);
                question.addProperty("correctAnswer", 1);
            }
            case WORD_ORDER -> question.addProperty("sentence", "Ich | bleibe | weil | es regnet");
            default -> question.add("sampleAnswer", text("Der Vogel singt schön."));
        }
        return question;
    }

    /** A lesson of weil (new), Haus (new) and the reviews Katze, Maus, Vogel. */
    private Lesson lesson(List<Word> defaults) throws Exception {
        Grammar weil = new Grammar();
        weil.setName("weil");
        weil.setLevel(CEFR.A2);
        weil.setLanguage(language);
        grammarService.save(weil);
        review("Katze");
        review("Maus");
        review("Vogel");

        JsonObject explanation = new JsonObject();
        explanation.addProperty("title", "Weil");
        explanation.addProperty("explanation", "text");
        // the model chooses nothing of its own here
        explanation.add("newGrammar", new JsonArray());
        explanation.add("newWords", new JsonArray());
        llm.enqueue(MockLLMResponse.text(explanation.toString()));
        JsonArray questions = new JsonArray();
        for (String type : List.of(WORD_ORDER, SINGLE, SINGLE, SINGLE, WORD_ORDER, WRITING)) {
            questions.add(question(type));
        }
        JsonObject exercises = new JsonObject();
        exercises.add("questions", questions);
        llm.enqueue(MockLLMResponse.text(exercises.toString()));

        CompletableFuture<Lesson> lesson = new CompletableFuture<>();
        generationService.createLesson(language, ai, LessonKind.DAILY, defaults, new LessonCallback() {
            @Override
            public void onLesson(Lesson l) {
                lesson.complete(l);
            }

            @Override
            public void onError(Throwable error) {
                lesson.completeExceptionally(error);
            }
        });
        return lesson.get(10, TimeUnit.SECONDS);
    }

    /** Answers the exercises: weil right twice, Haus wrong, Katze right, Maus wrong, Vogel written. */
    private TestResult answer(Lesson lesson) throws Exception {
        Test test = lessonService.findTest(lesson);
        List<TestQuestion> questions = questionService.findByTest(test);
        assertThat(lessonService.find(lesson.getId()).getQuestionItems()).containsExactly(0, 0, 1, 2, 3, 4);
        return answer(lesson, List.of("[0,1,2,3]", "1", "0", "1", "[1,0,2,3]", "Der Vogel singt."));
    }

    private TestResult answer(Lesson lesson, List<String> answers) throws Exception {
        Test test = lessonService.findTest(lesson);
        List<TestQuestion> questions = questionService.findByTest(test);
        TestResult result = resultService.start(test);
        for (int i = 0; i < questions.size(); i++) {
            answerService.record(result, questions.get(i), answers.get(i), false);
        }
        result.setFinished(true);
        return resultService.save(result);
    }

    private List<JudgedQuestion> judge(TestResult result) throws Exception {
        CompletableFuture<List<JudgedQuestion>> judged = new CompletableFuture<>();
        judgingService.judge(language, result, ai, new JudgeCallback() {
            @Override
            public void onJudged(List<JudgedQuestion> j) {
                judged.complete(j);
            }

            @Override
            public void onError(Throwable error) {
                judged.completeExceptionally(error);
            }
        });
        return judged.get(10, TimeUnit.SECONDS);
    }

    private SrsLevel levelOf(String name) throws Exception {
        return wordService.findByNames(language, List.of(name)).getFirst().getSrsLevel();
    }

    @org.junit.jupiter.api.Test
    void theJudgedAnswersMoveTheLevelsOfTheItems() throws Exception {
        List<Word> defaults = List.of(word("Haus"));
        Lesson lesson = lesson(defaults);
        TestResult result = answer(lesson);
        assertThat(judgingService.needsModel(result)).isTrue();

        llm.enqueue(MockLLMResponse.text("{\"verdicts\": [{\"verdict\": \"PARTIAL\", \"feedback\": \"Almost: Der Vogel singt.\"}]}"));
        List<JudgedQuestion> judged = judge(result);
        assertThat(judged).extracting(JudgedQuestion::verdict).containsExactly(TestVerdict.CORRECT, TestVerdict.CORRECT,
                TestVerdict.WRONG, TestVerdict.CORRECT, TestVerdict.WRONG, TestVerdict.PARTIAL);
        String prompt = llm.getCompletionRequests().getLast().getPromptText();
        assertThat(prompt).contains("1. Question (CEFR A1): Write about the bird.")
                .contains("a learner of German at the\nCEFR level A2")
                .contains("A good answer: Der Vogel singt schön.")
                .contains("The learner's answer: Der Vogel singt.")
                .contains("exactly 1 items").doesNotContain("{{");

        // saved: the verdicts, who judged them, the feedback and the score (2 + 2 + 0 + 2 + 0 + 1 of 12)
        List<TestQuestionResult> answers = answerService.findByTestResult(result);
        assertThat(answers).extracting(TestQuestionResult::getGradedBy).containsExactly(GradedBy.SERVER,
                GradedBy.SERVER, GradedBy.SERVER, GradedBy.SERVER, GradedBy.SERVER, GradedBy.LLM);
        assertThat(answers.getLast().getFeedback()).isEqualTo("Almost: Der Vogel singt.");
        TestResult scored = resultService.find(result.getId());
        assertThat(scored.getScore()).isEqualTo(7);
        assertThat(scored.getMaxScore()).isEqualTo(12);

        Lesson completed = lessonService.complete(lesson, judged, defaults);
        assertThat(completed.isFinished()).isTrue();
        assertThat(completed.getOutcomes()).containsExactly(
                new LessonItemOutcome(true, SrsLevel.NONE, SrsLevel.APPRENTICE_1),
                new LessonItemOutcome(false, SrsLevel.NONE, SrsLevel.APPRENTICE_1),
                new LessonItemOutcome(true, SrsLevel.APPRENTICE_2, SrsLevel.APPRENTICE_3),
                new LessonItemOutcome(false, SrsLevel.APPRENTICE_2, SrsLevel.APPRENTICE_1),
                new LessonItemOutcome(true, SrsLevel.APPRENTICE_2, SrsLevel.APPRENTICE_3));
        assertThat(grammarService.findByName(language, "weil").orElseThrow().getSrsLevel())
                .isEqualTo(SrsLevel.APPRENTICE_1);
        // the new word is stored from its default, with a review scheduled
        Word haus = wordService.findByNames(language, List.of("Haus")).getFirst();
        assertThat(haus.getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(haus.getMeanings()).containsExactly("haus");
        assertThat(haus.getNextReview()).isNotNull();
        assertThat(levelOf("Katze")).isEqualTo(SrsLevel.APPRENTICE_3);
        assertThat(levelOf("Maus")).isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(statisticsService.lastDays(language, 1).getFirst().getLessons()).isEqualTo(1);

        // a finished lesson is not completed twice
        lessonService.complete(lesson, judged, defaults);
        assertThat(levelOf("Katze")).isEqualTo(SrsLevel.APPRENTICE_3);
        assertThat(statisticsService.lastDays(language, 1).getFirst().getLessons()).isEqualTo(1);
    }

    private void enqueueExercises(List<String> types) {
        JsonArray questions = new JsonArray();
        types.forEach(type -> questions.add(question(type)));
        JsonObject exercises = new JsonObject();
        exercises.add("questions", questions);
        llm.enqueue(MockLLMResponse.text(exercises.toString()));
    }

    private static CompletableFuture<Lesson> written(CompletableFuture<Lesson> future, LessonCallbackStarter starter)
            throws Exception {
        starter.start(new LessonCallback() {
            @Override
            public void onLesson(Lesson l) {
                future.complete(l);
            }

            @Override
            public void onError(Throwable error) {
                future.completeExceptionally(error);
            }
        });
        return future;
    }

    private interface LessonCallbackStarter {
        void start(LessonCallback callback) throws Exception;
    }

    @org.junit.jupiter.api.Test
    void mistakesArePractisedWithoutMovingTheLevels() throws Exception {
        List<Word> defaults = List.of(word("Haus"));
        Lesson lesson = lesson(defaults);
        TestResult result = answer(lesson);
        llm.enqueue(MockLLMResponse.text("{\"verdicts\": [{\"verdict\": \"PARTIAL\", \"feedback\": \"Almost.\"}]}"));
        lessonService.complete(lesson, judge(result), defaults);

        // Haus and Maus were wrong
        List<LessonItemRef> mistakes = lessonService.findMistakes(language, 10);
        assertThat(mistakes).extracting(LessonItemRef::name).containsExactly("Haus", "Maus");
        assertThat(mistakes).extracting(LessonItemRef::role).containsOnly(LessonItemRef.Role.REVIEW);
        assertThat(lessonService.findMistakes(language, 1)).extracting(LessonItemRef::name).containsExactly("Haus");
        Date mausReview = wordService.findByNames(language, List.of("Maus")).getFirst().getNextReview();

        // a lesson of the mistakes explains them again
        JsonObject explanation = new JsonObject();
        explanation.addProperty("title", "Again");
        explanation.addProperty("explanation", "Haus and Maus");
        llm.enqueue(MockLLMResponse.text(explanation.toString()));
        enqueueExercises(List.of(SINGLE, WORD_ORDER));
        Lesson again = written(new CompletableFuture<>(), callback ->
                generationService.createMistakesLesson(language, ai, defaults, callback)).get(10, TimeUnit.SECONDS);
        List<MockLLMRequest> requests = llm.getCompletionRequests();
        String prompt = requests.get(requests.size() - 2).getPromptText();
        assertThat(prompt).contains("What the learner got wrong in recent lessons:").contains("Haus").contains("Maus")
                .contains("Explain again").doesNotContain("What the learner reviews today").doesNotContain("{{");
        assertThat(again.getKind()).isEqualTo(LessonKind.MISTAKES);
        assertThat(again.getItems()).extracting(LessonItemRef::name).containsExactly("Haus", "Maus");

        // both right now: the levels stay, and they are no mistakes any more
        Lesson completed = lessonService.complete(again, judge(answer(again, List.of("1", "[0,1,2,3]"))), defaults);
        assertThat(completed.getOutcomes()).containsExactly(
                new LessonItemOutcome(true, SrsLevel.APPRENTICE_1, SrsLevel.APPRENTICE_1),
                new LessonItemOutcome(true, SrsLevel.APPRENTICE_1, SrsLevel.APPRENTICE_1));
        Word maus = wordService.findByNames(language, List.of("Maus")).getFirst();
        assertThat(maus.getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(maus.getNextReview().toInstant()).isEqualTo(mausReview.toInstant());
        assertThat(lessonService.findMistakes(language, 10)).isEmpty();
        assertThat(statisticsService.lastDays(language, 1).getFirst().getLessons()).isEqualTo(2);
    }

    @org.junit.jupiter.api.Test
    void newExercisesKeepTheExplanationOfTheLesson() throws Exception {
        List<Word> defaults = List.of(word("Haus"));
        Lesson lesson = lesson(defaults);
        lessonService.complete(lesson, judge(answer(lesson, List.of("[0,1,2,3]", "1", "1", "1", "[0,1,2,3]", ""))),
                defaults);
        int requests = llm.getCompletionRequests().size();

        enqueueExercises(List.of(WORD_ORDER, SINGLE, SINGLE, SINGLE, WORD_ORDER, WRITING));
        Lesson practice = written(new CompletableFuture<>(), callback ->
                generationService.createPractice(lesson, ai, defaults, callback)).get(10, TimeUnit.SECONDS);
        // only the exercises were asked for
        assertThat(llm.getCompletionRequests()).hasSize(requests + 1);
        assertThat(practice.getKind()).isEqualTo(LessonKind.PRACTICE);
        assertThat(practice.getTitle()).isEqualTo("Weil");
        assertThat(practice.getExplanation()).isEqualTo("text");
        assertThat(practice.getItems()).isEqualTo(lessonService.find(lesson.getId()).getItems());
        assertThat(practice.getQuestionItems()).containsExactly(0, 0, 1, 2, 3, 4);
        assertThat(lessonService.findToday(language).getId()).isEqualTo(lesson.getId());
        assertThat(lessonService.nextKind(language)).isEqualTo(LessonKind.EXTRA);
    }

    @org.junit.jupiter.api.Test
    void verdictsTheModelDoesNotGiveFailTheJudgingAndSaveNothing() throws Exception {
        Lesson lesson = lesson(List.of(word("Haus")));
        TestResult result = answer(lesson);
        for (int i = 0; i < 3; i++) {
            llm.enqueue(MockLLMResponse.text("{\"verdicts\": []}"));
        }
        assertThatThrownBy(() -> judge(result)).isInstanceOf(ExecutionException.class)
                .hasMessageContaining("did not judge");
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).contains("Your last answer was rejected");
        assertThat(answerService.findByTestResult(result)).allSatisfy(answer -> assertThat(answer.getVerdict()).isNull());
        assertThat(resultService.find(result.getId()).getScore()).isNull();
    }
}
