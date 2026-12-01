package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.factories.impl.PlainGroupFactory;
import com.github.enerccio.lingollm.domain.factories.impl.SingleChoiceFactory;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionGroup;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionResult;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgeCallback;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgedQuestion;
import com.github.enerccio.lingollm.domain.service.TestQuestionGroupService;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.TestService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.dialogs.TestDialog;
import com.github.enerccio.lingollm.ui.dialogs.TestResultDialog;
import com.github.enerccio.lingollm.ui.lang.languages.German;
import com.github.enerccio.lingollm.ui.lang.languages.common.TestQuestionHandler;
import com.github.enerccio.lingollm.ui.workspace.ExercisesComponent.Row;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.google.gson.JsonParser;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Exercises tab lists every question of the exercises of every lesson with the learner's answers; a judged attempt
 * opens its result, where the model can grade it (<i>Grade with AI</i>), as it can when the exercises are finished.
 */
class ExercisesComponentTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private LessonService lessonService;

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

    private Language language;
    private AI ai;
    // the current UI is held weakly
    private UI ui;

    @BeforeEach
    void profile() throws Exception {
        login();
        ui = new UI();
        UI.setCurrent(ui);
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        l.setUserGrade(CEFR.A1);
        language = languageService.save(l);
        ai = createAI();
    }

    @AfterEach
    void noUi() {
        UI.setCurrent(null);
    }

    /** A test of two single choice questions (a, b, c; b is right). */
    private Test test(String name, TestType type) throws Exception {
        Test test = new Test();
        test.setLanguage(language);
        test.setName(name);
        test.setType(type);
        test = testService.save(test);
        TestQuestionGroup group = new TestQuestionGroup();
        group.setLanguage(language);
        group.setParentTest(test);
        group.setOrdinal(0);
        group.setFactory(PlainGroupFactory.class.getName());
        group = groupService.save(group);
        for (int i = 0; i < 2; i++) {
            TestQuestion question = new TestQuestion();
            question.setLanguage(language);
            question.setParentTest(test);
            question.setQuestionGroup(group);
            question.setOrdinal(i);
            question.setLevel(CEFR.A1);
            question.setTestQuestionFactory(SingleChoiceFactory.class.getName());
            question = questionService.save(question);
            TestQuestionHandler<?> handler = new SingleChoiceFactory().createHandler(test, question);
            handler.setLlmData(JsonParser.parseString("{\"instructions\": {\"rawString\": \"Question " + (i + 1)
                    + "\"}, \"choices\": [{\"rawString\": \"a\"}, {\"rawString\": \"b\"}, {\"rawString\": \"c\"}],"
                    + " \"correctAnswer\": 1}").getAsJsonObject());
            handler.save();
        }
        return test;
    }

    private Lesson lesson(String title, LocalDate day) throws Exception {
        Lesson lesson = new Lesson();
        lesson.setLanguage(language);
        lesson.setTitle(title);
        lesson.setDay(day);
        lesson.setKind(LessonKind.DAILY);
        lesson.setTest(test(title, TestType.LESSON));
        lesson = lessonService.save(lesson);
        Thread.sleep(5);
        return lesson;
    }

    private TestResult attempt(Test test, String... answers) throws Exception {
        TestResult result = resultService.start(test);
        List<TestQuestion> questions = questionService.findByTest(test);
        for (int i = 0; i < answers.length; i++) {
            answerService.record(result, questions.get(i), answers[i], false);
        }
        result.setFinished(true);
        return resultService.save(result);
    }

    private void judge(TestResult result) throws Exception {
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
        judged.get(10, TimeUnit.SECONDS);
    }

    private void enqueueReview(String secondExplanation, String summary) {
        llm.enqueue(MockLLMResponse.text("{\"questions\": ["
                + "{\"number\": 1, \"verdict\": \"CORRECT\", \"explanation\": \"Right.\"},"
                + "{\"number\": 2, \"verdict\": \"CORRECT\", \"explanation\": \"" + secondExplanation + "\"}],"
                + " \"summary\": \"" + summary + "\"}"));
    }

    @org.junit.jupiter.api.Test
    void everyExerciseIsListedAndAJudgedAttemptCanBeGradedByTheModel() throws Exception {
        German german = new German(Languages.GERMAN, null);
        german.setLanguage(language);
        ExercisesComponent tab = new ExercisesComponent(german);
        tab.create();
        assertThat(tab.shownRows()).isEmpty();

        Lesson greetings = lesson("Greetings", LocalDate.now().minusDays(1));
        lesson("Numbers", LocalDate.now());
        Test greetingsTest = lessonService.findTest(greetings);
        TestResult result = attempt(greetingsTest, "1", "2");
        judge(result);

        tab.refresh();
        // one row per attempt (a lesson without one has its own), the questions under it
        List<Row> rows = tab.shownRows();
        assertThat(rows).extracting(row -> row.lesson().getTitle()).containsExactly("Numbers", "Greetings");
        assertThat(rows).allMatch(Row::attempt);
        assertThat(rows).extracting(tab::answerText).containsExactly("Not answered yet", "");
        assertThat(rows).extracting(tab::verdictText).containsExactly("", "2 of 4 points");
        assertThat(rows).extracting(Row::judged).containsExactly(false, true);
        assertThat(tab.isExpanded(rows.get(1))).isFalse();

        List<Row> unanswered = tab.childrenOf(rows.get(0));
        assertThat(unanswered).extracting(Row::question).containsExactly("Question 1", "Question 2");
        assertThat(unanswered).extracting(tab::answerText).containsExactly("Not answered yet", "Not answered yet");
        List<Row> answered = tab.childrenOf(rows.get(1));
        assertThat(answered).extracting(Row::number).containsExactly(1, 2);
        assertThat(answered).extracting(tab::answerText).containsExactly("b", "c");
        assertThat(answered).extracting(tab::verdictText).containsExactly("Right", "Wrong");

        // an expanded attempt stays expanded after a refresh
        tab.expand(rows.get(1));
        tab.refresh();
        assertThat(tab.isExpanded(tab.shownRows().get(1))).isTrue();
        rows = tab.shownRows();

        // the model grades the attempt: a server verdict stands, the explanations and the summary are kept
        TestResultDialog dialog = new TestResultDialog(greetingsTest, rows.get(1).result(), null);
        List<String> graded = new ArrayList<>();
        dialog.setOnGraded(() -> graded.add("graded"));
        dialog.create();
        assertThat(dialog.isGradeWithAiShown()).isTrue();
        enqueueReview("c is not it, b is.", "Good start.");
        dialog.gradeWithAiForTest();
        long until = System.currentTimeMillis() + 10_000;
        while (graded.isEmpty() && System.currentTimeMillis() < until) {
            Thread.sleep(20);
        }
        assertThat(graded).containsExactly("graded");
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).contains("Question 2");
        assertThat(dialog.getResult().getAiSummary()).isEqualTo("Good start.");
        assertThat(dialog.isGradeWithAiShown()).as("graded already").isFalse();
        assertThat(dialog.itemTexts().get(1)).contains("c is not it, b is.");
        assertThat(answerService.findByTestResult(result)).extracting(TestQuestionResult::getVerdict)
                .containsExactly(TestVerdict.CORRECT, TestVerdict.WRONG);
        assertThat(resultService.find(result.getId()).getScore()).isEqualTo(2);

        tab.refresh();
        assertThat(tab.shownRows().get(1).result().isAiGraded()).isTrue();
        assertThat(tab.shownRows().get(0).result()).isNull();

        // a grade test is not graded again
        Test grade = test("Level test", TestType.GRADE);
        TestResult gradeResult = attempt(grade, "1", "1");
        TestResultDialog gradeDialog = new TestResultDialog(grade, gradeResult, null);
        gradeDialog.create();
        assertThat(gradeDialog.isGradeWithAiShown()).isFalse();
    }

    @org.junit.jupiter.api.Test
    void theExercisesOfferGradingWithTheModelAtTheLastQuestion() throws Exception {
        Lesson greetings = lesson("Greetings", LocalDate.now());
        Test test = lessonService.findTest(greetings);
        TestResult result = resultService.start(test);
        List<TestQuestion> questions = questionService.findByTest(test);
        TestDialog first = new TestDialog(test, result);
        first.setOnGradeWithAi(answers -> {
        });
        first.create();
        assertThat(first.isGradeWithAiShown()).as("not before the last question").isFalse();
        first.close();

        // both answered: the dialog opens at the last question
        answerService.record(result, questions.get(0), "1", false);
        answerService.record(result, questions.get(1), "0", false);
        TestDialog dialog = new TestDialog(test, resultService.find(result.getId()));
        List<String> called = new ArrayList<>();
        dialog.setOnGradeWithAi(answers -> called.add("ai"));
        dialog.create();
        assertThat(dialog.isGradeWithAiShown()).isTrue();
        dialog.finishForTest(true);
        assertThat(called).containsExactly("ai");
        assertThat(resultService.find(result.getId()).isFinished()).isTrue();

        // the whole attempt goes to the model, which also writes the summary
        enqueueReview("Wrong choice.", "Keep going.");
        CompletableFuture<List<JudgedQuestion>> judged = new CompletableFuture<>();
        judgingService.judgeWithModel(language, resultService.find(result.getId()), ai, new JudgeCallback() {
            @Override
            public void onJudged(List<JudgedQuestion> j) {
                judged.complete(j);
            }

            @Override
            public void onError(Throwable error) {
                judged.completeExceptionally(error);
            }
        });
        assertThat(judged.get(10, TimeUnit.SECONDS)).hasSize(2);
        assertThat(resultService.find(result.getId()).getAiSummary()).isEqualTo("Keep going.");
    }
}
