package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import java.util.Map;
import java.util.function.Predicate;
import com.github.enerccio.lingollm.ui.components.SrsFilters;
import com.github.enerccio.lingollm.ui.components.ViewSettings;
import com.google.gson.JsonPrimitive;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.ui.dialogs.AddToDeckDialog;
import com.github.enerccio.lingollm.ui.dialogs.RandomTestDialog;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.WaniKaniService;
import com.github.enerccio.lingollm.domain.service.WaniKaniService.SyncResult;
import com.github.enerccio.lingollm.domain.service.WaniKaniService.SyncStep;
import com.github.enerccio.lingollm.domain.service.WaniKaniService.WaniKaniException;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.dialogs.GlyphDialog;
import com.github.enerccio.lingollm.ui.dialogs.StepProgressDialog;
import com.github.enerccio.lingollm.ui.workspace.LanguageUIBase;
import com.github.enerccio.lingollm.ui.workspace.LanguageUIComponent;
import com.github.enerccio.llm.commons.Configuration;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * The tab Writing of a Japanese profile: the hiragana, the katakana and the Jōyō kanji, each script in its own tab,
 * with the reading and the SRS level the learner has. The lists are the static data of the language
 * ({@link Kana}, {@link Joyo}) loaded page by page; the stored glyphs of the learner (changed by hand in the
 * {@link GlyphDialog} or by a WaniKani synchronization) replace their defaults. The kanji tab also has the settings of
 * the profile: hide the meanings and furigana of burned kanji, and the WaniKani API key with the synchronization of
 * the levels ({@link WaniKaniService}). The mass change also adds the selected glyphs to a deck.
 */
@Configurable
public class WritingComponent implements LanguageUIComponent {

    private static final Logger log = LoggerFactory.getLogger(WritingComponent.class);

    @Autowired
    private Localization loc;

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private WaniKaniService waniKaniService;

    @Autowired
    private Configuration configuration;

    /** How many cards a list shows at first and adds with Show more (all the kana fit in one page). */
    static final int PAGE_SIZE = 120;

    private final LanguageUIBase owner;
    private final List<GlyphList> lists = new ArrayList<>();

    private Checkbox hideBurnedCheckbox;
    private PasswordField apiKeyField;
    private Button syncButton;
    private boolean internalEvent;
    private KanjiOrder kanjiOrder = KanjiOrder.JOYO;
    private boolean descending;
    private Select<KanjiOrder> orderSelect;
    private Button directionButton;

    public WritingComponent(LanguageUIBase owner) {
        this.owner = owner;
    }

    @Override
    public String getName() {
        return loc.getValue(LL_L.LABEL_WRITING);
    }

    @Override
    public Component create() {
        lists.clear();
        TabSheet scripts = new TabSheet();
        scripts.addClassName(CssStyles.FULL_SIZE);
        for (GlyphScript script : List.of(GlyphScript.HIRAGANA, GlyphScript.KATAKANA)) {
            GlyphList list = new GlyphList(script, filter -> kana(script, filter));
            lists.add(list);
            scripts.add(loc.getValue(script.getLabel()), list.create(null));
        }
        GlyphList kanji = new GlyphList(GlyphScript.KANJI, this::kanji);
        lists.add(kanji);
        scripts.add(loc.getValue(GlyphScript.KANJI.getLabel()), kanji.create(createSettings()));
        updateSettings();
        ViewSettings view = new ViewSettings(owner::getLanguage, "writing");
        view.custom("script", stored -> {
            int index = stored.getAsInt();
            if (index >= 0 && index < scripts.getTabCount()) {
                scripts.setSelectedIndex(index);
            }
        });
        view.restore();
        scripts.addSelectedChangeListener(event -> view.changed("script",
                new JsonPrimitive(scripts.getSelectedIndex())));
        return scripts;
    }

