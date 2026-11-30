package com.github.enerccio.lingollm.domain.repository.impl;

import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.DeckCardRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class JpaDeckCardRepository extends JpaLanguageBoundRepository<DeckCard> implements DeckCardRepository {

    @Override
    protected Class<DeckCard> getEntityClass() {
        return DeckCard.class;
    }

    @Override
    public List<DeckCard> findByDeck(Deck deck) throws Exception {
        List<DeckCard> cards = entityManager.createQuery("SELECT e FROM DeckCard e WHERE e.deleted = false"
                        + " AND e.parentDeck.id = :deck ORDER BY e.ordinal, e.id", DeckCard.class)
                .setParameter("deck", deck.getId())
                .getResultList();
        for (DeckCard card : cards) {
            hydrate(card);
        }
        return cards;
    }

    @Override
    public Map<Long, Integer> countByDeck(User user, Language language) throws Exception {
        List<Object[]> rows = entityManager.createQuery("SELECT e.parentDeck.id, COUNT(e) FROM DeckCard e"
                        + " WHERE e.deleted = false AND e.owner.id = :owner AND e.language.id = :language"
                        + " GROUP BY e.parentDeck.id", Object[].class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .getResultList();
        Map<Long, Integer> counts = new HashMap<>();
        for (Object[] row : rows) {
            counts.put((Long) row[0], ((Number) row[1]).intValue());
        }
        return counts;
    }

    @Override
    public int softDeleteByDeck(Deck deck) throws Exception {
        return softDeleteWhere("e.parentDeck.id = :id", deck == null ? null : deck.getId());
    }

    @Override
    public int hardDeleteByDeck(Deck deck) {
        if (deck == null || deck.getId() == null) {
            return 0;
        }
        return entityManager.createQuery("DELETE FROM DeckCard e WHERE e.parentDeck.id = :deck")
                .setParameter("deck", deck.getId())
                .executeUpdate();
    }

}
