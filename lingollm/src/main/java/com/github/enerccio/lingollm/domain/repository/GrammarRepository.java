package com.github.enerccio.lingollm.domain.repository;

import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.List;

public interface GrammarRepository extends LanguageBoundRepository<Grammar> {

    /**
     * @return the grammar points of the language profile of the user with the name (not deleted)
     */
    List<Grammar> findByName(User user, Language language, String name) throws Exception;

}
