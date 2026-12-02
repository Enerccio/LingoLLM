package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.DeckCardService;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.components.DirectionGroup;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;

/**
 * Adds words, glyphs or grammar points (chosen in the tabs Words, Grammar and Writing) to a deck of the profile: an
 * existing one, or a new one by the name typed into the combo box. Words and glyphs go one way or both
 * ({@link DirectionGroup}); grammar is practised only forward, so the choice is hidden for it.
 */
@Configurable
public class AddToDeckDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private DeckService deckService;

    @Autowired
    private DeckCardService deckCardService;

    @Autowired
    private LanguageService languageService;

    private final Language language;
    private final List<? extends SrsEntity> items;
    private final Runnable onAdded;

    private ComboBox<Deck> deckCombo;
    private DirectionGroup directions;
    private Checkbox copiesCheckbox;
    /** The name of a new deck typed into the combo box, {@code null} when an existing one is chosen. */
    private String newDeckName;
    private List<SrsDirection> initialDirections = DirectionGroup.FORWARD;

    /**
     * @param items   stored items or defaults of the language
     * @param onAdded called once the cards were added (the items may have been stored)
     */
    public AddToDeckDialog(Language language, List<? extends SrsEntity> items, Runnable onAdded) {
        this.language = language;
        this.items = items;
        this.onAdded = onAdded;
    }

    public void create() {
        setHeaderTitle(loc.getValue(LL_L.LABEL_ADD_TO_DECK));
        setWidth("520px");
        setMaxWidth("100%");

        deckCombo = new ComboBox<>(loc.getValue(LL_L.ENUM_DOMAIN_DECK));
        deckCombo.setWidthFull();
        deckCombo.setItemLabelGenerator(Deck::getName);
        deckCombo.setHelperText(loc.getValue(LL_L.MSG_CHOOSE_DECK));
        deckCombo.setAllowCustomValue(true);
        deckCombo.addCustomValueSetListener(event -> {
            newDeckName = StringUtils.trimToNull(event.getDetail());
            deckCombo.setHelperText(newDeckName == null ? loc.getValue(LL_L.MSG_CHOOSE_DECK)
                    : loc.getValue(LL_L.LABEL_NEW_DECK) + ": " + newDeckName);
        });
        deckCombo.addValueChangeListener(event -> {
            if (event.getValue() != null) {
                newDeckName = null;
                deckCombo.setHelperText(loc.getValue(LL_L.MSG_CHOOSE_DECK));
            }
        });
        try {
            deckCombo.setItems(language == null || language.getId() == null ? List.of()
                    : deckService.findAllForUser(language));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }

        directions = new DirectionGroup(loc);
        directions.setValue(initialDirections);
        directions.setVisible(items.stream().anyMatch(SrsEntity::isReversible));

        copiesCheckbox = new Checkbox(loc.getValue(LL_L.LABEL_ADD_AS_COPIES));

        VerticalLayout layout = new VerticalLayout(deckCombo, directions, copiesCheckbox);
        layout.setPadding(false);
        add(layout);

        Button addButton = new Button(loc.getValue(LL_L.LABEL_ADD_TO_DECK), event -> add());
        addButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button cancelButton = new Button(loc.getValue(L.LABEL_CANCEL), event -> close());
        getFooter().add(cancelButton, addButton);
    }

    private void add() {
        Deck deck = deckCombo.getValue();
        if (deck == null && newDeckName == null) {
            deckCombo.setInvalid(true);
            deckCombo.setErrorMessage(loc.getValue(LL_L.MSG_CHOOSE_DECK));
            return;
        }
        addTo(deck, newDeckName, directions.getValue(), copiesCheckbox.getValue());
    }

    /**
     * Adds the items to the deck, or to a new deck of the name when the deck is {@code null}, and closes the dialog.
     *
     * @return how many cards were added
     */
    public int addTo(Deck deck, String newName, List<SrsDirection> ways) {
        return addTo(deck, newName, ways, false);
    }

    /**
     * Adds the items to the deck as {@link #addTo(Deck, String, List)} does; with {@code copies} as copies with their
     * own progress ({@link DeckCardService#addItems(Deck, java.util.Collection, java.util.Collection, boolean)}).
     *
     * @return how many cards were added
     */
    public int addTo(Deck deck, String newName, List<SrsDirection> ways, boolean copies) {
        try {
            Deck target = deck;
            if (target == null) {
                target = new Deck();
                target.setName(newName.trim());
                target.setLanguage(languageService.find(language));
                target = deckService.save(target);
            }
            int added = deckCardService.addItems(target, items,
                    ways == null || ways.isEmpty() ? DirectionGroup.FORWARD : ways, copies);
            Notification.success(String.format(loc.getValue(LL_L.MSG_CARDS_ADDED), added, target.getName()));
            close();
            onAdded.run();
            return added;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return 0;
        }
    }

    /** The ways chosen at first (call before {@link #create()}), forward unless set. */
    public void setInitialDirections(List<SrsDirection> ways) {
        this.initialDirections = ways;
    }

    /** The ways chosen. */
    public List<SrsDirection> getDirections() {
        return directions.getValue();
    }

    /** Only for the tests: the decks offered. */
    public List<Deck> offeredDecks() {
        return deckCombo.getListDataView().getItems().toList();
    }

    /** Only for the tests: whether the direction can be chosen. */
    public boolean isDirectionShown() {
        return directions.isVisible();
    }
}
