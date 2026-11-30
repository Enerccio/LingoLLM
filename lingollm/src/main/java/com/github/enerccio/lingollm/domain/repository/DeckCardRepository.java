package com.github.enerccio.lingollm.domain.repository;

import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.List;
import java.util.Map;

public interface DeckCardRepository extends LanguageBoundRepository<DeckCard> {

    /**
     * @return the cards of the deck in their order
     */
    List<DeckCard> findByDeck(Deck deck) throws Exception;

    /**
     * @return how many cards each deck of the language profile of the user has, by the id of the deck (decks without
     * cards are missing)
     */
    Map<Long, Integer> countByDeck(User user, Language language) throws Exception;

    /**
     * Soft deletes the cards of the deck with one bulk update.
     */
    int softDeleteByDeck(Deck deck) throws Exception;

    /**
     * Permanently deletes the cards of the deck with one bulk delete.
     */
    int hardDeleteByDeck(Deck deck) throws Exception;

}
