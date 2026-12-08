package com.github.enerccio.lingollm.ui.workspace;

import com.google.gson.JsonPrimitive;
import com.github.enerccio.lingollm.ui.components.ViewSettings;
import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.model.impl.DailyStatistic;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.ReviewRecordService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.dto.ReviewCounts;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.HeaderRow;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * The tab Statistics of a language profile: for a period (the last 7, 30, 90 or 365 days) the days active, the logins,
 * the lessons and the SRS changes as tiles, the current streak (days in a row with a login or answers on WaniKani or
 * Bunpro), and a grid of the active days, newest first, with the answers on WaniKani or Bunpro (when the period has
 * some) and the SRS changes of the words, of the glyphs of each script of the language and of the grammar points. The reviews
 * and their share of right answers count the answers given in the app; the practice on WaniKani and Bunpro that their
 * synchronizations recorded has tiles of its own (only when there is some in the period).
 */
@Configurable
public class StatisticsComponent implements LanguageUIComponent {

    /** The periods to choose from, in days. */
    static final List<Integer> PERIODS = List.of(7, 30, 90, 365);

    @Autowired
    private Localization loc;

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private ReviewRecordService reviewRecordService;

    private final LanguageUIBase owner;

    private final ComboBox<Integer> periodCombo = new ComboBox<>();
    private final ViewSettings view;
    private final Div tiles = new Div();
    private final Span emptyText = new Span();
    private Grid<DailyStatistic> grid;
    /** The answers given on WaniKani or Bunpro per day; shown when the period has some. */
    private Grid.Column<DailyStatistic> outsideColumn;
    private List<DailyStatistic> days = List.of();

    public StatisticsComponent(LanguageUIBase owner) {
        this.owner = owner;
        this.view = new ViewSettings(owner::getLanguage, "statistics");
    }

    @Override
    public String getName() {
        return loc.getValue(LL_L.LABEL_STATISTICS);
    }

    @Override
    public Component create() {
        VerticalLayout layout = new VerticalLayout();
        layout.addClassName(CssStyles.FULL_SIZE);
        layout.setPadding(false);

        periodCombo.setLabel(loc.getValue(LL_L.LABEL_PERIOD));
        periodCombo.setItems(PERIODS);
        periodCombo.setItemLabelGenerator(period -> String.format(loc.getValue(LL_L.MSG_LAST_DAYS), period));
        periodCombo.setValue(30);
        periodCombo.addValueChangeListener(event -> {
            if (event.getValue() != null && !view.isRestoring()) {
                refresh();
            }
        });
        tiles.addClassName(LingoLLMCssStyles.STAT_TILES);
        emptyText.setText(loc.getValue(LL_L.MSG_NO_ACTIVITY));

        grid = new Grid<>();
        grid.addClassName(CssStyles.FULL_SIZE);
        createColumns();
        layout.add(periodCombo, tiles, emptyText, grid);
        view.value("period", periodCombo, period -> period == null ? null : new JsonPrimitive(period), stored -> {
            int period = stored.getAsInt();
            if (!PERIODS.contains(period)) {
                throw new IllegalArgumentException("no such period " + period);
            }
            return period;
        });
        view.restore();
        refresh();
        return layout;
    }

    /** The columns of the days, with one of SRS changes per glyph script of the language (made once). */
    private void createColumns() {
        grid.addColumn(day -> day.getDay().toString()).setHeader(loc.getValue(LL_L.LABEL_DAY))
                .setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(DailyStatistic::getLogins).setHeader(loc.getValue(LL_L.LABEL_LOGINS));
        grid.addColumn(DailyStatistic::getLessons).setHeader(loc.getValue(LL_L.LABEL_LESSONS));
        outsideColumn = grid.addColumn(DailyStatistic::getOutsideReviews)
                .setHeader(loc.getValue(LL_L.LABEL_REVIEWS_ELSEWHERE));
        List<Grid.Column<DailyStatistic>> srs = new ArrayList<>();
        srs.add(grid.addColumn(DailyStatistic::getWordSrsChanges).setHeader(loc.getValue(LL_L.LABEL_WORDS)));
        for (GlyphScript script : owner.getGlyphScripts()) {
            srs.add(grid.addColumn(day -> day.getGlyphSrsChanges(script)).setHeader(loc.getValue(script.getLabel())));
        }
        srs.add(grid.addColumn(DailyStatistic::getGrammarSrsChanges).setHeader(loc.getValue(LL_L.LABEL_GRAMMAR)));
        HeaderRow group = grid.prependHeaderRow();
        group.join(srs.toArray(Grid.Column[]::new)).setText(loc.getValue(LL_L.LABEL_SRS_CHANGES));
    }

