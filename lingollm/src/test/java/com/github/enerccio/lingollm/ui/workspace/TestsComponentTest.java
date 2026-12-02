package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.factories.impl.PlainGroupFactory;
import com.github.enerccio.lingollm.domain.factories.impl.SingleChoiceFactory;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionGroup;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.service.GradeTestService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgeCallback;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgedQuestion;
import com.github.enerccio.lingollm.domain.service.TestQuestionGroupService;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.TestService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.dialogs.TestResultDialog;
import com.github.enerccio.lingollm.ui.lang.languages.German;
import com.github.enerccio.lingollm.ui.lang.languages.common.TestQuestionHandler;
import com.github.enerccio.lingollm.ui.workspace.TestsComponent.Row;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Tests tab lists every attempt of the profile, newest first, with its type, result and right answers; a grade
 * test shows the impressions under its row, and a judged attempt opens its detailed result.
 */
class TestsComponentTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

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

    @Autowired
    private GradeTestService gradeTestService;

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

    /** A test of single choice questions (a, b, c; b is right), one per level given. */
    private Test test(String name, TestType type, CEFR... levels) throws Exception {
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
        for (int i = 0; i < levels.length; i++) {
            TestQuestion question = new TestQuestion();
            question.setLanguage(language);
            question.setParentTest(test);
            question.setQuestionGroup(group);
            question.setOrdinal(i);
            question.setLevel(levels[i]);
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

    /** An attempt with the answers given ("1" is right), finished or not. */
    private TestResult attempt(Test test, boolean finished, String... answers) throws Exception {
        TestResult result = resultService.start(test);
        List<TestQuestion> questions = questionService.findByTest(test);
        for (int i = 0; i < answers.length; i++) {
            answerService.record(result, questions.get(i), answers[i], false);
        }
        result.setFinished(finished);
        result = resultService.save(result);
        Thread.sleep(5);
        return result;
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

    @org.junit.jupiter.api.Test
    void everyAttemptIsListedWithItsResultAndAGradeTestWithItsImpressions() throws Exception {
        German german = new German(Languages.GERMAN, null);
        german.setLanguage(language);
        TestsComponent tab = new TestsComponent(german);
        tab.create();
        assertThat(tab.shownRows()).isEmpty();

        // a grade test: A1 and A2 right, the rest wrong; the model explains it and writes the impressions
        Test grade = test("Level test", TestType.GRADE, CEFR.values());
        TestResult gradeResult = attempt(grade, true, "1", "1", "0", "0", "2", "0");
        JsonArray questions = new JsonArray();
        for (int i = 1; i <= 6; i++) {
            JsonObject question = new JsonObject();
            question.addProperty("number", i);
            question.addProperty("verdict", "CORRECT");
            question.addProperty("explanation", "Because " + i + ".");
            questions.add(question);
        }
        JsonObject evaluation = new JsonObject();
        evaluation.add("questions", questions);
        evaluation.addProperty("impressions", "Knows the basics.");
        llm.enqueue(MockLLMResponse.text(evaluation.toString()));
        judge(gradeResult);

        // a quiz judged by the server, then one not finished
        Test quiz = test("Quiz", TestType.REGULAR, CEFR.A1, CEFR.A1);
        TestResult quizResult = attempt(quiz, true, "1", "2");
        judge(quizResult);
        attempt(test("Lesson exercises", TestType.LESSON, CEFR.A1), false, "1");

        // judging keeps the numbers on the attempt, the list does not load the answers
        TestResult judgedQuiz = resultService.find(quizResult.getId());
        assertThat(judgedQuiz.getQuestionCount()).isEqualTo(2);
        assertThat(judgedQuiz.getCorrectCount()).isEqualTo(1);
        assertThat(judgedQuiz.getPartialCount()).isZero();
        assertThat(judgedQuiz.getLevel()).as("not a grade test").isNull();
        assertThat(resultService.find(gradeResult.getId()).getLevel()).as("the level comes with apply").isNull();

        tab.refresh();
        List<Row> rows = tab.shownRows();
        assertThat(rows).extracting(row -> row.attempt().test().getName())
                .containsExactly("Lesson exercises", "Quiz", "Level test");

        Row unfinished = rows.get(0);
        assertThat(tab.resultText(unfinished)).isEqualTo("Not finished");
        assertThat(tab.rightText(unfinished)).isEmpty();
        assertThat(tab.impressionsShown(unfinished)).isFalse();

        Row quizRow = rows.get(1);
        assertThat(tab.resultText(quizRow)).isEqualTo("2 of 4 points");
        assertThat(tab.rightText(quizRow)).isEqualTo("1 of 2 (0 partly)");
        assertThat(tab.impressionsShown(quizRow)).isFalse();

        Row gradeRow = rows.get(2);
        assertThat(tab.resultText(gradeRow)).isEqualTo("A2 - Elementary · 4 of 12 points");
        assertThat(tab.rightText(gradeRow)).isEqualTo("2 of 6 (0 partly)");
        assertThat(gradeRow.impressions()).isEqualTo("Knows the basics.");
        assertThat(tab.impressionsShown(gradeRow)).isTrue();

        // the level is kept on the attempt when it is applied; an attempt without the numbers is counted from its
        // answers
        gradeTestService.apply(language, gradeResult, ((LanguageUIBase) german).getDefinition());
        assertThat(resultService.find(gradeResult.getId()).getLevel()).isEqualTo(CEFR.A2);
        judgedQuiz.setQuestionCount(null);
        judgedQuiz.setCorrectCount(null);
        judgedQuiz.setPartialCount(null);
        resultService.save(judgedQuiz);
        tab.refresh();
        rows = tab.shownRows();
        assertThat(tab.rightText(rows.get(1))).isEqualTo("1 of 2 (0 partly)");
        assertThat(tab.resultText(rows.get(2))).isEqualTo("A2 - Elementary · 4 of 12 points");
        gradeRow = rows.get(2);

        // the detailed result of the quiz: every question with the learner's answer, the right one
        TestResultDialog dialog = new TestResultDialog(quizRow.attempt().test(), quizRow.attempt().result(), null);
        dialog.create();
        assertThat(dialog.itemTexts()).hasSize(2);
        assertThat(dialog.itemTexts().get(1)).contains("Your answer: c").contains("Correct answer: b");
        tab.show(gradeRow);
    }

    @org.junit.jupiter.api.Test
    void aTestOfTheTabCanBeContinuedOrGradedFromItsRow() throws Exception {
        German german = new German(Languages.GERMAN, null);
        german.setLanguage(language);
        TestsComponent tab = new TestsComponent(german);
        tab.create();

        // nothing practised yet: no test is written
        tab.newTest();
        assertThat(llm.getCompletionRequests()).isEmpty();

        Test quiz = test("Test of today", TestType.REGULAR, CEFR.A1, CEFR.A1);
        attempt(quiz, false, "1");
        Test answered = test("Test of yesterday", TestType.REGULAR, CEFR.A1);
        attempt(answered, true, "1");
        attempt(test("Lesson exercises", TestType.LESSON, CEFR.A1), false, "1");
        tab.refresh();
        List<Row> rows = tab.shownRows();
        assertThat(rows).extracting(row -> row.attempt().test().getName())
                .containsExactly("Lesson exercises", "Test of yesterday", "Test of today");
        assertThat(rows).extracting(tab::actionText).containsExactly("Show Result", "Grade with AI", "Continue");
    }
}
