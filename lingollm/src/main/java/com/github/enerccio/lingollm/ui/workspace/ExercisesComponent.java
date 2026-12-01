package com.github.enerccio.lingollm.ui.workspace;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.factories.TestQuestionFactory;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionResult;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.TestQuestionFactoryRegistry;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.dialogs.TestResultDialog;
import com.github.enerccio.lingollm.ui.lang.languages.common.TestQuestionHandler;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The tab Exercises of a language profile: every exercise of every lesson, newest lesson first, one row per question
 * and attempt (a lesson whose exercises were not done yet has its questions without answers): the date, the lesson,
 * the level, the question, the learner's answer, the verdict and whether the model graded it. <i>Show Result</i> opens
 * the judged attempt in a {@link TestResultDialog}, which can also have the model grade it (<i>Grade with AI</i>).
 */
@Configurable
public class ExercisesComponent implements LanguageUIComponent {

    @Autowired
    private Localization loc;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private TestQuestionService questionService;

    @Autowired
    private TestResultService resultService;

    @Autowired
    private TestQuestionResultService answerService;

    @Autowired
    private TestQuestionFactoryRegistry questionFactories;

    private final LanguageUIBase owner;

    /**
     * A question of the exercises of a lesson in one attempt.
     *
     * @param result   the attempt, null when the exercises were not done yet
     * @param answer   the answer, null when there is none
     * @param question the question text (the instructions and what it is about)
     * @param yours    the answer as the learner sees it, null when there is none
     */
    record Row(Lesson lesson, Test test, TestResult result, TestQuestion testQuestion, int number,
               TestQuestionResult answer, String question, String yours) {

        boolean judged() {
            return result != null && result.getScore() != null;
        }

        Date date() {
            return result != null && result.getCreation() != null ? result.getCreation() : lesson.getCreation();
        }
    }

    private final Span emptyText = new Span();
    private Grid<Row> grid;

    public ExercisesComponent(LanguageUIBase owner) {
        this.owner = owner;
    }

    @Override
    public String getName() {
        return loc.getValue(LL_L.LABEL_EXERCISES);
    }

