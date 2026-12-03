package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.ui.components.RangeSelection;
import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.ui.components.SrsFilters;
import com.github.enerccio.lingollm.ui.components.ViewSettings;
import java.util.function.Predicate;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.components.SrsBadge;
import com.github.enerccio.lingollm.ui.dialogs.AddToDeckDialog;
import com.github.enerccio.lingollm.ui.dialogs.WordDialog;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridSortOrder;
import com.vaadin.flow.data.provider.SortDirection;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.provider.ListDataProvider;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The tab Words of a language profile: the words of the language (its static data, for Japanese the JLPT lists, with
 * the learner's stored ones in their place, and the words of the learner's own, e.g. from WaniKani) in a grid, easiest
 * level first, with a filter (writing, reading, meaning), a CEFR level, the {@link SrsFilters} (SRS stage, share of
 * right reviews), <i>Only words I study</i> (an SRS level above
 * <i>Not learned</i>) and <i>New word</i>; a click on a row opens the {@link WordDialog}. The grid sorts by its
 * columns. The SRS columns show both ways (writing → reading, reading → writing). The checked rows go to a deck with
 * <i>Add to deck</i>, one way or both.
 */
@Configurable
public class WordsComponent implements LanguageUIComponent {

    /** The CEFR level first (unknown last), then the writing and the reading. */
    static final Comparator<Word> ORDER = Comparator
            .comparing(Word::getLevel, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Word::getName, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Word::getReading, Comparator.nullsLast(Comparator.naturalOrder()));

    @Autowired
    private Localization loc;

    private final LanguageUIBase owner;
    private final DeckItems deckItems = new DeckItems();

    private final TextField filterField = new TextField();
    private final ComboBox<CEFR> levelFilter = new ComboBox<>();
    private final Checkbox studiedOnly = new Checkbox();
    private final SrsFilters srsFilters = new SrsFilters(this::applyFilter);
    private final ViewSettings view = new ViewSettings(this::language, "words");
    private final Button newButton = new Button();
    private final Button deckButton = new Button();
    private final Span emptyText = new Span();
    private Grid<Word> grid;
    private ListDataProvider<Word> provider;
    private Set<String> defaultKeys = Set.of();

    public WordsComponent(LanguageUIBase owner) {
        this.owner = owner;
    }

    @Override
    public String getName() {
        return loc.getValue(LL_L.LABEL_WORDS);
    }

    @Override
    public Component create() {
        VerticalLayout layout = new VerticalLayout();
        layout.addClassName(CssStyles.FULL_SIZE);
        layout.setPadding(false);

        filterField.setPlaceholder(loc.getValue(L.LABEL_TOOLS_FILTER));
        filterField.setClearButtonVisible(true);
        filterField.setValueChangeMode(ValueChangeMode.LAZY);
        filterField.setPrefixComponent(Solid.MAGNIFYING_GLASS.create());
        filterField.addValueChangeListener(event -> applyFilter());
        levelFilter.setPlaceholder(loc.getValue(LL_L.LABEL_LEVEL));
        levelFilter.setItems(CEFR.values());
        levelFilter.setItemLabelGenerator(level -> loc.getValue(level.getLabel()));
        levelFilter.setClearButtonVisible(true);
        levelFilter.addValueChangeListener(event -> applyFilter());
        studiedOnly.setLabel(loc.getValue(LL_L.LABEL_ONLY_STUDIED));
        studiedOnly.addValueChangeListener(event -> applyFilter());
        newButton.setText(loc.getValue(LL_L.LABEL_NEW_WORD));
        newButton.setIcon(Solid.PLUS.create());
        newButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        newButton.addClickListener(event -> open(null));
        deckButton.setText(loc.getValue(LL_L.LABEL_ADD_TO_DECK));
        deckButton.setIcon(Solid.LAYER_GROUP.create());
        deckButton.setEnabled(false);
        deckButton.addClickListener(event -> addToDeck());
        HorizontalLayout toolbar = new HorizontalLayout(filterField, levelFilter);
        srsFilters.create().forEach(toolbar::add);
        toolbar.add(studiedOnly, newButton, deckButton);
        toolbar.addClassName(LingoLLMCssStyles.GLYPH_SETTINGS);
        toolbar.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);

