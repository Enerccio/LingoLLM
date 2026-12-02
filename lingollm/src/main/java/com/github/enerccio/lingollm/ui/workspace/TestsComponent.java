package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.ui.components.ViewSettings;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.service.GradeTestService;
import com.github.enerccio.lingollm.domain.service.GradeTestService.GradeEvaluation;
import com.github.enerccio.lingollm.domain.service.TestHistoryService;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService.TestCallback;
import com.github.enerccio.lingollm.domain.service.LessonGenerationService.NothingToLearnException;
import com.github.enerccio.lingollm.domain.service.PracticeTestService;
import com.github.enerccio.lingollm.domain.service.TestHistoryService.TestAttempt;
import com.github.enerccio.lingollm.domain.service.TestJudgingService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgeCallback;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgedQuestion;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.TestService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.dialogs.TestDialog;
import com.github.enerccio.lingollm.ui.dialogs.TestGenerationDialog;
import com.github.enerccio.lingollm.ui.dialogs.TestResultDialog;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.server.VaadinSession;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.text.DateFormat;
import java.util.Date;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The tab Tests of a language profile: every attempt at its tests (grade tests, the exercises of lessons, other
 * tests), newest first, with the type, the date, the name, the result (the level for a grade test, the points for the
 * others) and how many answers were right. A grade test shows the impressions of the model under its row. <i>Show
 * Result</i> opens the judged attempt in a {@link TestResultDialog}: every question with the learner's answer, the
 * correct one and the explanation.
 * <p>
 * <i>Take new test</i> has the model write a test of what the learner has practised ({@link PracticeTestService}),
 * opens it at once and has the model grade the answers when it is finished
 * ({@link TestJudgingService#judgeWithModel}), then shows the result. An unfinished attempt at such a test can be
 * continued from its row (<i>Continue</i>), a finished one the model has not graded yet graded (<i>Grade with AI</i>).
 */
@Configurable
public class TestsComponent implements LanguageUIComponent {

    private static final Logger log = LoggerFactory.getLogger(TestsComponent.class);

    @Autowired
    private Localization loc;

    @Autowired
    private TestHistoryService historyService;

    @Autowired
    private GradeTestService gradeTestService;

    @Autowired
    private PracticeTestService practiceTestService;

    @Autowired
    private TestService testService;

    @Autowired
    private TestResultService testResultService;

    @Autowired
    private TestJudgingService judgingService;

    private final LanguageUIBase owner;

    /** An attempt in the table, with the level of a judged grade test. */
    record Row(TestAttempt attempt, CEFR level) {

        String impressions() {
            return attempt.result().getImpressions();
        }
    }

    private final Span emptyText = new Span();
    private final Button newTestButton = new Button();
    private Grid<Row> grid;

    // set while the model writes a test or grades the answers
    private CancellationToken working;
    private TestGenerationDialog workingDialog;

    public TestsComponent(LanguageUIBase owner) {
        this.owner = owner;
    }

    @Override
    public String getName() {
        return loc.getValue(LL_L.LABEL_TESTS);
    }

    @Override
    public Component create() {
        VerticalLayout layout = new VerticalLayout();
        layout.addClassName(CssStyles.FULL_SIZE);
        layout.setPadding(false);
        emptyText.setText(loc.getValue(LL_L.MSG_NO_TESTS));
        newTestButton.setText(loc.getValue(LL_L.LABEL_TAKE_NEW_TEST));
        newTestButton.setIcon(Solid.ROBOT.create());
        newTestButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        newTestButton.addClickListener(event -> newTest());

        grid = new Grid<>();
        grid.addClassName(CssStyles.FULL_SIZE);
        grid.addColumn(row -> row.attempt().result().getCreation() == null ? ""
                        : loc.getDateHourFormat().format(row.attempt().result().getCreation()))
                .setHeader(loc.getValue(LL_L.LABEL_DATE)).setKey("date").setAutoWidth(true).setFlexGrow(0)
                .setComparator(Comparator.comparing(row -> row.attempt().result().getCreation(),
                        Comparator.nullsFirst(Comparator.naturalOrder())));
        grid.addColumn(row -> loc.getValue(row.attempt().test().getType().getLabel()))
                .setHeader(loc.getValue(L.LABEL_TYPE)).setKey("type").setAutoWidth(true).setFlexGrow(0).setSortable(true);
        grid.addColumn(row -> StringUtils.defaultString(row.attempt().test().getName()))
                .setHeader(loc.getValue(L.LABEL_NAME)).setKey("name").setFlexGrow(1).setSortable(true);
        grid.addColumn(this::resultText).setHeader(loc.getValue(LL_L.LABEL_RESULT)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(this::rightText).setHeader(loc.getValue(LL_L.LABEL_RIGHT_ANSWERS)).setAutoWidth(true)
                .setFlexGrow(0);
        grid.addComponentColumn(this::actionButton).setAutoWidth(true).setFlexGrow(0);

        // the impressions of a grade test under its row
        grid.setItemDetailsRenderer(new ComponentRenderer<>(row -> {
            Div impressions = new Div(StringUtils.defaultString(row.impressions()));
            impressions.addClassName(LingoLLMCssStyles.TEST_RESULT_EXPLANATION);
            return impressions;
        }));
        grid.setDetailsVisibleOnClick(false);

        layout.add(newTestButton, emptyText, grid);
        ViewSettings view = new ViewSettings(owner::getLanguage, "tests");
        view.sort("sort", grid);
        view.restore();
        refresh();
        return layout;
    }

    /**
     * The button of a row: <i>Continue</i> for an unfinished attempt at a test of the tab, <i>Grade with AI</i> for a
     * finished one not graded yet, else <i>Show Result</i> (enabled once the answers are judged).
     */
    private Button actionButton(Row row) {
        TestAttempt attempt = row.attempt();
        Button button;
        if (isPractice(attempt) && !attempt.result().isFinished()) {
            button = new Button(loc.getValue(LL_L.LABEL_CONTINUE_TEST), Solid.PEN.create(),
                    event -> take(attempt.test(), attempt.result(), null));
        } else if (isPractice(attempt) && !attempt.judged()) {
            button = new Button(loc.getValue(LL_L.LABEL_GRADE_WITH_AI), Solid.ROBOT.create(),
                    event -> grade(attempt.test(), attempt.result(), null));
        } else {
            button = new Button(loc.getValue(LL_L.LABEL_SHOW_RESULT), Solid.LIST_CHECK.create(), event -> show(row));
            button.setEnabled(attempt.judged());
        }
        button.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        return button;
    }

    /** The level of a grade test, the points of the others, or why there is no result. */
    String resultText(Row row) {
        TestAttempt attempt = row.attempt();
        if (!attempt.result().isFinished()) {
            return loc.getValue(LL_L.MSG_TEST_NOT_FINISHED);
        }
        if (!attempt.judged()) {
            return loc.getValue(LL_L.MSG_TEST_NOT_JUDGED);
        }
        String points = String.format(loc.getValue(LL_L.MSG_POINTS), attempt.result().getScore(),
                attempt.result().getMaxScore());
        return row.level() == null ? points : loc.getValue(row.level().getLabel()) + " · " + points;
    }

    /** How many of the questions were answered right, empty until the answers are judged. */
    String rightText(Row row) {
        TestAttempt attempt = row.attempt();
        if (!attempt.judged()) {
            return "";
        }
        return String.format(loc.getValue(LL_L.MSG_RIGHT_OF), attempt.correct(), attempt.questions(), attempt.partial());
    }

    @Override
    public void refresh() {
        if (grid == null) {
            return;
        }
        try {
            List<Row> rows = new ArrayList<>();
            for (TestAttempt attempt : historyService.findAttempts(owner.getLanguage())) {
                // the attempt keeps its level; one judged before it did is evaluated
                CEFR level = attempt.result().getLevel();
                if (level == null && isGrade(attempt)) {
                    level = gradeTestService.evaluate(attempt.result(), owner.getDefinition()).level();
                }
                rows.add(new Row(attempt, level));
            }
            grid.setItems(rows);
            for (Row row : rows) {
                grid.setDetailsVisible(row, StringUtils.isNotBlank(row.impressions()));
            }
            grid.setVisible(!rows.isEmpty());
            emptyText.setVisible(rows.isEmpty());
            newTestButton.setEnabled(owner.getLanguage() != null && owner.getLanguage().getId() != null);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @Override
    public void onEnter() {
        refresh();
    }

    @Override
    public void onLeave() {
    }

    /** Opens the judged attempt with every question, the answers and the explanations. */
    void show(Row row) {
        if (!row.attempt().judged()) {
            return;
        }
        try {
            GradeEvaluation evaluation = isGrade(row.attempt())
                    ? gradeTestService.evaluate(row.attempt().result(), owner.getDefinition()) : null;
            TestResultDialog dialog = new TestResultDialog(row.attempt().test(), row.attempt().result(), evaluation);
            dialog.setOnGraded(this::refresh);
            dialog.create();
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Writes a new test of what the learner has practised, with the model chosen first. */
    void newTest() {
        if (working != null) {
            return;
        }
        try {
            if (practiceTestService.pick(owner.getLanguage()).isEmpty()) {
                Notification.warning(loc.getValue(LL_L.MSG_NOTHING_PRACTISED));
                return;
            }
            new ModelChooser().choose(ModelTask.TESTS, loc.getValue(LL_L.LABEL_GENERATING_TEST),
                    LL_L.MSG_GRADE_TEST_NO_MODEL, this::write);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void write(AI ai) {
        UI ui = UI.getCurrent();
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        try {
            openWorkingDialog(LL_L.LABEL_GENERATING_TEST, loc.getValue(LL_L.MSG_WRITING_TEST));
            String name = String.format(loc.getValue(LL_L.MSG_PRACTICE_TEST_NAME),
                    DateFormat.getDateInstance(DateFormat.MEDIUM, loc.getLocale()).format(new Date()));
            CancellationToken token = practiceTestService.create(owner.getLanguage(), ai, name, new TestCallback() {
                @Override
                public void onTest(Test test) {
                    access(ui, attributes, () -> {
                        if (working == null) {
                            return;
                        }
                        stopWorking();
                        refresh();
                        take(test, null, ai);
                    });
                }

                @Override
                public void onError(Throwable error) {
                    access(ui, attributes, () -> {
                        if (working == null) {
                            return;
                        }
                        stopWorking();
                        Notification.error(String.format(loc.getValue(LL_L.MSG_GRADE_TEST_FAILED),
                                InferenceErrors.messageOf(loc, error)), Notification.DURATION_INFINITE);
                    });
                }

                @Override
                public void onCancel() {
                    access(ui, attributes, () -> stopWorking());
                }

                @Override
                public void onProgress(int done, int total) {
                    access(ui, attributes, () -> {
                        if (workingDialog != null) {
                            workingDialog.setProgress(done, total);
                        }
                    });
                }
            });
            if (working != null) {
                working = token;
            }
        } catch (NothingToLearnException e) {
            stopWorking();
            Notification.warning(loc.getValue(LL_L.MSG_NOTHING_PRACTISED));
        } catch (Exception e) {
            stopWorking();
            UIUtils.internalServerError(loc, e);
        }
    }

    /**
     * Opens the test: the attempt given (unfinished), else a new one. Finishing it has the answers graded by the model
     * (the given one, else it is chosen then).
     */
    void take(Test test, TestResult result, AI ai) {
        try {
            Test loaded = testService.find(test.getId());
            if (loaded == null) {
                refresh();
                return;
            }
            TestResult attempt = result != null ? result : testResultService.start(loaded);
            TestDialog dialog = new TestDialog(loaded, attempt);
            dialog.setOnFinish(answers -> grade(loaded, attempt, ai));
            dialog.setOnClose(this::refresh);
            dialog.create();
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /**
     * Has every answer of the finished attempt graded by the model of grading ({@link ModelTask#GRADING}); when the
     * settings name none, by the given one (that wrote the test), else it is chosen then.
     */
    void grade(Test test, TestResult result, AI ai) {
        if (working != null) {
            return;
        }
        try {
            new ModelChooser().choose(ModelTask.GRADING, loc.getValue(LL_L.LABEL_GRADE_WITH_AI),
                    LL_L.MSG_JUDGING_NO_MODEL, ai, chosen -> startGrading(test, result, chosen));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void startGrading(Test test, TestResult result, AI ai) {
        UI ui = UI.getCurrent();
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        try {
            openWorkingDialog(LL_L.LABEL_JUDGING_ANSWERS, loc.getValue(LL_L.MSG_JUDGING_ANSWERS));
            CancellationToken token = judgingService.judgeWithModel(owner.getLanguage(), result, ai,
                    new JudgeCallback() {
                        @Override
                        public void onJudged(List<JudgedQuestion> judged) {
                            access(ui, attributes, () -> {
                                if (working == null) {
                                    return;
                                }
                                stopWorking();
                                refresh();
                                openResult(test, result);
                            });
                        }

                        @Override
                        public void onError(Throwable error) {
                            access(ui, attributes, () -> {
                                if (working == null) {
                                    return;
                                }
                                stopWorking();
                                refresh();
                                Notification.error(String.format(loc.getValue(LL_L.MSG_ANSWERS_NOT_JUDGED),
                                        InferenceErrors.messageOf(loc, error)), Notification.DURATION_INFINITE);
                            });
                        }

                        @Override
                        public void onCancel() {
                            access(ui, attributes, () -> {
                                stopWorking();
                                refresh();
                            });
                        }
                    });
            if (working != null) {
                working = token;
            }
        } catch (Exception e) {
            stopWorking();
            UIUtils.internalServerError(loc, e);
        }
    }

    private void openResult(Test test, TestResult result) {
        try {
            TestResult loaded = testResultService.find(result.getId());
            TestResultDialog dialog = new TestResultDialog(test, loaded != null ? loaded : result, null);
            dialog.setOnGraded(this::refresh);
            dialog.create();
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void openWorkingDialog(LL_L title, String status) {
        working = new CancellationToken();
        workingDialog = new TestGenerationDialog(title, this::stopWorking);
        workingDialog.create();
        workingDialog.setStatus(status);
        workingDialog.open();
    }

    private void stopWorking() {
        CancellationToken token = working;
        working = null;
        if (workingDialog != null) {
            workingDialog.close();
            workingDialog = null;
        }
        if (token != null && !token.isCancelled()) {
            token.cancel();
        }
    }

    /**
     * Runs the change in the session of the user: at once when this thread holds the session, else from the thread of
     * the inference through {@code ui.access}.
     */
    private void access(UI ui, RequestAttributes attributes, Runnable change) {
        VaadinSession session = ui == null ? null : ui.getSession();
        if (session == null || session.hasLock()) {
            change.run();
            return;
        }
        try {
            ui.access(() -> {
                try (InRequestScope _ = new InRequestScope(attributes)) {
                    change.run();
                } catch (Exception e) {
                    UIUtils.internalServerError(loc, e);
                }
            });
        } catch (UIDetachedException e) {
            log.warn("The UI is gone, the test is not shown");
        }
    }

    /** Whether the attempt is at a test of this tab (not a grade test, a lesson or a story). */
    private static boolean isPractice(TestAttempt attempt) {
        return attempt.test().getType() == TestType.REGULAR;
    }

    private static boolean isGrade(TestAttempt attempt) {
        return attempt.test().getType() == TestType.GRADE && attempt.judged();
    }

    /** Only for the tests: the rows of the table. */
    List<Row> shownRows() {
        return grid.getListDataView().getItems().toList();
    }

    /** Only for the tests: the text of the button of the row. */
    String actionText(Row row) {
        return actionButton(row).getText();
    }

    /** Only for the tests: whether the impressions are shown under the row. */
    boolean impressionsShown(Row row) {
        return grid.isDetailsVisible(row);
    }
}
