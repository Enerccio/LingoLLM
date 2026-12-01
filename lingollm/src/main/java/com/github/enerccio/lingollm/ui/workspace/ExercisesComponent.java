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
import com.vaadin.flow.component.treegrid.TreeGrid;
import com.vaadin.flow.data.provider.hierarchy.AbstractBackEndHierarchicalDataProvider;
import com.vaadin.flow.data.provider.hierarchy.HierarchicalQuery;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The tab Exercises of a language profile: the exercises of every lesson as a tree, newest lesson first. A top row is
 * one attempt (or a lesson whose exercises were not done yet) with its date, lesson, score, whether the model graded it
 * and <i>Show Result</i>, which opens the judged attempt in a {@link TestResultDialog} (where the model can also grade
 * it, <i>Grade with AI</i>). Expanded, it shows its questions: the number, level, question, the learner's answer and
 * the verdict. The questions are loaded only when a row is expanded.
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
     * An attempt at the exercises of a lesson (a top row: {@code testQuestion} is null, {@code number} the number of
     * questions), or a question of it in that attempt.
     *
     * @param result   the attempt, null when the exercises were not done yet
     * @param answer   the answer, null when there is none
     * @param question the question text (the instructions and what it is about)
     * @param yours    the answer as the learner sees it, null when there is none
     */
    record Row(Lesson lesson, Test test, TestResult result, TestQuestion testQuestion, int number,
               TestQuestionResult answer, String question, String yours) {

        /** An attempt (a top row), not a question. */
        boolean attempt() {
            return testQuestion == null;
        }

        boolean judged() {
            return result != null && result.getScore() != null;
        }

        Date date() {
            return result != null && result.getCreation() != null ? result.getCreation() : lesson.getCreation();
        }
    }

    private final Span emptyText = new Span();
    private TreeGrid<Row> grid;
    private final Map<Row, List<Row>> children = new HashMap<>();
    private List<Row> attempts = List.of();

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

        grid = new TreeGrid<>();
        grid.addClassName(CssStyles.FULL_SIZE);
        grid.addHierarchyColumn(row -> row.attempt() ? StringUtils.defaultString(row.lesson().getTitle()) : "")
                .setHeader(loc.getValue(LL_L.ENUM_DOMAIN_LESSON)).setWidth("16em").setFlexGrow(1);
        grid.addColumn(row -> !row.attempt() || row.date() == null ? "" : loc.getDateHourFormat().format(row.date()))
                .setHeader(loc.getValue(LL_L.LABEL_DATE)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(row -> row.attempt() ? "" : row.number() + ".").setHeader("#").setAutoWidth(true)
                .setFlexGrow(0);
        grid.addColumn(row -> row.attempt() || row.testQuestion().getLevel() == null ? ""
                        : row.testQuestion().getLevel().name())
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
        grid.addComponentColumn(row -> row.attempt() && row.result() != null && row.result().isAiGraded()
                        ? VaadinIcon.MAGIC.create() : new Span())
                .setHeader(loc.getValue(LL_L.LABEL_GRADED_BY_AI)).setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(row -> {
            if (!row.attempt()) {
                return new Span();
            }
            Button show = new Button(loc.getValue(LL_L.LABEL_SHOW_RESULT), Solid.LIST_CHECK.create(),
                    event -> show(row));
            show.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            show.setEnabled(row.judged());
            return show;
        }).setAutoWidth(true).setFlexGrow(0);
        grid.setDataProvider(new AbstractBackEndHierarchicalDataProvider<Row, Void>() {
            @Override
            protected Stream<Row> fetchChildrenFromBackEnd(HierarchicalQuery<Row, Void> query) {
                List<Row> rows = query.getParent() == null ? attempts : childrenOf(query.getParent());
                return rows.stream().skip(query.getOffset()).limit(query.getLimit());
            }

            @Override
            public int getChildCount(HierarchicalQuery<Row, Void> query) {
                return query.getParent() == null ? attempts.size() : query.getParent().number();
            }

            @Override
            public boolean hasChildren(Row row) {
                return row.attempt() && row.number() > 0;
            }
        });

        layout.add(emptyText, grid);
        refresh();
        return layout;
    }

    /** The answer of the learner, <i>I don't know</i>, or that the exercises were not done yet. */
    String answerText(Row row) {
        if (row.attempt()) {
            return row.result() == null ? loc.getValue(LL_L.MSG_NOT_ANSWERED) : "";
        }
        if (row.result() == null || !row.result().isFinished()) {
            return loc.getValue(LL_L.MSG_NOT_ANSWERED);
        }
        return row.yours() == null ? loc.getValue(LL_L.LABEL_DONT_KNOW) : row.yours();
    }

    /** The verdict of a judged answer or the score of an attempt, else why there is none. */
    String verdictText(Row row) {
        if (row.attempt()) {
            if (row.result() == null) {
                return "";
            }
            if (!row.result().isFinished()) {
                return loc.getValue(LL_L.MSG_TEST_NOT_FINISHED);
            }
            if (!row.judged()) {
                return loc.getValue(LL_L.MSG_TEST_NOT_JUDGED);
            }
            return String.format(loc.getValue(LL_L.MSG_POINTS), row.result().getScore(), row.result().getMaxScore());
        }
        if (row.result() == null || !row.result().isFinished()) {
            return "";
        }
        if (!row.judged()) {
            return loc.getValue(LL_L.MSG_TEST_NOT_JUDGED);
        }
        return loc.getValue(verdict(row).getLabel());
    }

    private String verdictStyle(Row row) {
        if (!row.judged() || row.attempt()) {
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
            Set<Long> expanded = new HashSet<>();
            for (Row row : attempts) {
                if (grid.isExpanded(row)) {
                    expanded.add(key(row));
                }
            }
            children.clear();
            attempts = findAttempts();
            grid.getDataProvider().refreshAll();
            // what was open stays open
            grid.expand(attempts.stream().filter(row -> expanded.contains(key(row))).toList());
            grid.setVisible(!attempts.isEmpty());
            emptyText.setVisible(attempts.isEmpty());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Tells the same attempt (or lesson without one) apart after a refresh. */
    private static Long key(Row row) {
        return row.result() != null ? row.result().getId() : -row.lesson().getId();
    }

    /** An attempt at the exercises of every lesson, newest lesson and newest attempt first. */
    private List<Row> findAttempts() throws Exception {
        List<Row> rows = new ArrayList<>();
        for (Lesson lesson : lessonService.findNewestFirst(owner.getLanguage())) {
            Test test = lessonService.findTest(lesson);
            if (test == null) {
                continue;
            }
            int questions = questionService.findByTest(test).size();
            if (questions == 0) {
                continue;
            }
            List<TestResult> results = resultService.findByTest(test);
            if (results.isEmpty()) {
                rows.add(new Row(lesson, test, null, null, questions, null, "", null));
            }
            for (int i = results.size() - 1; i >= 0; i--) {
                rows.add(new Row(lesson, test, results.get(i), null, questions, null, "", null));
            }
        }
        return rows;
    }

    /** The questions of an attempt with its answers, loaded when it is expanded first. */
    List<Row> childrenOf(Row attempt) {
        return children.computeIfAbsent(attempt, key -> {
            try {
                return questionRows(attempt);
            } catch (Exception e) {
                UIUtils.internalServerError(loc, e);
                return List.of();
            }
        });
    }

    private List<Row> questionRows(Row attempt) throws Exception {
        Lesson lesson = attempt.lesson();
        Test test = attempt.test();
        TestResult result = attempt.result();
        List<Row> rows = new ArrayList<>();
        Map<Long, TestQuestionResult> answers = new HashMap<>();
        if (result != null) {
            for (TestQuestionResult answer : answerService.findByTestResult(result)) {
                if (answer.getQuestion() != null) {
                    answers.put(answer.getQuestion().getId(), answer);
                }
            }
        }
        int number = 0;
        for (TestQuestion question : questionService.findByTest(test)) {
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
        return rows;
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

    /** Only for the tests: the top rows of the table, one per attempt. */
    List<Row> shownRows() {
        return attempts;
    }

    /** Only for the tests: whether the attempt is expanded. */
    boolean isExpanded(Row row) {
        return grid.isExpanded(row);
    }

    /** Only for the tests: expands the attempt. */
    void expand(Row row) {
        grid.expand(row);
    }
}