        emptyText.setText(loc.getValue(LL_L.MSG_NO_WORDS));

        grid = new Grid<>();
        grid.addClassName(CssStyles.FULL_SIZE);
        RangeSelection.enable(grid);
        grid.addSelectionListener(event -> deckButton.setEnabled(!event.getAllSelectedItems().isEmpty()));
        grid.addColumn(new ComponentRenderer<>(word -> {
                    Span name = new Span(word.getName());
                    name.addClassName(LingoLLMCssStyles.DECK_CARD_TEXT);
                    return name;
                })).setHeader(loc.getValue(LL_L.LABEL_WORD)).setKey("word").setAutoWidth(true).setFlexGrow(0)
                .setComparator(Comparator.comparing(Word::getName, Comparator.nullsLast(Comparator.naturalOrder())));
        grid.addColumn(word -> StringUtils.defaultString(word.getReading()))
                .setHeader(loc.getValue(LL_L.LABEL_READING)).setKey("reading").setAutoWidth(true).setFlexGrow(0).setSortable(true);
        grid.addColumn(word -> String.join(", ", word.getMeanings()))
                .setHeader(loc.getValue(LL_L.LABEL_MEANINGS)).setFlexGrow(1);
        grid.addColumn(word -> word.getLevel() == null ? "" : loc.getValue(word.getLevel().getLabel()))
                .setHeader(loc.getValue(LL_L.LABEL_LEVEL)).setKey("level").setAutoWidth(true).setFlexGrow(0)
                .setComparator(Comparator.comparing(Word::getLevel, Comparator.nullsLast(Comparator.naturalOrder())));
        owner.addWordColumns(grid);
        grid.addColumn(new ComponentRenderer<>(word -> new SrsBadge(loc, word.getSrsLevel())))
                .setHeader(loc.getValue(LL_L.LABEL_SRS_LEVEL)).setKey("srs").setAutoWidth(true).setFlexGrow(0)
                .setComparator(Comparator.comparing(word -> word.getSrsLevel().getStage()));
        grid.addColumn(word -> word.getNextReview() == null ? "" : loc.getDateHourFormat().format(word.getNextReview()))
                .setHeader(loc.getValue(LL_L.LABEL_NEXT_REVIEW)).setKey("nextReview").setAutoWidth(true).setFlexGrow(0)
                .setComparator(Comparator.comparing(Word::getNextReview, Comparator.nullsLast(Comparator.<Date>naturalOrder())));
        grid.addColumn(new ComponentRenderer<>(word -> new SrsBadge(loc, word.getReverseSrsLevel())))
                .setHeader(loc.getValue(LL_L.LABEL_REVERSE_SRS_LEVEL)).setKey("reverseSrs").setAutoWidth(true).setFlexGrow(0)
                .setComparator(Comparator.comparing(word -> word.getReverseSrsLevel().getStage()));
        grid.addColumn(word -> word.getReverseNextReview() == null ? ""
                        : loc.getDateHourFormat().format(word.getReverseNextReview()))
                .setHeader(loc.getValue(LL_L.LABEL_REVERSE_NEXT_REVIEW)).setKey("reverseNextReview").setAutoWidth(true).setFlexGrow(0)
                .setComparator(Comparator.comparing(Word::getReverseNextReview,
                        Comparator.nullsLast(Comparator.<Date>naturalOrder())));
        grid.addItemClickListener(event -> open(event.getItem()));

