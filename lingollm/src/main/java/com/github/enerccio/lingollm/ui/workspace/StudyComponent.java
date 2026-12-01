package com.github.enerccio.lingollm.ui.workspace;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.DeckCardService;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.domain.service.StudyService.StudyCounts;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.dto.StudySession;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.dialogs.StudyDialog;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Random;

/**
 * The tab Study of a language profile: every deck as a batch to study, with its cards, how many are due and new now
 * ({@link StudyService#count}), whether failed cards come again in a session (the deck's own choice or the default of
 * the profile / the user) and **Study**, which opens a {@link StudyDialog} over the cards that can be studied now.
 */
@Configurable
public class StudyComponent implements LanguageUIComponent {

    /** Whether a deck repeats failed cards: as the default, or its own yes / no ({@link Deck#getRepeatFailed()}). */
    enum RepeatChoice {
        DEFAULT(null),
        YES(Boolean.TRUE),
        NO(Boolean.FALSE);

        final Boolean value;

        RepeatChoice(Boolean value) {
            this.value = value;
        }

        static RepeatChoice of(Boolean value) {
            return value == null ? DEFAULT : value ? YES : NO;
        }
    }

    /** One deck as the tab shows it: its cards (each way) and what can be studied now. */
    record Batch(Deck deck, List<SrsReview> cards, StudyCounts counts) {
    }

    @Autowired
    private Localization loc;

    @Autowired
    private DeckService deckService;

    @Autowired
    private DeckCardService deckCardService;

    @Autowired
    private StudyService studyService;

    private final LanguageUIBase owner;
    private final DeckItems deckItems = new DeckItems();
    private final Span emptyText = new Span();
    private Grid<Batch> grid;
    private boolean defaultRepeat = true;
    private Random random = new Random();

    public StudyComponent(LanguageUIBase owner) {
        this.owner = owner;
    }

    @Override
    public String getName() {
        return loc.getValue(LL_L.LABEL_STUDY);
    }

    @Override
    public Component create() {
        VerticalLayout layout = new VerticalLayout();
        layout.addClassName(CssStyles.FULL_SIZE);
        layout.setPadding(false);
        emptyText.setText(loc.getValue(LL_L.MSG_NO_STUDY_DECKS));

        grid = new Grid<>();
        grid.addClassName(CssStyles.FULL_SIZE);
        grid.addColumn(batch -> batch.deck().getName()).setHeader(loc.getValue(L.LABEL_NAME)).setFlexGrow(1);
        grid.addColumn(batch -> batch.cards().size()).setHeader(loc.getValue(LL_L.LABEL_CARDS))
                .setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(batch -> batch.counts().due()).setHeader(loc.getValue(LL_L.LABEL_DUE))
                .setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(batch -> batch.counts().fresh()).setHeader(loc.getValue(LL_L.LABEL_LESSON_ITEM_NEW))
                .setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(new ComponentRenderer<>(this::repeatCombo)).setHeader(loc.getValue(LL_L.LABEL_REPEAT_FAILED))
                .setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(new ComponentRenderer<>(batch -> {
            Button study = new Button(loc.getValue(LL_L.LABEL_STUDY), Solid.GRADUATION_CAP.create(),
                    event -> study(batch));
            study.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            study.setEnabled(batch.counts().total() > 0);
            return study;
        })).setAutoWidth(true).setFlexGrow(0);

        layout.add(emptyText, grid);
        refresh();
        return layout;
    }

    private ComboBox<RepeatChoice> repeatCombo(Batch batch) {
        ComboBox<RepeatChoice> combo = new ComboBox<>();
        combo.setItems(RepeatChoice.values());
        combo.setItemLabelGenerator(choice -> switch (choice) {
            case DEFAULT -> String.format(loc.getValue(LL_L.ENUM_REPEAT_FAILED_DEFAULT),
                    loc.getValue(defaultRepeat ? L.LABEL_YES : L.LABEL_NO));
            case YES -> loc.getValue(L.LABEL_YES);
            case NO -> loc.getValue(L.LABEL_NO);
        });
        combo.setValue(RepeatChoice.of(batch.deck().getRepeatFailed()));
        combo.setAriaLabel(loc.getValue(LL_L.LABEL_REPEAT_FAILED));
        combo.addValueChangeListener(event -> {
            if (event.isFromClient() && event.getValue() != null) {
                setRepeat(batch.deck(), event.getValue());
            }
        });
        return combo;
    }