    private static boolean matches(String value, String filter) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(filter);
    }

    private static List<Glyph> kana(GlyphScript script, String filter) {
        return Kana.of(script).stream()
                .filter(def -> filter.isEmpty() || matches(def.kana(), filter) || matches(def.romaji(), filter))
                .map(def -> Kana.glyph(script, def))
                .toList();
    }

    private List<Glyph> kanji(String filter) {
        return Joyo.getInstance().all().stream()
                .filter(def -> filter.isEmpty() || matches(def.kanji(), filter)
                        // an on reading is found typed in katakana or in hiragana
                        || def.onReadings().stream().anyMatch(reading -> matches(reading, filter)
                        || matches(Kana.toHiragana(reading), filter))
                        || def.kunReadings().stream().anyMatch(reading -> matches(reading, filter))
                        || def.meanings().stream().anyMatch(meaning -> matches(meaning, filter)))
                .sorted(kanjiOrder.comparator(descending, kanjiOrder == KanjiOrder.WANIKANI
                        ? JapaneseSettings.getWaniKaniKanjiOrder(owner.getLanguage()) : Map.of()))
                .map(KanjiGlyph::of)
                .toList();
    }

    private Component createSettings() {
        hideBurnedCheckbox = new Checkbox(loc.getValue(LL_L.LABEL_HIDE_BURNED));
        hideBurnedCheckbox.addValueChangeListener(event -> {
            if (!internalEvent && event.isFromClient()) {
                saveHideBurned(event.getValue());
            }
        });

        apiKeyField = new PasswordField(loc.getValue(LL_L.LABEL_WANIKANI_API_KEY));
        apiKeyField.setRevealButtonVisible(false);
        syncButton = new Button(loc.getValue(LL_L.LABEL_SYNC_WANIKANI), Solid.ROTATE.create(), event -> synchronize());
        syncButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        syncButton.setDisableOnClick(true);

        HorizontalLayout settings = new HorizontalLayout(hideBurnedCheckbox, apiKeyField, syncButton);
        settings.addClassName(LingoLLMCssStyles.GLYPH_SETTINGS);
        settings.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        return settings;
    }

    /** Shows the settings of the profile. The key is never sent to the browser: the field only says one is stored. */
    private void updateSettings() {
        Language language = owner.getLanguage();
        internalEvent = true;
        try {
            hideBurnedCheckbox.setValue(JapaneseSettings.isHideBurned(language));
        } finally {
            internalEvent = false;
        }
        apiKeyField.clear();
        apiKeyField.setPlaceholder(JapaneseSettings.getWaniKaniApiKey(language, configuration) != null
                ? loc.getValue(LL_L.MSG_WANIKANI_KEY_STORED) : null);
    }

    private boolean isHideBurned() {
        return JapaneseSettings.isHideBurned(owner.getLanguage());
    }

    private void saveHideBurned(boolean hide) {
        try {
            // the profile is loaded again, so a stale copy does not overwrite what changed meanwhile
            Language language = languageService.find(owner.getLanguage());
            JapaneseSettings.setHideBurned(language, hide);
            owner.profileSaved(languageService.save(language));
            refreshLists();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void synchronize() {
        try {
            String typed = StringUtils.trimToNull(apiKeyField.getValue());
            if (typed != null) {
                Language language = languageService.find(owner.getLanguage());
                JapaneseSettings.setWaniKaniApiKey(language, typed, configuration);
                owner.profileSaved(languageService.save(language));
                updateSettings();
            }
            Language language = owner.getLanguage();
            String apiKey = JapaneseSettings.getWaniKaniApiKey(language, configuration);
            if (apiKey == null) {
                Notification.warning(loc.getValue(LL_L.MSG_WANIKANI_NO_KEY));
                syncButton.setEnabled(true);
                return;
            }

            UI ui = UI.getCurrent();
            RequestAttributes attributes = ThreadCopyRequestAttributes.create();
            // the synchronization takes a while: the dialog says which step runs until it ends
            StepProgressDialog progress = new StepProgressDialog(LL_L.LABEL_WANIKANI_SYNCING);
            progress.create();
            progress.open();
            Thread.ofVirtual().name("wanikani-sync").start(() -> {
                SyncResult result = null;
                Exception error = null;
                try (InRequestScope _ = new InRequestScope(attributes)) {
                    result = waniKaniService.synchronize(language, apiKey, (step, items) ->
                            access(ui, attributes, () -> showSyncStep(progress, step, items)));
                } catch (Exception e) {
                    error = e;
                }
                SyncResult finalResult = result;
                Exception finalError = error;
                access(ui, attributes, () -> {
                    progress.close();
                    showSyncResult(finalResult, finalError);
                });
            });
        } catch (Exception e) {
            syncButton.setEnabled(true);
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Shows the step of the synchronization that runs, in the session of the user. */
    private void showSyncStep(StepProgressDialog progress, SyncStep step, int items) {
        progress.setStep(step.ordinal(), SyncStep.values().length, String.format(loc.getValue(step.getLabel()), items));
    }

    /** Shows how the synchronization ended, in the session of the user. */
    private void showSyncResult(SyncResult result, Exception error) {
        syncButton.setEnabled(true);
        if (error instanceof WaniKaniException wk) {
            log.warn("WaniKani synchronization failed: {}", wk.getMessage());
            Notification.error(wk.isUnauthorized() ? loc.getValue(LL_L.ERROR_WANIKANI_UNAUTHORIZED)
                    : String.format(loc.getValue(LL_L.ERROR_WANIKANI_FAILED), wk.getMessage()), Notification.DURATION_LONGER);
            return;
        }
        if (error != null) {
            UIUtils.internalServerError(loc, error);
            return;
        }
        Notification.success(String.format(loc.getValue(LL_L.MSG_WANIKANI_SYNCED), result.assignments(), result.updated(),
                result.vocabularyAssignments(), result.wordsUpdated(), result.practice()));
        refreshLists();
        try {
            owner.updateAnnotationConcealer();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void access(UI ui, RequestAttributes attributes, Runnable change) {
        try {
            ui.access(() -> {
                try (InRequestScope _ = new InRequestScope(attributes)) {
                    change.run();
                } catch (Exception e) {
                    UIUtils.internalServerError(loc, e);
                }
            });
        } catch (UIDetachedException e) {
            log.warn("The UI is gone, the result of the WaniKani synchronization is not shown");
        }
    }

    private void glyphChanged() {
        refreshLists();
        try {
            owner.updateAnnotationConcealer();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void refreshLists() {
        lists.forEach(GlyphList::refresh);
    }

    @Override
    public void refresh() {
        if (hideBurnedCheckbox != null) {
            updateSettings();
            refreshLists();
        }
    }

    @Override
    public void onEnter() {
        refreshLists();
    }

    @Override
    public void onLeave() {
    }

    /**
     * The list of one script: a filter field and a grid of {@link GlyphCard}s that fits as many cards in a row as the
     * width allows. Every character of the static data is shown (the stored glyphs of the learner in the place of their
     * defaults); a page of {@link #PAGE_SIZE} is merged with the stored glyphs at a time and **Show more** adds the
     * next one, so neither the database nor the page gets the whole list at once.
     */
    private class GlyphList {

        private final GlyphScript script;
        private final Function<String, List<Glyph>> defaults;
        private final TextField filterField = new TextField();
        private final ViewSettings view;
        private final SrsFilters srsFilters = new SrsFilters(this::refreshUnlessRestoring);
        private final Div cards = new Div();
        private final Button moreButton = new Button();
        private final Button massChangeButton = new Button();
        private final Button randomTestButton = new Button();
        private final HorizontalLayout massBar = new HorizontalLayout();
        private final Span selectedCount = new Span();
        private final ComboBox<SrsLevel> levelCombo = new ComboBox<>();
        private final List<GlyphCard> shownCards = new ArrayList<>();
        private List<Glyph> filtered = List.of();
        private int shown;
        private boolean selectionMode;

        GlyphList(GlyphScript script, Function<String, List<Glyph>> defaults) {
            this.script = script;
            this.defaults = defaults;
            this.view = new ViewSettings(owner::getLanguage, "writing." + script.name().toLowerCase(Locale.ROOT));
        }

        private void refreshUnlessRestoring() {
            if (!view.isRestoring()) {
                refresh();
            }
        }

        Component create(Component settings) {
            VerticalLayout layout = new VerticalLayout();
            layout.addClassName(CssStyles.FULL_SIZE);
            layout.setPadding(false);
            if (settings != null) {
                layout.add(settings);
            }

            filterField.setPlaceholder(loc.getValue(L.LABEL_TOOLS_FILTER));
            filterField.setClearButtonVisible(true);
            filterField.setValueChangeMode(ValueChangeMode.LAZY);
            filterField.setPrefixComponent(Solid.MAGNIFYING_GLASS.create());
            filterField.addValueChangeListener(event -> refreshUnlessRestoring());

            massChangeButton.setText(loc.getValue(LL_L.LABEL_MASS_CHANGE));
            massChangeButton.setIcon(Solid.LIST_CHECK.create());
            massChangeButton.addClickListener(event -> setSelectionMode(!selectionMode));
            randomTestButton.setText(loc.getValue(LL_L.LABEL_RANDOM_TEST));
            randomTestButton.setIcon(Solid.SHUFFLE.create());
            randomTestButton.addClickListener(event -> {
                RandomTestDialog dialog = randomTestDialog();
                if (dialog != null) {
                    dialog.create();
                    dialog.open();
                }
            });
            HorizontalLayout toolbar = new HorizontalLayout(filterField);
            srsFilters.create().forEach(toolbar::add);
            if (script == GlyphScript.KANJI) {
                orderSelect = new Select<>();
                orderSelect.setAriaLabel(loc.getValue(LL_L.LABEL_SORT_BY));
                orderSelect.setPrefixComponent(Solid.ARROW_DOWN_WIDE_SHORT.create());
                orderSelect.setItems(KanjiOrder.values());
                orderSelect.setItemLabelGenerator(order -> loc.getValue(order.getLabel()));
                orderSelect.setValue(kanjiOrder);
                orderSelect.addValueChangeListener(event -> {
                    kanjiOrder = event.getValue() == null ? KanjiOrder.JOYO : event.getValue();
                    refreshUnlessRestoring();
                });
                directionButton = new Button();
                directionButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
                directionButton.addClickListener(event -> reverse());
                setDescending(descending);
                toolbar.add(orderSelect, directionButton);
            }
            toolbar.add(massChangeButton, randomTestButton);
            toolbar.addClassName(LingoLLMCssStyles.GLYPH_SETTINGS);
            toolbar.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
            layout.add(toolbar, createMassBar());

            cards.addClassName(LingoLLMCssStyles.GLYPH_CARDS);
            if (script == GlyphScript.KANJI) {
                cards.addClassName(LingoLLMCssStyles.GLYPH_CARDS_WIDE);
            }
            moreButton.setText(loc.getValue(LL_L.LABEL_SHOW_MORE));
            moreButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            moreButton.addClickListener(event -> showMore());
            layout.add(cards, moreButton);
            view.text("filter", filterField);
            srsFilters.bind(view);
            if (orderSelect != null) {
                view.choice("order", orderSelect, KanjiOrder.class);
                view.custom("descending", stored -> setDescending(stored.isJsonPrimitive() && stored.getAsBoolean()));
            }
            view.restore();
            refresh();
            return layout;
        }

        /** Reverses the order of the kanji and keeps the direction in the view settings. */
        private void reverse() {
            setDescending(!descending);
            view.changed("descending", new JsonPrimitive(descending));
            refreshUnlessRestoring();
        }

        /** The bar of the selection mode: select all or none of the shown cards, and give the selected a level. */
        private Component createMassBar() {
            Button allButton = new Button(loc.getValue(L.LABEL_SELECT_ALL), event -> shownCards.forEach(card -> card.setSelected(true)));
            Button noneButton = new Button(loc.getValue(L.LABEL_SELECT_NONE), event -> shownCards.forEach(card -> card.setSelected(false)));
            levelCombo.setItems(SrsLevel.values());
            levelCombo.setItemLabelGenerator(level -> loc.getValue(level.getLabel()));
            levelCombo.setPlaceholder(loc.getValue(LL_L.LABEL_SRS_LEVEL));
            levelCombo.setAriaLabel(loc.getValue(LL_L.LABEL_SRS_LEVEL));
            Button applyButton = new Button(loc.getValue(LL_L.LABEL_SET_SRS_LEVEL), event -> applyLevel());
            applyButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            Button deckButton = new Button(loc.getValue(LL_L.LABEL_ADD_TO_DECK), Solid.LAYER_GROUP.create(),
                    event -> addToDeck());
            massBar.add(selectedCount, allButton, noneButton, levelCombo, applyButton, deckButton);
            massBar.addClassName(LingoLLMCssStyles.GLYPH_SETTINGS);
            massBar.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
            massBar.setVisible(false);
            return massBar;
        }

        void setSelectionMode(boolean selectionMode) {
            this.selectionMode = selectionMode;
            massChangeButton.setThemeName(selectionMode ? ButtonVariant.LUMO_PRIMARY.getVariantName() : null);
            massBar.setVisible(selectionMode);
            shownCards.forEach(card -> card.setSelectionMode(selectionMode));
            updateSelectedCount();
        }

        private List<GlyphCard> selected() {
            return shownCards.stream().filter(GlyphCard::isSelected).toList();
        }

        private void updateSelectedCount() {
            selectedCount.setText(String.format(loc.getValue(LL_L.MSG_GLYPHS_SELECTED), selected().size()));
        }

        void applyLevel() {
            List<Glyph> glyphs = selected().stream().map(GlyphCard::getGlyph).toList();
            SrsLevel level = levelCombo.getValue();
            if (glyphs.isEmpty() || level == null) {
                Notification.warning(loc.getValue(LL_L.MSG_SELECT_GLYPHS_AND_LEVEL));
                return;
            }
            try {
                Language language = languageService.find(owner.getLanguage());
                int changed = glyphService.setSrsLevel(language, glyphs, level);
                Notification.success(String.format(loc.getValue(LL_L.MSG_SRS_LEVELS_CHANGED), changed));
                glyphChanged();
            } catch (Exception e) {
                UIUtils.internalServerError(loc, e);
            }
        }

        /** Opens the {@link AddToDeckDialog} with the selected glyphs. */
        void addToDeck() {
            AddToDeckDialog dialog = deckDialog();
            if (dialog == null) {
                Notification.warning(loc.getValue(LL_L.MSG_SELECT_GLYPHS_FOR_DECK));
                return;
            }
            dialog.create();
            dialog.open();
        }

        /** The dialog that adds the selected glyphs to a deck, {@code null} when none is selected. */
        AddToDeckDialog deckDialog() {
            List<Glyph> glyphs = selected().stream().map(GlyphCard::getGlyph).toList();
            return glyphs.isEmpty() ? null : new AddToDeckDialog(owner.getLanguage(), glyphs, WritingComponent.this::glyphChanged);
        }

        /** The random test over every character of the script as the learner has it, {@code null} on an error. */
        RandomTestDialog randomTestDialog() {
            try {
                List<Glyph> all = glyphService.withStored(owner.getLanguage(), script, defaults.apply(""));
                return new RandomTestDialog(owner.getLanguage(), loc.getValue(script.getLabel()), all,
                        WritingComponent.this::glyphChanged);
            } catch (Exception e) {
                UIUtils.internalServerError(loc, e);
                return null;
            }
        }

        /** Shows the first page of the list as the filter has it; a selection is dropped. */
        void refresh() {
            filtered = defaults.apply(StringUtils.trimToEmpty(filterField.getValue()).toLowerCase(Locale.ROOT));
            if (srsFilters.isActive()) {
                // the SRS filters need the learner's glyphs: the whole list is matched with the stored ones
                try {
                    Predicate<SrsEntity> srs = srsFilters.matcher(owner.getLanguage(), DeckCardType.GLYPH);
                    filtered = glyphService.withStored(owner.getLanguage(), script, filtered).stream()
                            .filter(srs).toList();
                } catch (Exception e) {
                    UIUtils.internalServerError(loc, e);
                }
            }
            shown = 0;
            cards.removeAll();
            shownCards.clear();
            showMore();
            updateSelectedCount();
        }

        private void showMore() {
            int to = Math.min(filtered.size(), shown + PAGE_SIZE);
            try {
                List<Glyph> page = glyphService.withStored(owner.getLanguage(), script, filtered.subList(shown, to));
                boolean hide = isHideBurned();
                boolean onHiragana = owner.getLanguage() != null && owner.getLanguage().isOnyomiInHiragana();
                for (Glyph glyph : page) {
                    GlyphCard card = new GlyphCard(loc, glyph, hide && glyph.getSrsLevel().isBurned(), onHiragana,
                            () -> edit(glyph), this::updateSelectedCount);
                    card.setSelectionMode(selectionMode);
                    shownCards.add(card);
                    cards.add(card);
                }
            } catch (Exception e) {
                UIUtils.internalServerError(loc, e);
            }
            shown = to;
            moreButton.setVisible(shown < filtered.size());
        }

        private void edit(Glyph glyph) {
            GlyphDialog dialog = new GlyphDialog(glyph, owner.getLanguage(), WritingComponent.this::glyphChanged);
            dialog.create();
            dialog.open();
        }
    }

    /** Only for the tests: the SRS filters of the list of a script (0 hiragana, 1 katakana, 2 kanji). */
    SrsFilters srsFilters(int list) {
        return lists.get(list).srsFilters;
    }

    /** Only for the tests: the cards of the scripts. */
    List<Div> cardGrids() {
        return lists.stream().map(list -> list.cards).toList();
    }

    /** Only for the tests: selects the cards of a script and adds them to the deck forward. */
    void addToDeck(int list, java.util.function.Predicate<GlyphCard> select, Deck deck) {
        addToDeck(list, select, deck, List.of(SrsDirection.FORWARD));
    }

    /** Only for the tests: selects the cards of a script and adds them to the deck the given ways. */
    void addToDeck(int list, java.util.function.Predicate<GlyphCard> select, Deck deck, List<SrsDirection> directions) {
        GlyphList glyphs = lists.get(list);
        glyphs.setSelectionMode(true);
        glyphs.shownCards.forEach(card -> card.setSelected(select.test(card)));
        AddToDeckDialog dialog = glyphs.deckDialog();
        dialog.create();
        dialog.addTo(deck, null, directions);
    }

    /** The direction of the kanji order, shown on its button (an arrow and the tooltip). */
    private void setDescending(boolean descending) {
        this.descending = descending;
        directionButton.setIcon(descending ? Solid.ARROW_UP_WIDE_SHORT.create() : Solid.ARROW_DOWN_SHORT_WIDE.create());
        String text = loc.getValue(descending ? LL_L.LABEL_SORT_DESCENDING : LL_L.LABEL_SORT_ASCENDING);
        directionButton.setAriaLabel(text);
        directionButton.setTooltipText(text);
    }

    /** Only for the tests: reverses the order of the kanji as the button does. */
    void toggleDirection() {
        lists.get(2).reverse();
    }

    /** Only for the tests: chooses the order of the kanji as the learner does. */
    void setKanjiOrder(KanjiOrder order) {
        orderSelect.setValue(order);
    }

    /** Only for the tests: the random test of a script. */
    RandomTestDialog randomTestDialog(int list) {
        return lists.get(list).randomTestDialog();
    }

    /** Only for the tests: selects the cards of a script, as the mass change does. */
    void massChange(int list, java.util.function.Predicate<GlyphCard> select, SrsLevel level) {
        GlyphList glyphs = lists.get(list);
        glyphs.setSelectionMode(true);
        glyphs.shownCards.forEach(card -> card.setSelected(select.test(card)));
        glyphs.levelCombo.setValue(level);
        glyphs.applyLevel();
    }
}
