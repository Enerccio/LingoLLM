package com.github.enerccio.lingollm.ui.workspace;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.DeckCardService;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.components.SrsBadge;
import com.github.enerccio.lingollm.ui.dialogs.DeckPickerDialog;
import com.github.enerccio.lingollm.ui.workspace.DeckItems.DeckItem;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.dialogs.TextInputDialog;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.github.enerccio.lingollm.ui.components.RangeSelection;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.data.provider.ListDataProvider;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The tab Decks of a language profile: the decks of the learner ({@link Deck}), a new one, and in an open deck its
 * cards with **Add words**, **Add characters** and **Add grammar** (the {@link DeckPickerDialog} over the words, glyphs
 * and grammar points of the language, {@link DeckItems}). A language without words or glyphs (no static data, nothing
 * stored) has no such button. Words and glyphs go on the deck one way or both, each card with the SRS level of its
 * way. The tabs Words, Grammar and Writing add to a deck too ({@code AddToDeckDialog}). The cards can be sorted by
 * every column, filtered by direction and selected (Shift-click for a range, {@link RangeSelection}) to remove them
 * together; a removal keeps the place in the list.
 */
@Configurable
public class DecksComponent implements LanguageUIComponent {

    @Autowired
    private Localization loc;

    @Autowired
    private DeckService deckService;

    @Autowired
    private DeckCardService deckCardService;

    @Autowired
    private LanguageService languageService;

    private final LanguageUIBase owner;
    private final DeckItems deckItems = new DeckItems();

    private VerticalLayout content;
    /** The open deck, {@code null} when the list of decks is shown. */
    private Deck openDeck;
    private Long openDeckLanguageId;
    private Grid<Deck> deckGrid;
    private Grid<DeckItem> cardGrid;
    private ListDataProvider<DeckItem> cardProvider;
    private Select<SrsDirection> directionFilter = new Select<>();
    private Button removeSelected;

    public DecksComponent(LanguageUIBase owner) {
        this.owner = owner;
    }

    @Override
    public String getName() {
        return loc.getValue(LL_L.LABEL_DECKS);
    }

    @Override
    public Component create() {
        content = new VerticalLayout();
        content.addClassName(CssStyles.FULL_SIZE);
        content.setPadding(false);
        showDecks();
        return content;
    }

    private Long languageId() {
        Language language = owner.getLanguage();
        return language == null ? null : language.getId();
    }

