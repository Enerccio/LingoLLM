package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.repository.DeckRepository;
import com.github.enerccio.lingollm.domain.service.DeckCardService;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import org.springframework.beans.factory.annotation.Autowired;

public class DeckServiceImpl extends LanguageBoundServiceImpl<Deck, DeckRepository> implements DeckService {

    @Autowired
    private DeckCardService cardService;

    /**
     * Deleting a deck deletes (soft or hard, like the deck) its cards.
     */
    @Override
    @CommonTx
    public Deck delete(Deck deck, boolean hard) throws Exception {
        if (deck != null && deck.getId() != null) {
            cardService.deleteForDeck(deck, hard);
        }
        return super.delete(deck, hard);
    }

}