    @Override
    public Component create() {
        VerticalLayout layout = new VerticalLayout();
        layout.addClassName(CssStyles.FULL_SIZE);
        layout.setPadding(false);
        emptyText.setText(loc.getValue(LL_L.MSG_NO_EXERCISES));

        grid = new Grid<>();
        grid.addClassName(CssStyles.FULL_SIZE);
        grid.addColumn(row -> row.date() == null ? "" : loc.getDateHourFormat().format(row.date()))
                .setHeader(loc.getValue(LL_L.LABEL_DATE)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(row -> StringUtils.defaultString(row.lesson().getTitle()))
                .setHeader(loc.getValue(LL_L.ENUM_DOMAIN_LESSON)).setWidth("12em").setFlexGrow(1);
        grid.addColumn(row -> row.number() + ".").setHeader("#").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(row -> row.testQuestion().getLevel() == null ? "" : row.testQuestion().getLevel().name())
                .setHeader(loc.getValue(LL_L.LABEL_LEVEL)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(Row::question).setHeader(loc.getValue(LL_L.LABEL_QUESTION)).setWidth("20em").setFlexGrow(3);
        grid.addColumn(this::answerText).setHeader(loc.getValue(LL_L.LABEL_YOUR_ANSWER)).setWidth("12em")
                .setFlexGrow(2);
        grid.addComponentColumn(row -> {
            Span verdict = new Span(verdictText(row));
            String style = verdictStyle(row);
            if (style != null) {
                verdict.addClassName(style);
            }
            return verdict;
        }).setHeader(loc.getValue(LL_L.LABEL_VERDICT)).setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(row -> row.result() != null && row.result().isAiGraded()
                        ? VaadinIcon.MAGIC.create() : new Span())
                .setHeader(loc.getValue(LL_L.LABEL_GRADED_BY_AI)).setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(row -> {
            Button show = new Button(loc.getValue(LL_L.LABEL_SHOW_RESULT), Solid.LIST_CHECK.create(),
                    event -> show(row));
            show.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            show.setEnabled(row.judged());
            return show;
        }).setAutoWidth(true).setFlexGrow(0);
        grid.setMultiSort(false);

        layout.add(emptyText, grid);
        refresh();
        return layout;
    }

    /** The answer of the learner, <i>I don't know</i>, or that the exercises were not done yet. */
    String answerText(Row row) {
        if (row.result() == null || !row.result().isFinished()) {
            return loc.getValue(LL_L.MSG_NOT_ANSWERED);
        }
        return row.yours() == null ? loc.getValue(LL_L.LABEL_DONT_KNOW) : row.yours();
    }

    /** The verdict of a judged answer, else why there is none. */
    String verdictText(Row row) {
        if (row.result() == null || !row.result().isFinished()) {
            return "";
        }
        if (!row.judged()) {
            return loc.getValue(LL_L.MSG_TEST_NOT_JUDGED);
        }
        return loc.getValue(verdict(row).getLabel());
    }

    private String verdictStyle(Row row) {
        if (!row.judged()) {
            return null;
        }
        return switch (verdict(row)) {
            case CORRECT -> CssStyles.TEXT_SUCCESS;
            case WRONG -> CssStyles.TEXT_ERROR;
            default -> null;
        };
    }

    private static TestVerdict verdict(Row row) {
        return row.answer() == null || row.answer().getVerdict() == null ? TestVerdict.WRONG
                : row.answer().getVerdict();
    }

    @Override
    public void refresh() {
        if (grid == null) {
            return;
        }
        try {
            List<Row> rows = findRows();
            grid.setItems(rows);
            grid.setVisible(!rows.isEmpty());
            emptyText.setVisible(rows.isEmpty());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Every question of the exercises of every lesson, newest lesson and newest attempt first. */
    private List<Row> findRows() throws Exception {
        List<Row> rows = new ArrayList<>();
        for (Lesson lesson : lessonService.findNewestFirst(owner.getLanguage())) {
            Test test = lessonService.findTest(lesson);
            if (test == null) {
                continue;
            }
            List<TestQuestion> questions = questionService.findByTest(test);
            if (questions.isEmpty()) {
                continue;
            }
            List<TestResult> attempts = new ArrayList<>(resultService.findByTest(test));
            if (attempts.isEmpty()) {
                addRows(rows, lesson, test, questions, null);
            }
            for (int i = attempts.size() - 1; i >= 0; i--) {
                addRows(rows, lesson, test, questions, attempts.get(i));
            }
        }
        return rows;
    }

    private void addRows(List<Row> rows, Lesson lesson, Test test, List<TestQuestion> questions, TestResult result)
            throws Exception {
        Map<Long, TestQuestionResult> answers = new HashMap<>();
        if (result != null) {
            for (TestQuestionResult answer : answerService.findByTestResult(result)) {
                if (answer.getQuestion() != null) {
                    answers.put(answer.getQuestion().getId(), answer);
                }
            }
        }
        int number = 0;
        for (TestQuestion question : questions) {
            number++;
            TestQuestionResult answer = answers.get(question.getId());
            TestQuestionFactory factory = questionFactories.getFactory(question);
            TestQuestionHandler<?> handler = factory == null ? null : factory.createHandler(test, question);
            String text = "";
            String yours = null;
            if (handler != null) {
                text = StringUtils.defaultString(handler.getInstructionsText());
                String context = handler.getContextText();
                if (StringUtils.isNotBlank(context)) {
                    text = text.isEmpty() ? context : text + " " + context;
                }
                if (answer != null && !answer.isDontKnow() && answer.getAnswer() != null) {
                    yours = handler.describeAnswer(answer.getAnswer());
                }
            }
            rows.add(new Row(lesson, test, result, question, number, answer, text, yours));
        }
    }

    @Override
    public void onEnter() {
        refresh();
    }

    @Override
    public void onLeave() {
    }

    /** Opens the judged attempt with every question, where the model can also grade it. */
    void show(Row row) {
        if (!row.judged()) {
            return;
        }
        try {
            TestResultDialog dialog = new TestResultDialog(row.test(), row.result(), null);
            dialog.setOnGraded(this::refresh);
            dialog.create();
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Only for the tests: the rows of the table. */
    List<Row> shownRows() {
        return grid.getListDataView().getItems().toList();
    }
}
