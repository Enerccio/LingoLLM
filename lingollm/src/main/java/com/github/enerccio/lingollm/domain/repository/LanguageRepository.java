package com.github.enerccio.lingollm.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.Language;

import java.util.List;

public interface LanguageRepository extends ExtendableRepository<Language> {

    /** @return the profiles made from the template of every user that is not deleted (for work in the background) */
    List<Language> findAllOfEveryUser(Languages template) throws Exception;

}
