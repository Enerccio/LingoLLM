package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.repository.DeckCardRepository;
import com.github.enerccio.lingollm.domain.service.DeckCardService;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class DeckCardServiceImpl extends LanguageBoundServiceImpl<DeckCard, DeckCardRepository> implements DeckCardService {

    @Autowired
    @Lazy
    private DeckService deckService;

    @Autowired
    @Lazy
    private WordService wordService;

    @Autowired
    @Lazy
    private GlyphService glyphService;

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
    public int addItems(Deck deck, Collection<? extends SrsEntity> items, Collection<SrsDirection> directions)
            throws Exception {
        return addItems(deck, items, directions, false);
    }

    @Override
    @CommonTx
    public int addItems(Deck deck, Collection<? extends SrsEntity> items, Collection<SrsDirection> directions,
                        boolean ownProgress) throws Exception {
        if (directions == null || directions.isEmpty()) {
            throw new IllegalArgumentException("A direction is required");
        }
        List<SrsDirection> ways = List.of(SrsDirection.values()).stream().filter(directions::contains).toList();
        List<DeckCard> cards = new ArrayList<>();
        for (SrsEntity item : items) {
            switch (item) {
                case Word word -> ways.forEach(way -> cards.add(DeckCard.of(word, way)));
                case Glyph glyph -> ways.forEach(way -> cards.add(DeckCard.of(glyph, way)));
                case Grammar grammar -> cards.add(DeckCard.of(grammar));
                default -> throw new IllegalArgumentException("Not an item of a deck: " + item.getClass().getName());
            }
        }
        cards.forEach(card -> card.setOwnProgress(ownProgress));
        int added = addToDeck(deck, cards);
        if (!ownProgress && ways.contains(SrsDirection.REVERSE)) {
            Language language = deckService.find(deck.getId()).getLanguage();
            for (SrsEntity item : items) {
                switch (item) {
                    case Word word -> wordService.startReviews(language, word, SrsDirection.REVERSE);
                    case Glyph glyph -> glyphService.startReviews(language, glyph, SrsDirection.REVERSE);
                    default -> {
                    }
                }
            }
        }
        return added;
    }

    @Override
    @CommonTx
    public int removeCards(Deck deck, Collection<DeckCard> cards) throws Exception {
        checkOwned(deck);
        int removed = 0;
        for (DeckCard card : cards) {
            DeckCard stored = card == null || card.getId() == null ? null : find(card.getId());
            if (stored == null || stored.isDeleted() || stored.getParentDeck() == null
                    || !deck.getId().equals(stored.getParentDeck().getId())) {
                continue;
            }
            delete(stored, true);
            removed++;
        }
        return removed;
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
