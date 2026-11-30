package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.DeckCardRepository;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * The cards of the decks of the learner: loose links to words and glyphs ({@link DeckCard}).
 */
public interface DeckCardService extends LanguageBoundService<DeckCard, DeckCardRepository> {

    /**
     * @return the cards of the deck of the current user in their order
     */
    List<DeckCard> findByDeck(Deck deck) throws Exception;

    /**
     * @return how many cards each deck of the profile has, by the id of the deck (a deck without cards is missing)
     */
    Map<Long, Integer> countByDeck(Language language) throws Exception;

    /**
     * Adds the cards to the end of the deck, in one transaction; a card the deck has already (the same word or glyph,
     * {@link DeckCard#getKey()}) is left out, also when it is twice among the cards.
     *
     * @param cards new cards (made with {@link DeckCard#of}), the deck and the language are set here
     * @return how many cards were added
     */
    int addToDeck(Deck deck, Collection<DeckCard> cards) throws Exception;

    /**
     * Deletes the cards of the deck (used when the deck is deleted).
     */
    int deleteForDeck(Deck deck, boolean hard) throws Exception;

}
