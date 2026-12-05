package com.github.enerccio.lingollm.domain.repository.impl;

import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.repository.TranslationRepository;

public class JpaTranslationRepository extends JpaLanguageBoundRepository<Translation> implements TranslationRepository {

    @Override
    protected Class<Translation> getEntityClass() {
        return Translation.class;
    }

}
