package com.github.enerccio.lingollm.domain.repository.impl;

import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.GrammarRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.List;

public class JpaGrammarRepository extends JpaLanguageBoundRepository<Grammar> implements GrammarRepository {

    @Override
    protected Class<Grammar> getEntityClass() {
        return Grammar.class;
    }

    @Override
    public List<Grammar> findByName(User user, Language language, String name) throws Exception {
        List<Grammar> grammar = entityManager.createQuery("SELECT e FROM Grammar e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.language.id = :language AND e.name = :name ORDER BY e.id",
                        Grammar.class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .setParameter("name", name)
                .getResultList();
        for (Grammar point : grammar) {
            hydrate(point);
        }
        return grammar;
    }

}