    private Component tile(LL_L label, int value) {
        return tile(label, String.valueOf(value));
    }

    private Component tile(LL_L label, String value) {
        Span number = new Span(value);
        number.addClassName(LingoLLMCssStyles.STAT_VALUE);
        Span text = new Span(loc.getValue(label));
        text.addClassName(LingoLLMCssStyles.STAT_LABEL);
        Div tile = new Div(number, text);
        tile.addClassName(LingoLLMCssStyles.STAT_TILE);
        return tile;
    }

    private static String percent(ReviewCounts counts) {
        return counts.percentRight() < 0 ? "-" : counts.percentRight() + " %";
    }

    private int sum(ToIntFunction<DailyStatistic> value) {
        return days.stream().mapToInt(value).sum();
    }

    private static boolean isActive(DailyStatistic day) {
        return day.isActive() || day.getLessons() > 0 || day.getSrsChanges() > 0;
    }

    /** Loads the statistics of the profile for the period again. */
    @Override
    public void refresh() {
        if (grid == null) {
            return;
        }
        try {
            Language language = owner.getLanguage();
            int period = periodCombo.getValue() == null ? 30 : periodCombo.getValue();
            days = statisticsService.lastDays(language, period);
            List<DailyStatistic> active = days.stream().filter(StatisticsComponent::isActive)
                    .sorted(Comparator.comparing(DailyStatistic::getDay).reversed()).toList();

            tiles.removeAll();
            tiles.add(tile(LL_L.LABEL_DAYS_ACTIVE, active.size()),
                    tile(LL_L.LABEL_STREAK, statisticsService.streak(language)),
                    tile(LL_L.LABEL_LOGINS, sum(DailyStatistic::getLogins)),
                    tile(LL_L.LABEL_LESSONS, sum(DailyStatistic::getLessons)),
                    tile(LL_L.LABEL_SRS_CHANGES, sum(DailyStatistic::getSrsChanges)));
            ReviewCounts reviews = days.isEmpty() ? ReviewCounts.NONE
                    : reviewRecordService.count(language, days.getFirst().getDay(), days.getLast().getDay());
            tiles.add(tile(LL_L.LABEL_REVIEWS, String.valueOf(reviews.total())),
                    tile(LL_L.LABEL_RIGHT_ANSWERS, percent(reviews)));
            ReviewCounts outside = days.isEmpty() ? ReviewCounts.NONE
                    : reviewRecordService.count(language, days.getFirst().getDay(), days.getLast().getDay(), true);
            if (outside.total() > 0) {
                tiles.add(tile(LL_L.LABEL_REVIEWS_ELSEWHERE, String.valueOf(outside.total())),
                        tile(LL_L.LABEL_RIGHT_ELSEWHERE, percent(outside)));
            }

            outsideColumn.setVisible(sum(DailyStatistic::getOutsideReviews) > 0);
            // the days are made by lastDays, not stored (no id, so equal as entities): a row is its day
            grid.setItems(active).setIdentifierProvider(DailyStatistic::getDay);
            grid.setVisible(!active.isEmpty());
            emptyText.setVisible(active.isEmpty());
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

    /** Only for the tests: the active days shown, newest first. */
    List<DailyStatistic> shownDays() {
        return grid.getListDataView().getItems().toList();
    }

    /** Only for the tests: the keys of the rows shown, as the browser gets them (one per day). */
    List<String> shownKeys() {
        return shownDays().stream().map(day -> grid.getDataCommunicator().getKeyMapper().key(day)).toList();
    }

    /** Only for the tests: the values of the tiles, in their order. */
    List<String> tileValues() {
        return tiles.getChildren().map(tile -> ((Span) tile.getChildren().findFirst().orElseThrow()).getText()).toList();
    }

    /** Only for the tests: chooses the period. */
    void setPeriod(int days) {
        periodCombo.setValue(days);
    }
}
