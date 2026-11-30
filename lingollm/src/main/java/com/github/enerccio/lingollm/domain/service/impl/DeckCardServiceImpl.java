package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.DeckCardRepository;
import com.github.enerccio.lingollm.domain.service.DeckCardService;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class DeckCardServiceImpl extends LanguageBoundServiceImpl<DeckCard, DeckCardRepository> implements DeckCardService {

    @Autowired
    @Lazy
    private DeckService deckService;

    @Override
    @CommonTxReadOnly
    public List<DeckCard> findByDeck(Deck deck) throws Exception {
        checkOwned(deck);
        return getRepository().findByDeck(deck);
    }

    @Override
    @CommonTxReadOnly
    public Map<Long, Integer> countByDeck(Language language) throws Exception {
        if (language == null || language.getId() == null) {
            return Map.of();
        }
        return getRepository().countByDeck(currentUser, language);
    }

    @Override
    @CommonTx
    public int addToDeck(Deck deck, Collection<DeckCard> cards) throws Exception {
        checkOwned(deck);
        // the deck is loaded again: the cards get its language, not the one of the session
        Deck target = deckService.find(deck.getId());
        if (target == null) {
            throw new IllegalArgumentException("The deck is gone");
        }
        List<DeckCard> existing = getRepository().findByDeck(target);
        Set<String> keys = new HashSet<>();
        int ordinal = 0;
        for (DeckCard card : existing) {
            keys.add(card.getKey());
            ordinal = Math.max(ordinal, card.getOrdinal() + 1);
        }
        int added = 0;
        for (DeckCard card : cards) {
            if (!keys.add(card.getKey())) {
                continue;
            }
            card.setParentDeck(target);
            card.setLanguage(target.getLanguage());
            card.setOrdinal(ordinal++);
            save(card);
            added++;
        }
        return added;
    }

    @Override
    @CommonTx
    public int deleteForDeck(Deck deck, boolean hard) throws Exception {
        return hard ? getRepository().hardDeleteByDeck(deck) : getRepository().softDeleteByDeck(deck);
    }

    private void checkOwned(Deck deck) {
        if (deck == null || deck.getOwner() == null || !deck.getOwner().getId().equals(currentUser.getId())) {
            throw new IllegalArgumentException("Not a deck of the current user");
        }
    }

}
