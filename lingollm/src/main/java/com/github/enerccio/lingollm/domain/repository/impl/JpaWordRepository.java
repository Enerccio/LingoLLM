package com.github.enerccio.lingollm.domain.repository.impl;

import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.repository.WordRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class JpaWordRepository extends JpaLanguageBoundRepository<Word> implements WordRepository {

    private static final String WHERE = " e WHERE e.deleted = false AND e.owner.id = :owner AND e.language.id = :language";

    @Override
    protected Class<Word> getEntityClass() {
        return Word.class;
    }

    @Override
    public List<Word> findByNames(User user, Language language, Collection<String> names) throws Exception {
        List<Word> words = new ArrayList<>();
        for (List<String> chunk : chunks(names)) {
            words.addAll(entityManager.createQuery("SELECT e FROM Word" + WHERE + " AND e.name IN :names ORDER BY e.id",
                            Word.class)
                    .setParameter("owner", user.getId())
                    .setParameter("language", language.getId())
                    .setParameter("names", chunk)
                    .getResultList());
        }
        for (Word word : words) {
            hydrate(word);
        }
        return words;
    }

    @Override
    public List<Word> findBySrsLevel(User user, Language language, SrsLevel level) throws Exception {
        List<Word> words = entityManager.createQuery("SELECT e FROM Word" + WHERE + " AND e.srsLevel = :level ORDER BY e.id",
                        Word.class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .setParameter("level", level)
                .getResultList();
        for (Word word : words) {
            hydrate(word);
        }
        return words;
    }

}
