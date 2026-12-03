package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.service.DeckCardService;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.List;

/**
 * The cards a study session is made of, as the learner has their items: the cards of a deck each way, and of all the
 * decks of the profile for <i>All due cards</i>. Shared by the Study tab and the HTTP API, which makes the
 * {@link LanguageUIBase} of the profile without a screen (only its static data is read).
 */
@Configurable
public class StudyCards {

    @Autowired
    private DeckService deckService;

    @Autowired
    private DeckCardService deckCardService;

    private final DeckItems deckItems = new DeckItems();
    private final LanguageUIBase owner;

    /** @param owner the language of the profile ({@link LanguageUIBase#getLanguage()} set) */
    public StudyCards(LanguageUIBase owner) {
        this.owner = owner;
    }

    /** The cards of the deck as the learner has their items, each way. */
    public List<SrsReview> cards(Deck deck) throws Exception {
        List<SrsReview> cards = new ArrayList<>();
        for (DeckItems.DeckItem item : deckItems.resolve(owner, deckCardService.findByDeck(deck))) {
            // a card whose item the language no longer knows has nothing to study
            if (item.item().getId() != null || isKnownDefault(item)) {
                cards.add(SrsReview.of(item.item(), item.card()));
            }
        }
        return cards;
    }

    /** The cards of all decks of the profile. */
    public List<SrsReview> allDeckCards() throws Exception {
        List<SrsReview> cards = new ArrayList<>();
        for (Deck deck : deckService.findAllForUser(owner.getLanguage())) {
            cards.addAll(cards(deck));
        }
        return cards;
    }

    /** A default of the language (not stored) has its meanings or reading; an unknown card has neither. */
    private static boolean isKnownDefault(DeckItems.DeckItem item) {
        return !item.meanings().isEmpty() || item.reading() != null && !item.reading().isBlank();
    }
}
