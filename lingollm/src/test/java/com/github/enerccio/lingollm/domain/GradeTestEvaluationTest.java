package com.github.enerccio.lingollm.domain;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.GradedBy;
import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionResult;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.service.GradeTestService;
import com.github.enerccio.lingollm.domain.service.GradeTestService.Applied;
import com.github.enerccio.lingollm.domain.service.GradeTestService.GradeEvaluation;
import com.github.enerccio.lingollm.domain.service.GradeTestService.LevelScore;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService.TestCallback;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgeCallback;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgedQuestion;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.dialogs.TestResultDialog;
import com.vaadin.flow.component.UI;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The grade test is judged and the learner's level read from the points of the levels of its questions
 * ({@link GradeTestService}).
 */
class GradeTestEvaluationTest extends LingoLLMTestBase {

    private static final String SINGLE = "SingleChoiceHandler";
    private static final String MULTIPLE = "MultipleChoiceHandler";
    private static final String READ_SINGLE = "ReadingComprehensionWithSingleChoiceHandler";
    private static final String READ_MULTIPLE = "ReadingComprehensionWithMultipleChoicesHandler";
    private static final String WRITING = "WritingQuestionHandler";
    private static final String WORD_ORDER = "WordOrderQuestionHandler";

    /** The order the German grade test asks for. */
    private static final List<String> TYPES = new ArrayList<>();

    static {
        TYPES.addAll(List.of(READ_SINGLE, READ_MULTIPLE, READ_SINGLE, READ_MULTIPLE, READ_SINGLE, READ_MULTIPLE));
        for (int i = 0; i < 3; i++) {
            TYPES.addAll(List.of(SINGLE, MULTIPLE, WRITING, WORD_ORDER, SINGLE));
        }
    }

    @Autowired
    @Qualifier("germanLanguageDefinitionService")
    private LanguageDefinitionService german;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private TestQuestionService questionService;

    @Autowired
    private TestResultService resultService;

    @Autowired
    private TestQuestionResultService answerService;

    @Autowired
    private TestJudgingService judgingService;

    @Autowired
    private GradeTestService gradeTestService;

    private Language language;
    private AI ai;

    @BeforeEach
    void profile() throws Exception {
        login();
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        l.setUserGrade(CEFR.C2);
        language = languageService.save(l);
        ai = createAI();
    }

    private static JsonObject text(String raw) {
        JsonObject text = new JsonObject();
        text.addProperty("rawString", raw);
        return text;
    }

    private static JsonArray texts(String... raws) {
        JsonArray array = new JsonArray();
        for (String raw : raws) {
            array.add(text(raw));
        }
        return array;
    }

    private static JsonObject question(String type) {
        JsonObject question = new JsonObject();
        question.addProperty("type", type);
        question.add("instructions", text(type.equals(WRITING) ? "Write about your day." : "Choose"));
        switch (type) {
            case SINGLE, READ_SINGLE -> {
                question.add("choices", texts("a", "b", "c"));
                question.addProperty("correctAnswer", 1);
            }
            case MULTIPLE, READ_MULTIPLE -> {
                question.add("choices", texts("a", "b", "c"));
                JsonArray correct = new JsonArray();
                correct.add(0);
                correct.add(2);
                question.add("correctAnswers", correct);
            }
            case WRITING -> question.add("sampleAnswer", text("Ich arbeite."));
            case WORD_ORDER -> question.addProperty("sentence", "Ich | heisse|Anna|");
            default -> throw new IllegalArgumentException(type);
        }
        if (type.startsWith("ReadingComprehension")) {
            question.add("text", text("Ein Text."));
        }
        return question;
    }

    /** The model writes the German grade test. */
    private Test gradeTest() throws Exception {
        JsonArray questions = new JsonArray();
        TYPES.forEach(type -> questions.add(question(type)));
        JsonObject answer = new JsonObject();
        answer.add("questions", questions);
        llm.enqueue(MockLLMResponse.text(answer.toString()));

        CompletableFuture<Test> written = new CompletableFuture<>();
        german.createGaugeTest(language, ai, new TestCallback() {
            @Override
            public void onProgress(int done, int total) {
            }

            @Override
            public void onTest(Test test) {
                written.complete(test);
            }

            @Override
            public void onError(Throwable error) {
                written.completeExceptionally(error);
            }
        });
        return written.get(10, TimeUnit.SECONDS);
    }

