package com.github.enerccio.lingollm.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.LanguageRepository;

import java.util.List;

public class JpaLanguageRepository extends JpaExtendableRepository<Language> implements LanguageRepository {

    @Override
    protected Class<Language> getEntityClass() {
        return Language.class;
    }

    @Override
    public List<Language> findAllOfEveryUser(Languages template) throws Exception {
        List<Language> profiles = entityManager.createQuery("SELECT e FROM Language e WHERE e.deleted = false"
                        + " AND e.language = :template AND e.owner.deleted = false ORDER BY e.id", Language.class)
                .setParameter("template", template)
                .getResultList();
        for (Language profile : profiles) {
            hydrate(profile);
        }
        return profiles;
    }

}
