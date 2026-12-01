package com.github.enerccio.lingollm.ui.workspace;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.service.GradeTestService;
import com.github.enerccio.lingollm.domain.service.GradeTestService.GradeEvaluation;
import com.github.enerccio.lingollm.domain.service.TestHistoryService;
import com.github.enerccio.lingollm.domain.service.TestHistoryService.TestAttempt;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.dialogs.TestResultDialog;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The tab Tests of a language profile: every attempt at its tests (grade tests, the exercises of lessons, other
 * tests), newest first, with the type, the date, the name, the result (the level for a grade test, the points for the
 * others) and how many answers were right. A grade test shows the impressions of the model under its row. <i>Show
 * Result</i> opens the judged attempt in a {@link TestResultDialog}: every question with the learner's answer, the
 * correct one and the explanation.
 */
@Configurable
public class TestsComponent implements LanguageUIComponent {

    @Autowired
    private Localization loc;

    @Autowired
    private TestHistoryService historyService;

    @Autowired
    private GradeTestService gradeTestService;

    private final LanguageUIBase owner;

    /** An attempt in the table, with the level of a judged grade test. */
    record Row(TestAttempt attempt, CEFR level) {

        String impressions() {
            return attempt.result().getImpressions();
        }
    }

    private final Span emptyText = new Span();
    private Grid<Row> grid;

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

        grid = new Grid<>();
        grid.addClassName(CssStyles.FULL_SIZE);
        grid.addColumn(row -> row.attempt().result().getCreation() == null ? ""
                        : loc.getDateHourFormat().format(row.attempt().result().getCreation()))
                .setHeader(loc.getValue(LL_L.LABEL_DATE)).setAutoWidth(true).setFlexGrow(0)
                .setComparator(Comparator.comparing(row -> row.attempt().result().getCreation(),
                        Comparator.nullsFirst(Comparator.naturalOrder())));
        grid.addColumn(row -> loc.getValue(row.attempt().test().getType().getLabel()))
                .setHeader(loc.getValue(L.LABEL_TYPE)).setAutoWidth(true).setFlexGrow(0).setSortable(true);
        grid.addColumn(row -> StringUtils.defaultString(row.attempt().test().getName()))
                .setHeader(loc.getValue(L.LABEL_NAME)).setFlexGrow(1).setSortable(true);
        grid.addColumn(this::resultText).setHeader(loc.getValue(LL_L.LABEL_RESULT)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(this::rightText).setHeader(loc.getValue(LL_L.LABEL_RIGHT_ANSWERS)).setAutoWidth(true)
                .setFlexGrow(0);
        grid.addComponentColumn(row -> {
            Button show = new Button(loc.getValue(LL_L.LABEL_SHOW_RESULT), Solid.LIST_CHECK.create(), event -> show(row));
            show.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            show.setEnabled(row.attempt().judged());
            return show;
        }).setAutoWidth(true).setFlexGrow(0);

        // the impressions of a grade test under its row
        grid.setItemDetailsRenderer(new ComponentRenderer<>(row -> {
            Div impressions = new Div(StringUtils.defaultString(row.impressions()));
            impressions.addClassName(LingoLLMCssStyles.TEST_RESULT_EXPLANATION);
            return impressions;
        }));
        grid.setDetailsVisibleOnClick(false);

        layout.add(emptyText, grid);
        refresh();
        return layout;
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

    private static boolean isGrade(TestAttempt attempt) {
        return attempt.test().getType() == TestType.GRADE && attempt.judged();
    }

    /** Only for the tests: the rows of the table. */
    List<Row> shownRows() {
        return grid.getListDataView().getItems().toList();
    }

    /** Only for the tests: whether the impressions are shown under the row. */
    boolean impressionsShown(Row row) {
        return grid.isDetailsVisible(row);
    }
}
