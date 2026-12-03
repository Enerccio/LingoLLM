package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.DeckCardRepository;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * The cards of the decks of the learner: loose links to words, glyphs and grammar points ({@link DeckCard}).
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
     * Adds words, glyphs and grammar points to the end of the deck, in one transaction: a word or a glyph gets a card
     * for each of the directions (both: two cards, each tracked on its own), a grammar point one card (it is practised
     * only forward). Cards the deck has already are left out. A {@link SrsDirection#REVERSE} card starts the reverse
     * reviews of its item when they have not started ({@link SrsService#startReviews}), so it is due in the next
     * lesson; forward items come to the lessons as new words and grammar, as before.
     *
     * @param items      stored items or defaults of the language
     * @param directions the ways to practise words and glyphs, at least one
     * @return how many cards were added
     */
    int addItems(Deck deck, Collection<? extends SrsEntity> items, Collection<SrsDirection> directions)
            throws Exception;

    /**
     * As {@link #addItems(Deck, Collection, Collection)}; with {@code ownProgress} the cards are copies
     * ({@link DeckCard#isOwnProgress()}): they start as new, have their own level and schedule and don't start the
     * reviews of their items.
     */
    int addItems(Deck deck, Collection<? extends SrsEntity> items, Collection<SrsDirection> directions,
                 boolean ownProgress) throws Exception;

    /**
     * Removes cards from a deck for good (only links: nothing for the trash to keep; a copy loses its own progress).
     * Cards of other decks, or gone meanwhile, are left alone.
     *
     * @return how many were removed
     */
    int removeCards(Deck deck, Collection<DeckCard> cards) throws Exception;

    /**
     * Deletes the cards of the deck (used when the deck is deleted).
     */
    int deleteForDeck(Deck deck, boolean hard) throws Exception;

}