        layout.add(toolbar, emptyText, grid);
        view.text("filter", filterField).choice("level", levelFilter, CEFR.class).bool("studiedOnly", studiedOnly)
                .sort("sort", grid);
        srsFilters.bind(view);
        view.restore();
        refresh();
        return layout;
    }

    private Language language() {
        return owner.getLanguage();
    }

    /** Opens the dialog of the word, or of a new one for {@code null}. */
    void open(Word word) {
        WordDialog dialog = new WordDialog(word, language(), defaultKeys, this::refresh);
        dialog.create();
        dialog.open();
    }

    /** Opens the {@link AddToDeckDialog} with the selected rows, in the order of the grid. */
    void addToDeck() {
        AddToDeckDialog dialog = deckDialog();
        if (dialog != null) {
            dialog.create();
            dialog.open();
        }
    }

    /** The dialog that adds the selected rows to a deck, {@code null} when nothing is selected. */
    AddToDeckDialog deckDialog() {
        Set<Word> selected = grid.getSelectedItems();
        if (selected.isEmpty()) {
            return null;
        }
        List<Word> items = provider.getItems().stream().filter(selected::contains).toList();
        return new AddToDeckDialog(language(), items, () -> {
            grid.deselectAll();
            refresh();
        });
    }

    private void applyFilter() {
        if (provider == null) {
            return;
        }
        String filter = StringUtils.trimToEmpty(filterField.getValue()).toLowerCase(Locale.ROOT);
        CEFR level = levelFilter.getValue();
        boolean studied = Boolean.TRUE.equals(studiedOnly.getValue());
        Predicate<SrsEntity> srs;
        try {
            srs = srsFilters.matcher(language(), DeckCardType.WORD);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        provider.setFilter(word -> (filter.isEmpty() || contains(word.getName(), filter)
                || contains(word.getReading(), filter)
                || word.getMeanings().stream().anyMatch(meaning -> contains(meaning, filter)))
                && (level == null || level == word.getLevel())
                && (!studied || word.getSrsLevel() != SrsLevel.NONE || word.getReverseSrsLevel() != SrsLevel.NONE)
                && srs.test(word));
    }

    private static boolean contains(String value, String filter) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(filter);
    }

    /** Loads the words of the profile again. */
    @Override
    public void refresh() {
        if (grid == null) {
            return;
        }
        try {
            Language language = language();
            boolean hasProfile = language != null && language.getId() != null;
            defaultKeys = owner.getDefaultWords().stream().map(Word::getKey).collect(Collectors.toSet());
            List<Word> words = hasProfile
                    ? deckItems.words(owner).stream().map(DeckItems.DeckItem::word).sorted(ORDER).toList()
                    : List.of();
            provider = new ListDataProvider<>(new ArrayList<>(words));
            grid.setItems(provider);
            applyFilter();
            newButton.setEnabled(hasProfile);
            emptyText.setVisible(words.isEmpty());
            grid.setVisible(!words.isEmpty());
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

    /** Only for the tests: the words shown (with the filters). */
    List<Word> shown() {
        return grid.getListDataView().getItems().toList();
    }

    /** Only for the tests: sets the filters. */
    void filter(String text, CEFR level, boolean studied) {
        filterField.setValue(text);
        levelFilter.setValue(level);
        studiedOnly.setValue(studied);
    }

    /** Only for the tests: the SRS filters. */
    SrsFilters srsFilters() {
        return srsFilters;
    }

    /** Only for the tests: sorts the grid by the column of the key. */
    void sortBy(String key, SortDirection direction) {
        grid.sort(List.of(new GridSortOrder<>(grid.getColumnByKey(key), direction)));
    }

    /** Only for the tests: the sort order of the grid ({@code key DIRECTION}, joined by commas). */
    String sortOrder() {
        return String.join(", ", grid.getSortOrder().stream()
                .map(order -> order.getSorted().getKey() + " " + order.getDirection().name()).toList());
    }

    /** Only for the tests: checks the shown rows that match. */
    void select(java.util.function.Predicate<Word> rows) {
        shown().stream().filter(rows).forEach(grid::select);
    }
}
