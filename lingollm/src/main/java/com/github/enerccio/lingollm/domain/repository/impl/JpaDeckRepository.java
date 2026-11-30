package com.github.enerccio.lingollm.domain.repository.impl;

import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.repository.DeckRepository;

public class JpaDeckRepository extends JpaLanguageBoundRepository<Deck> implements DeckRepository {

    @Override
    protected Class<Deck> getEntityClass() {
        return Deck.class;
    }

}