    /** Keeps the deck's choice of repeating failed cards. */
    void setRepeat(Deck deck, RepeatChoice choice) {
        try {
            Deck loaded = deckService.find(deck.getId());
            if (loaded != null) {
                loaded.setRepeatFailed(choice.value);
                deckService.save(loaded);
                deck.setRepeatFailed(choice.value);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Opens a session over the cards of the deck that can be studied now. */
    void study(Batch batch) {
        study(batch, () -> {
        });
    }

    /** As {@link #study(Batch)}; {@code afterClose} runs too when the dialog closes (the Today tab refreshes). */
    void study(Batch batch, Runnable afterClose) {
        StudyDialog dialog = studyDialog(batch, afterClose);
        if (dialog == null) {
            Notification.warning(loc.getValue(LL_L.MSG_STUDY_NOTHING));
            refresh();
            return;
        }
        dialog.create();
        dialog.open();
    }

    /** The dialog of a session of the deck (its cards loaded again), {@code null} when nothing can be studied. */
    StudyDialog studyDialog(Batch batch) {
        return studyDialog(batch, () -> {
        });
    }

    private StudyDialog studyDialog(Batch batch, Runnable afterClose) {
        try {
            Deck deck = deckService.find(batch.deck().getId());
            if (deck == null || deck.isDeleted()) {
                return null;
            }
            List<SrsReview> cards = studyService.studyCards(cards(deck), studyService.now());
            if (cards.isEmpty()) {
                return null;
            }
            StudySession session = new StudySession(cards, studyService.isRepeatFailed(deck), random);
            return new StudyDialog(owner.getLanguage(), deck.getName(), session, () -> {
                refresh();
                afterClose.run();
            });
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return null;
        }
    }

    /** The cards of the deck as the learner has their items, each way. */
    private List<SrsReview> cards(Deck deck) throws Exception {
        List<SrsReview> cards = new ArrayList<>();
        for (DeckItems.DeckItem item : deckItems.resolve(owner, deckCardService.findByDeck(deck))) {
            // a card whose item the language no longer knows has nothing to study
            if (item.item().getId() != null || isKnownDefault(item)) {
                cards.add(new SrsReview(item.item(), item.direction()));
            }
        }
        return cards;
    }

    /** A default of the language (not stored) has its meanings or reading; an unknown card has neither. */
    private static boolean isKnownDefault(DeckItems.DeckItem item) {
        return !item.meanings().isEmpty() || item.reading() != null && !item.reading().isBlank();
    }

    /** Loads the decks of the profile again. */
    @Override
    public void refresh() {
        if (grid == null) {
            return;
        }
        try {
            Language language = owner.getLanguage();
            boolean hasProfile = language != null && language.getId() != null;
            defaultRepeat = studyService.isRepeatFailedByDefault(hasProfile ? language : null);
            List<Batch> batches = batches();
            grid.setItems(batches);
            emptyText.setVisible(batches.isEmpty());
            grid.setVisible(!batches.isEmpty());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Every deck of the profile with what can be studied now (also for the Today tab). */
    List<Batch> batches() throws Exception {
        Language language = owner.getLanguage();
        List<Batch> batches = new ArrayList<>();
        if (language != null && language.getId() != null) {
            Date now = studyService.now();
            for (Deck deck : deckService.findAllForUser(language)) {
                List<SrsReview> cards = cards(deck);
                batches.add(new Batch(deck, cards, studyService.count(cards, now)));
            }
        }
        return batches;
    }

    @Override
    public void onEnter() {
        refresh();
    }

    @Override
    public void onLeave() {
    }

    /** Only for the tests: the batches shown. */
    List<Batch> shown() {
        return grid.getListDataView().getItems().toList();
    }

    /** Only for the tests: the random order of the failed cards coming again. */
    void setRandom(Random random) {
        this.random = random;
    }
}