    /** Shows the list of the decks of the profile. */
    void showDecks() {
        openDeck = null;
        openDeckLanguageId = null;
        cardGrid = null;
        content.removeAll();

        Button newButton = new Button(loc.getValue(LL_L.LABEL_NEW_DECK), Solid.PLUS.create(), event -> askNewDeck());
        newButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        newButton.setEnabled(languageId() != null);
        content.add(newButton);

        try {
            Language language = owner.getLanguage();
            List<Deck> decks = languageId() == null ? List.of() : deckService.findAllForUser(language);
            if (decks.isEmpty()) {
                content.add(new Span(loc.getValue(LL_L.MSG_NO_DECKS)));
                deckGrid = null;
                return;
            }
            Map<Long, Integer> counts = deckCardService.countByDeck(language);
            deckGrid = new Grid<>();
            deckGrid.addClassName(CssStyles.FULL_SIZE);
            deckGrid.addColumn(Deck::getName).setHeader(loc.getValue(L.LABEL_NAME)).setFlexGrow(1);
            deckGrid.addColumn(deck -> counts.getOrDefault(deck.getId(), 0)).setHeader(loc.getValue(LL_L.LABEL_CARDS))
                    .setAutoWidth(true).setFlexGrow(0);
            deckGrid.addColumn(new ComponentRenderer<>(this::deckActions)).setAutoWidth(true).setFlexGrow(0);
            deckGrid.setItems(decks);
            deckGrid.addItemClickListener(event -> showDeck(event.getItem()));
            content.add(deckGrid);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private Component deckActions(Deck deck) {
        Button rename = new Button(Solid.PEN.create(), event -> askRename(deck));
        rename.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        rename.setTooltipText(loc.getValue(L.LABEL_RENAME));
        Button delete = new Button(Solid.TRASH.create(), event -> askDelete(deck));
        delete.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
        delete.setTooltipText(loc.getValue(L.LABEL_DELETE));
        // the buttons do not open the deck
        rename.getElement().addEventListener("click", event -> {
        }).stopPropagation();
        delete.getElement().addEventListener("click", event -> {
        }).stopPropagation();
        return new HorizontalLayout(rename, delete);
    }

    /** Shows the cards of the deck. */
    void showDeck(Deck deck) {
        try {
            Deck loaded = deckService.find(deck.getId());
            if (loaded == null || loaded.isDeleted()) {
                showDecks();
                return;
            }
            openDeck = loaded;
            openDeckLanguageId = languageId();
            content.removeAll();

            Button back = new Button(loc.getValue(LL_L.LABEL_ALL_DECKS), Solid.ARROW_LEFT.create(), event -> showDecks());
            back.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            H3 title = new H3(loaded.getName());
            Button rename = new Button(loc.getValue(L.LABEL_RENAME), Solid.PEN.create(), event -> askRename(loaded));
            HorizontalLayout toolbar = new HorizontalLayout(back, title, rename);
            toolbar.addClassName(LingoLLMCssStyles.GLYPH_SETTINGS);
            toolbar.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
            if (!owner.getDefaultWords().isEmpty()) {
                toolbar.add(new Button(loc.getValue(LL_L.LABEL_ADD_WORDS), Solid.PLUS.create(), event -> pickWords()));
            }
            if (!owner.getGlyphScripts().isEmpty()) {
                toolbar.add(new Button(loc.getValue(LL_L.LABEL_ADD_GLYPHS), Solid.PLUS.create(), event -> pickGlyphs()));
            }
            toolbar.add(new Button(loc.getValue(LL_L.LABEL_ADD_GRAMMAR), Solid.PLUS.create(), event -> pickGrammar()));
            content.add(toolbar);

            List<DeckItem> items = deckItems.resolve(owner, deckCardService.findByDeck(loaded));
            if (items.isEmpty()) {
                content.add(new Span(loc.getValue(LL_L.MSG_DECK_EMPTY)));
                cardGrid = null;
                return;
            }
            directionFilter = new Select<>();
            directionFilter.setLabel(loc.getValue(LL_L.LABEL_DIRECTION));
            directionFilter.setItems(SrsDirection.values());
            directionFilter.setItemLabelGenerator(direction -> direction == null ? ""
                    : loc.getValue(direction.getLabel()));
            directionFilter.setEmptySelectionAllowed(true);
            directionFilter.setValue(null);
            removeSelected = new Button(loc.getValue(LL_L.LABEL_REMOVE_SELECTED), Solid.XMARK.create(),
                    event -> askRemoveSelected());
            removeSelected.addThemeVariants(ButtonVariant.LUMO_ERROR);
            removeSelected.setEnabled(false);
            toolbar.add(directionFilter, removeSelected);

            cardGrid = new Grid<>();
            cardGrid.addClassName(CssStyles.FULL_SIZE);
            RangeSelection.enable(cardGrid);
            cardGrid.addSelectionListener(event -> removeSelected.setEnabled(!event.getAllSelectedItems().isEmpty()));
            cardGrid.addColumn(new ComponentRenderer<>(item -> {
                        Span text = new Span(item.text());
                        text.addClassName(LingoLLMCssStyles.DECK_CARD_TEXT);
                        return text;
                    })).setHeader(loc.getValue(LL_L.LABEL_GLYPH)).setKey("text").setAutoWidth(true).setFlexGrow(0)
                    .setComparator(Comparator.comparing(DeckItem::text, Comparator.nullsLast(Comparator.naturalOrder())));
            cardGrid.addColumn(this::kind).setHeader(loc.getValue(L.LABEL_TYPE)).setKey("type").setAutoWidth(true)
                    .setFlexGrow(0).setComparator(Comparator.comparing(this::kind));
            cardGrid.addColumn(item -> item.type() == DeckCardType.GRAMMAR ? ""
                            : loc.getValue(item.direction().getLabel()))
                    .setHeader(loc.getValue(LL_L.LABEL_DIRECTION)).setKey("direction").setAutoWidth(true)
                    .setFlexGrow(0).setComparator(Comparator.comparing(DecksComponent::directionOrder));
            cardGrid.addColumn(item -> StringUtils.defaultString(item.reading()))
                    .setHeader(loc.getValue(LL_L.LABEL_READING)).setKey("reading").setAutoWidth(true).setFlexGrow(0)
                    .setSortable(true);
            cardGrid.addColumn(item -> String.join(", ", item.meanings())).setHeader(loc.getValue(LL_L.LABEL_MEANINGS))
                    .setKey("meanings").setFlexGrow(1).setSortable(true);
            cardGrid.addColumn(new ComponentRenderer<>(item -> new SrsBadge(loc, item.level())))
                    .setHeader(loc.getValue(LL_L.LABEL_SRS_LEVEL)).setKey("srs").setAutoWidth(true).setFlexGrow(0)
                    .setComparator(Comparator.comparing(item -> item.level() == null ? -1 : item.level().getStage()));
            cardGrid.addColumn(new ComponentRenderer<>(item -> {
                Button remove = new Button(Solid.XMARK.create(), event -> remove(item));
                remove.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
                remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
                return remove;
            })).setAutoWidth(true).setFlexGrow(0);
            cardProvider = new ListDataProvider<>(new ArrayList<>(items));
            cardGrid.setItems(cardProvider);
            directionFilter.addValueChangeListener(event -> filterCards());
            content.add(cardGrid);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Grammar (no direction) first, then forward, then reverse. */
    private static int directionOrder(DeckItem item) {
        return item.type() == DeckCardType.GRAMMAR ? -1 : item.direction().ordinal();
    }

    /** Shows only the cards of the chosen direction (grammar has none: shown only without a choice). */
    private void filterCards() {
        if (cardProvider == null) {
            return;
        }
        SrsDirection direction = directionFilter.getValue();
        cardProvider.setFilter(direction == null ? null
                : item -> item.type() != DeckCardType.GRAMMAR && item.direction() == direction);
        // what is no longer shown is no longer selected
        Set<DeckItem> shown = new HashSet<>(cardGrid.getListDataView().getItems().toList());
        cardGrid.getSelectedItems().stream().filter(item -> !shown.contains(item)).toList()
                .forEach(cardGrid::deselect);
    }

    private void askRemoveSelected() {
        Set<DeckItem> selected = cardGrid == null ? Set.of() : cardGrid.getSelectedItems();
        if (selected.isEmpty()) {
            return;
        }
        ConfirmDialog.show(String.format(loc.getValue(LL_L.MSG_CONFIRM_REMOVE_CARDS), selected.size()),
                () -> removeCards(List.copyOf(selected)));
    }

    /** Removes the cards from the open deck, keeping the place in the list (no reload). */
    void removeCards(List<DeckItem> items) {
        try {
            deckCardService.removeCards(openDeck, items.stream().map(DeckItem::card).toList());
            if (cardProvider == null) {
                showDeck(openDeck);
                return;
            }
            items.forEach(cardGrid::deselect);
            cardProvider.getItems().removeAll(items);
            if (cardProvider.getItems().isEmpty()) {
                showDeck(openDeck);
            } else {
                cardProvider.refreshAll();
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The kind of an item on the screen: the script of a glyph, "Word", "Grammar point". */
    private String kind(DeckItem item) {
        String kind = switch (item.type()) {
            case GLYPH -> item.script() != null ? loc.getValue(item.script().getLabel())
                    : loc.getValue(LL_L.ENUM_DOMAIN_GLYPH);
            case WORD -> loc.getValue(LL_L.ENUM_DOMAIN_WORD);
            case GRAMMAR -> loc.getValue(LL_L.ENUM_DOMAIN_GRAMMAR);
        };
        return item.isCopy() ? kind + " · " + loc.getValue(LL_L.LABEL_OWN_PROGRESS) : kind;
    }

    private void askNewDeck() {
        new TextInputDialog.Builder(loc.getValue(LL_L.LABEL_NEW_DECK), this::createDeck)
                .inputMessageLabel(loc.getValue(L.LABEL_NAME))
                .messageRequired()
                .showCancel(true)
                .build().open();
    }

    /** Creates the deck in the profile and opens it. */
    void createDeck(String name) {
        try {
            Deck deck = new Deck();
            deck.setName(name.trim());
            deck.setLanguage(languageService.find(owner.getLanguage()));
            showDeck(deckService.save(deck));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void askRename(Deck deck) {
        new TextInputDialog.Builder(loc.getValue(L.LABEL_RENAME), name -> rename(deck, name))
                .inputMessageLabel(loc.getValue(L.LABEL_NAME))
                .initialValue(deck.getName())
                .messageRequired()
                .showCancel(true)
                .build().open();
    }

    private void rename(Deck deck, String name) {
        try {
            Deck loaded = deckService.find(deck.getId());
            if (loaded != null) {
                loaded.setName(name.trim());
                deckService.save(loaded);
            }
            refresh();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void askDelete(Deck deck) {
        ConfirmDialog.show(loc.getValue(L.MSG_CONFIRM_DELETE), () -> delete(deck));
    }

    /** Deletes the deck with its cards (to the trash) and shows the list. */
    void delete(Deck deck) {
        try {
            Deck loaded = deckService.find(deck.getId());
            if (loaded != null) {
                deckService.delete(loaded, false);
            }
            showDecks();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void pickWords() {
        try {
            pick(loc.getValue(LL_L.LABEL_ADD_WORDS), deckItems.words(owner), true);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void pickGlyphs() {
        try {
            pick(loc.getValue(LL_L.LABEL_ADD_GLYPHS), deckItems.glyphs(owner), true);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void pickGrammar() {
        try {
            pick(loc.getValue(LL_L.LABEL_ADD_GRAMMAR), deckItems.grammar(owner), false);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Opens the picker over the items the open deck does not have yet (a word or a glyph: not both ways). */
    private void pick(String title, List<DeckItem> items, boolean directional) throws Exception {
        Set<String> onDeck = deckCardService.findByDeck(openDeck).stream().map(DeckCard::getKey)
                .collect(Collectors.toSet());
        List<DeckItem> available = items.stream().filter(item -> !onDeck.contains(item.key())
                || directional && !onDeck.contains(item.newCard(SrsDirection.REVERSE).getKey())).toList();
        DeckPickerDialog dialog = new DeckPickerDialog(title, available, this::kind, directional, this::addItems);
        dialog.create();
        dialog.open();
    }

    /** Adds the items to the open deck, words and glyphs the given ways. */
    void addItems(List<DeckItem> items, List<SrsDirection> directions) {
        try {
            int added = deckCardService.addItems(openDeck, items.stream().map(DeckItem::item).toList(), directions);
            Notification.success(String.format(loc.getValue(LL_L.MSG_CARDS_ADDED), added, openDeck.getName()));
            showDeck(openDeck);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void remove(DeckItem item) {
        removeCards(List.of(item));
    }

    /** Shows the open deck again, or the list when there is none or the profile changed. */
    @Override
    public void refresh() {
        if (content == null) {
            return;
        }
        if (openDeck != null && Objects.equals(openDeckLanguageId, languageId())) {
            showDeck(openDeck);
        } else {
            showDecks();
        }
    }

    @Override
    public void onEnter() {
        refresh();
    }

    @Override
    public void onLeave() {
    }

    /** Only for the tests: the open deck, {@code null} for the list. */
    Deck getOpenDeck() {
        return openDeck;
    }

    /** Only for the tests: the decks of the list. */
    Grid<Deck> getDeckGrid() {
        return deckGrid;
    }

    /** Only for the tests: the cards of the open deck. */
    Grid<DeckItem> getCardGrid() {
        return cardGrid;
    }

    /** Only for the tests: the cards shown (filtered and sorted). */
    List<DeckItem> shownCards() {
        return cardGrid == null ? List.of() : cardGrid.getListDataView().getItems().toList();
    }

    /** Only for the tests: chooses the direction filter. */
    void setDirectionFilter(SrsDirection direction) {
        directionFilter.setValue(direction);
    }

    /** Only for the tests: what the pickers offer. */
    DeckItems getDeckItems() {
        return deckItems;
    }
}
