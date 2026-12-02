package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.ui.components.SrsFilters;
import com.github.enerccio.lingollm.ui.components.ViewSettings;
import java.util.function.Predicate;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.GrammarWritingService;
import com.github.enerccio.lingollm.domain.service.GrammarWritingService.GrammarCallback;
import com.github.enerccio.lingollm.ui.dialogs.TestGenerationDialog;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.server.VaadinSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.context.request.RequestAttributes;
import java.util.ArrayList;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.components.SrsBadge;
import com.github.enerccio.lingollm.ui.dialogs.AddToDeckDialog;
import com.github.enerccio.lingollm.ui.dialogs.GrammarDialog;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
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

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The tab Grammar of a language profile: the grammar points of the learner ({@link Grammar}) in a grid, easiest level
 * first, with a filter (pattern, reading, meaning), the {@link SrsFilters} (SRS stage, share of right reviews) and
 * **New grammar point**; a click on a row opens the
 * {@link GrammarDialog}. The checked rows go to a deck with **Add to deck**. A language may add its own controls to
 * the toolbar ({@link LanguageUIBase#createGrammarTools(Runnable)}, the Bunpro import of Japanese).
 */
@Configurable
public class GrammarComponent implements LanguageUIComponent {

    /** The CEFR level first (unknown last), then the pattern. */
    static final Comparator<Grammar> ORDER = Comparator
            .comparing(Grammar::getLevel, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Grammar::getName, Comparator.nullsLast(Comparator.naturalOrder()));

    @Autowired
    private Localization loc;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private GrammarWritingService grammarWritingService;

    private static final Logger log = LoggerFactory.getLogger(GrammarComponent.class);

    private final LanguageUIBase owner;

    private final TextField filterField = new TextField();
    private final Button newButton = new Button();
    private final Button deckButton = new Button();
    private final Button sentencesButton = new Button();
    private final SrsFilters srsFilters = new SrsFilters(this::applyFilter);
    private final ViewSettings view = new ViewSettings(this::language, "grammar");
    // set while the model writes the missing sentences
    private CancellationToken writing;
    private TestGenerationDialog writingDialog;
    private final Span emptyText = new Span();
    private Grid<Grammar> grid;
    private ListDataProvider<Grammar> provider;
    private ToolbarPart tools;

    public GrammarComponent(LanguageUIBase owner) {
        this.owner = owner;
    }

    @Override
    public String getName() {
        return loc.getValue(LL_L.LABEL_GRAMMAR);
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
        newButton.setText(loc.getValue(LL_L.LABEL_NEW_GRAMMAR));
        newButton.setIcon(Solid.PLUS.create());
        newButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        newButton.addClickListener(event -> open(null));
        deckButton.setText(loc.getValue(LL_L.LABEL_ADD_TO_DECK));
        deckButton.setIcon(Solid.LAYER_GROUP.create());
        deckButton.setEnabled(false);
        deckButton.addClickListener(event -> addToDeck());
        sentencesButton.setText(loc.getValue(LL_L.LABEL_WRITE_MISSING_SENTENCES));
        sentencesButton.setIcon(Solid.ROBOT.create());
        sentencesButton.addClickListener(event -> writeMissingSentences());
        HorizontalLayout toolbar = new HorizontalLayout(filterField);
        srsFilters.create().forEach(toolbar::add);
        toolbar.add(newButton, deckButton, sentencesButton);
        toolbar.addClassName(LingoLLMCssStyles.GLYPH_SETTINGS);
        toolbar.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        tools = owner.createGrammarTools(this::refresh);
        if (tools != null) {
            toolbar.add(tools.create());
        }

        emptyText.setText(loc.getValue(LL_L.MSG_NO_GRAMMAR));

        grid = new Grid<>();
        grid.addClassName(CssStyles.FULL_SIZE);
        grid.setSelectionMode(Grid.SelectionMode.MULTI);
        grid.addSelectionListener(event -> deckButton.setEnabled(!event.getAllSelectedItems().isEmpty()));
        grid.addColumn(new ComponentRenderer<>(grammar -> {
            Span pattern = new Span(grammar.getName());
            pattern.addClassName(LingoLLMCssStyles.DECK_CARD_TEXT);
            return pattern;
        })).setHeader(loc.getValue(LL_L.LABEL_PATTERN)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(grammar -> StringUtils.defaultString(grammar.getReading()))
                .setHeader(loc.getValue(LL_L.LABEL_READING)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(grammar -> StringUtils.defaultString(grammar.getMeaning()))
                .setHeader(loc.getValue(LL_L.LABEL_MEANING)).setFlexGrow(1);
        grid.addColumn(grammar -> grammar.getLevel() == null ? "" : loc.getValue(grammar.getLevel().getLabel()))
                .setHeader(loc.getValue(LL_L.LABEL_LEVEL)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(new ComponentRenderer<>(grammar -> new SrsBadge(loc, grammar.getSrsLevel())))
                .setHeader(loc.getValue(LL_L.LABEL_SRS_LEVEL)).setAutoWidth(true).setFlexGrow(0);
        grid.addItemClickListener(event -> open(event.getItem()));

        layout.add(toolbar, emptyText, grid);
        view.text("filter", filterField);
        srsFilters.bind(view);
        view.restore();
        refresh();
        return layout;
    }

    private Language language() {
        return owner.getLanguage();
    }

    /** Opens the dialog of the grammar point, or of a new one for {@code null}. */
    void open(Grammar grammar) {
        GrammarDialog dialog = new GrammarDialog(grammar, language(), this::refresh);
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
        Set<Grammar> selected = grid.getSelectedItems();
        if (selected.isEmpty()) {
            return null;
        }
        List<Grammar> items = provider.getItems().stream().filter(selected::contains).toList();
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
        Predicate<SrsEntity> srs;
        try {
            srs = srsFilters.matcher(language(), DeckCardType.GRAMMAR);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        provider.setFilter(grammar -> (filter.isEmpty() || contains(grammar.getName(), filter)
                || contains(grammar.getReading(), filter) || contains(grammar.getMeaning(), filter))
                && srs.test(grammar));
    }

    /** Only for the tests: the SRS filters. */
    SrsFilters srsFilters() {
        return srsFilters;
    }

    private static boolean contains(String value, String filter) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(filter);
    }

    /** Loads the grammar points of the profile again. */
    @Override
    public void refresh() {
        if (grid == null) {
            return;
        }
        try {
            Language language = language();
            boolean hasProfile = language != null && language.getId() != null;
            List<Grammar> points = hasProfile
                    ? grammarService.findAllForUser(language).stream().sorted(ORDER).toList()
                    : List.of();
            provider = new ListDataProvider<>(new java.util.ArrayList<>(points));
            grid.setItems(provider);
            applyFilter();
            newButton.setEnabled(hasProfile);
            if (tools != null) {
                tools.refresh();
            }
            emptyText.setVisible(points.isEmpty());
            grid.setVisible(!points.isEmpty());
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

    /** Only for the tests: the grammar points shown (with the filter). */
    List<Grammar> shown() {
        return grid.getListDataView().getItems().toList();
    }

    /** Only for the tests: sets the filter. */
    void filter(String text) {
        filterField.setValue(text);
    }

    /** Only for the tests: checks the shown rows that match. */
    void select(java.util.function.Predicate<Grammar> rows) {
        shown().stream().filter(rows).forEach(grid::select);
    }

    /** The grammar points of the profile that have no sentences for reviews, in the order of the grid. */
    List<Grammar> withoutSentences() throws Exception {
        return grammarService.findAllForUser(language()).stream()
                .filter(grammar -> grammar.getSentences().isEmpty())
                .sorted(ORDER)
                .toList();
    }

    /**
     * Has the model write the sentences for reviews of every grammar point without them, one after another (the
     * explanation and the clue too where they are missing), with a progress dialog that can stop it.
     */
    void writeMissingSentences() {
        if (writing != null) {
            return;
        }
        try {
            List<Grammar> missing = withoutSentences();
            if (missing.isEmpty()) {
                Notification.success(loc.getValue(LL_L.MSG_NO_MISSING_SENTENCES));
                return;
            }
            new ModelChooser().choose(ModelTask.GRAMMAR, loc.getValue(LL_L.LABEL_WRITING_GRAMMAR),
                    LL_L.MSG_LESSON_NO_MODEL, ai -> startWriting(ai, missing));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void startWriting(AI ai, List<Grammar> missing) {
        UI ui = UI.getCurrent();
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        writing = new CancellationToken();
        writingDialog = new TestGenerationDialog(LL_L.LABEL_WRITE_MISSING_SENTENCES, this::stopWriting);
        writingDialog.create();
        writingDialog.open();
        writeNext(ui, attributes, ai, missing, 0, 0, new ArrayList<>());
    }

    /** Writes the sentences of {@code missing.get(index)}, then goes on with the next one. */
    private void writeNext(UI ui, RequestAttributes attributes, AI ai, List<Grammar> missing, int index, int written,
                           List<String> failed) {
        if (writing == null) {
            return;
        }
        if (index >= missing.size()) {
            stopWriting();
            refresh();
            Notification.success(String.format(loc.getValue(LL_L.MSG_SENTENCES_WRITTEN), written));
            if (!failed.isEmpty()) {
                Notification.error(String.format(loc.getValue(LL_L.MSG_SENTENCES_FAILED), String.join(", ", failed)),
                        Notification.DURATION_INFINITE);
            }
            return;
        }
        Grammar grammar = missing.get(index);
        writingDialog.setStatus(String.format(loc.getValue(LL_L.MSG_WRITING_SENTENCES), grammar.getName()));
        writingDialog.setProgress(index, missing.size());
        try {
            CancellationToken token = grammarWritingService.write(grammar, ai,
                    StringUtils.isBlank(grammar.getExplanation()), new GrammarCallback() {
                        @Override
                        public void onWritten(Grammar saved) {
                            access(ui, attributes, () -> writeNext(ui, attributes, ai, missing, index + 1,
                                    written + 1, failed));
                        }

                        @Override
                        public void onError(Throwable error) {
                            log.warn("The sentences of {} were not written: {}", grammar.getName(), error.getMessage());
                            access(ui, attributes, () -> {
                                failed.add(grammar.getName());
                                writeNext(ui, attributes, ai, missing, index + 1, written, failed);
                            });
                        }

                        @Override
                        public void onCancel() {
                            access(ui, attributes, () -> {
                                stopWriting();
                                refresh();
                            });
                        }
                    });
            if (writing != null) {
                writing = token;
            } else {
                token.cancel();
            }
        } catch (Exception e) {
            stopWriting();
            UIUtils.internalServerError(loc, e);
        }
    }

    private void stopWriting() {
        CancellationToken token = writing;
        writing = null;
        if (writingDialog != null) {
            writingDialog.close();
            writingDialog = null;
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
            log.warn("The UI is gone, the sentences are written no further");
        }
    }
}