    /**
     * Answers the test: the questions up to {@code knows} right (the word order excepted, it is "I don't know"), the
     * others "I don't know". The written answers go to the model.
     */
    private TestResult answer(Test test, CEFR knows) throws Exception {
        TestResult result = resultService.start(test);
        for (TestQuestion question : questionService.findByTest(test)) {
            String type = question.getTestQuestionFactory().replaceAll(".*\\.", "").replace("Factory", "Handler");
            boolean known = question.getLevel().compareTo(knows) <= 0 && !type.equals(WORD_ORDER);
            String answer = !known ? null : switch (type) {
                case SINGLE, READ_SINGLE -> "1";
                case MULTIPLE, READ_MULTIPLE -> "[0,2]";
                case WRITING -> "Ich arbeite heute.";
                default -> throw new IllegalArgumentException(type);
            };
            answerService.record(result, question, answer, !known);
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

    @org.junit.jupiter.api.Test
    void theQuestionsKeepTheLevelsTheyWereWrittenFor() throws Exception {
        Test test = gradeTest();
        assertThat(questionService.findByTest(test)).extracting(TestQuestion::getLevel)
                .containsExactlyElementsOf(german.getGaugeTestLevels())
                .doesNotContainNull()
                .contains(CEFR.values());
    }

    /**
     * The model's evaluation of the 21 questions: the verdicts given (CORRECT for the others, which the server judged
     * already), an explanation for each and the impressions.
     */
    private void enqueueEvaluation(Map<Integer, String> verdicts, String impressions) {
        JsonArray questions = new JsonArray();
        for (int number = 1; number <= TYPES.size(); number++) {
            JsonObject question = new JsonObject();
            question.addProperty("number", number);
            question.addProperty("verdict", verdicts.getOrDefault(number, "CORRECT"));
            question.addProperty("explanation", "Explanation " + number + ".");
            questions.add(question);
        }
        JsonObject answer = new JsonObject();
        answer.add("questions", questions);
        answer.addProperty("impressions", impressions);
        llm.enqueue(MockLLMResponse.text(answer.toString()));
    }

    /** The question number {@code number} of the test (1 is the first). */
    private TestQuestion questionNumber(Test test, int number) throws Exception {
        return questionService.findByTest(test).get(number - 1);
    }

    @org.junit.jupiter.api.Test
    void theJudgedTestSetsTheLevelOfTheProfile() throws Exception {
        Test test = gradeTest();
        TestResult result = answer(test, CEFR.B1);
        assertThat(gradeTestService.evaluate(result, german)).as("not judged yet").isNull();
        assertThat(judgingService.needsModel(result)).as("the model explains every question").isTrue();

        // the written answer of A2 (question 9) is partly right; the model can't turn the server's verdicts
        enqueueEvaluation(Map.of(9, "PARTIAL"), "Knows the basics up to B1.");
        List<JudgedQuestion> judged = judge(result);
        assertThat(judged).hasSize(TYPES.size());

        // the whole test goes to the model in one request, with the level of every question
        assertThat(llm.getCompletionRequests()).hasSize(2);
        String prompt = llm.getCompletionRequests().getLast().getPromptText();
        assertThat(prompt).contains("1. [A1, ReadingComprehensionWithSingleChoice] Choose")
                .contains("About: Ein Text.")
                .contains("Choices: a / b / c")
                .contains("Correct: b")
                .contains("9. [A2, WritingQuestion] Write about your day.")
                .contains("Correct: Ich arbeite.")
                .contains("The learner's answer: Ich arbeite heute.")
                .contains("Verdict: judge it")
                .contains("The learner's answer: (I don't know)")
                .contains("Verdict: WRONG")
                .contains("exactly\n21 questions")
                .doesNotContain("another correct order is possible")
                .doesNotContain("{{");

        // every question has its explanation, the result the impressions
        List<TestQuestionResult> answers = answerService.findByTestResult(result);
        assertThat(answers).hasSize(TYPES.size());
        assertThat(answers).allSatisfy(answer -> assertThat(answer.getFeedback()).startsWith("Explanation "));
        assertThat(resultService.find(result.getId()).getImpressions()).isEqualTo("Knows the basics up to B1.");

        Applied applied = gradeTestService.apply(language, result, german);
        GradeEvaluation evaluation = applied.evaluation();
        assertThat(evaluation.level()).isEqualTo(CEFR.B1);
        assertThat(evaluation.impressions()).isEqualTo("Knows the basics up to B1.");
        assertThat(evaluation.levels()).extracting(LevelScore::level).containsExactly(CEFR.values());
        LevelScore a2 = evaluation.levels().get(1);
        // A2: a reading question, the writing one (partly right), the word order (not answered) and a choice
        assertThat(a2.maxScore()).isEqualTo(8);
        assertThat(a2.score()).as("62.5 %% passes").isEqualTo(5);
        LevelScore b1 = evaluation.levels().get(2);
        assertThat(b1.score()).isEqualTo(b1.maxScore());
        assertThat(evaluation.levels().get(3).score()).as("not known, though the model said CORRECT").isZero();

        Language saved = languageService.find(language);
        assertThat(applied.language().getUserGrade()).isEqualTo(CEFR.B1);
        assertThat(saved.getUserGrade()).isEqualTo(CEFR.B1);
        assertThat(saved.getUserGradeFineDetails()).isEqualTo("Knows the basics up to B1.");
        TestResult kept = resultService.find(result.getId());
        assertThat(kept.getLevel()).isEqualTo(CEFR.B1);
        assertThat(kept.getQuestionCount()).isEqualTo(TYPES.size());
        assertThat(kept.getCorrectCount() + kept.getPartialCount()).isPositive();
        assertThat(resultService.findLatestFinished(language, TestType.GRADE).getId()).isEqualTo(result.getId());

        // the result window: every question with the learner's answer, the correct one and the explanation
        UI ui = new UI();
        UI.setCurrent(ui);
        try {
            TestResultDialog dialog = new TestResultDialog(test, result, evaluation);
            dialog.create();
            List<String> items = dialog.itemTexts();
            assertThat(items).hasSize(TYPES.size());
            assertThat(items.getFirst()).contains("1. A1 · Right").contains("Your answer: b").contains("Correct answer: b")
                    .contains("Explanation 1.");
            assertThat(items.get(8)).contains("Your answer: Ich arbeite heute.").contains("Correct answer: Ich arbeite.");
            assertThat(items.get(15)).contains("Your answer: I don't know");
        } finally {
            UI.setCurrent(null);
        }
    }

    @org.junit.jupiter.api.Test
    void anotherWordOrderTheModelFindsRightIsRightButAChoiceStaysAsTheServerJudgedIt() throws Exception {
        Test test = gradeTest();
        TestResult result = answer(test, CEFR.A2);
        // question 10 is the A2 word order: put in another order; question 7 (A1) is a wrong choice
        answerService.record(result, questionNumber(test, 10), "[1,0,2]", false);
        answerService.record(result, questionNumber(test, 7), "0", false);

        enqueueEvaluation(Map.of(9, "CORRECT"), "Fine.");
        judge(result);
        assertThat(llm.getCompletionRequests().getLast().getPromptText())
                .contains("Verdict: WRONG (another correct order is possible)");

        Map<Long, TestQuestionResult> answers = new HashMap<>();
        for (TestQuestionResult answer : answerService.findByTestResult(result)) {
            answers.put(answer.getQuestion().getId(), answer);
        }
        TestQuestionResult order = answers.get(questionNumber(test, 10).getId());
        assertThat(order.getVerdict()).isEqualTo(TestVerdict.CORRECT);
        assertThat(order.getGradedBy()).isEqualTo(GradedBy.LLM);
        TestQuestionResult choice = answers.get(questionNumber(test, 7).getId());
        assertThat(choice.getVerdict()).isEqualTo(TestVerdict.WRONG);
        assertThat(choice.getGradedBy()).isEqualTo(GradedBy.SERVER);
        assertThat(choice.getFeedback()).isEqualTo("Explanation 7.");
    }

    @org.junit.jupiter.api.Test
    void theImpressionsKeepWhatTheLearnerWroteAndReplaceThoseOfAnEarlierTest() throws Exception {
        Language profile = languageService.find(language);
        profile.setUserGradeFineDetails("I can order coffee.");
        languageService.save(profile);

        Test first = gradeTest();
        TestResult firstResult = answer(first, CEFR.A1);
        enqueueEvaluation(Map.of(), "First impressions.");
        judge(firstResult);
        gradeTestService.apply(language, firstResult, german);
        assertThat(languageService.find(language).getUserGradeFineDetails())
                .isEqualTo("I can order coffee.\n\nFirst impressions.");

        Test second = gradeTest();
        TestResult secondResult = answer(second, CEFR.A1);
        enqueueEvaluation(Map.of(), "Second impressions.");
        judge(secondResult);
        gradeTestService.apply(language, secondResult, german);
        assertThat(languageService.find(language).getUserGradeFineDetails())
                .isEqualTo("I can order coffee.\n\nSecond impressions.");

        // impressions of a test alone are replaced
        profile = languageService.find(language);
        profile.setUserGradeFineDetails("Second impressions.");
        languageService.save(profile);
        Test third = gradeTest();
        TestResult thirdResult = answer(third, CEFR.A1);
        enqueueEvaluation(Map.of(), "Third impressions.");
        judge(thirdResult);
        gradeTestService.apply(language, thirdResult, german);
        assertThat(languageService.find(language).getUserGradeFineDetails()).isEqualTo("Third impressions.");
    }

    @org.junit.jupiter.api.Test
    void aTestSavedWithoutLevelsUsesTheLevelsOfTheLanguagesGradeTest() throws Exception {
        Test test = gradeTest();
        for (TestQuestion question : questionService.findByTest(test)) {
            question.setLevel(null);
            questionService.save(question);
        }
        assertThat(questionService.findByTest(test)).extracting(TestQuestion::getLevel).containsOnlyNulls();

        // nothing is answered: every answer is "I don't know"
        TestResult result = resultService.start(test);
        result.setFinished(true);
        result = resultService.save(result);
        enqueueEvaluation(Map.of(), "Knows nothing yet.");
        judge(result);

        GradeEvaluation evaluation = gradeTestService.evaluate(result, german);
        assertThat(evaluation.level()).as("the lowest there is").isEqualTo(CEFR.A1);
        assertThat(evaluation.levels()).extracting(LevelScore::level).containsExactly(CEFR.values());
        assertThat(evaluation.levels()).allSatisfy(level -> assertThat(level.score()).isZero());
    }

    @org.junit.jupiter.api.Test
    void theLevelIsTheHighestPassedWithEveryLevelBelowPassed() {
        assertThat(GradeTestService.levelOf(List.of(
                new LevelScore(CEFR.A1, 6, 6), new LevelScore(CEFR.A2, 4, 8), new LevelScore(CEFR.B1, 8, 8))))
                .as("A2 has less than 60 %").isEqualTo(CEFR.A1);
        assertThat(GradeTestService.levelOf(List.of(
                new LevelScore(CEFR.A1, 4, 6), new LevelScore(CEFR.A2, 5, 8), new LevelScore(CEFR.B1, 2, 8),
                new LevelScore(CEFR.B2, 6, 6))))
                .as("60 % passes, B2 does not count above a failed B1").isEqualTo(CEFR.A2);
        assertThat(GradeTestService.levelOf(List.of(new LevelScore(CEFR.A1, 0, 6))))
                .as("the lowest there is").isEqualTo(CEFR.A1);
        assertThat(GradeTestService.levelOf(java.util.Arrays.stream(CEFR.values())
                .map(level -> new LevelScore(level, 6, 6)).toList())).isEqualTo(CEFR.C2);
    }
}
