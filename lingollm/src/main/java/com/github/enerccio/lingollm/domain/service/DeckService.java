package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.repository.DeckRepository;

/**
 * The decks of the learner. Deleting a deck deletes (soft or hard, like the deck) its cards.
 */
public interface DeckService extends LanguageBoundService<Deck, DeckRepository> {

}
