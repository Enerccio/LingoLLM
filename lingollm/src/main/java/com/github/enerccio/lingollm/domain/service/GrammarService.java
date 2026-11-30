package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.GrammarRepository;

import java.util.Optional;

/**
 * The grammar points of the learner. They have no static data: all of them are stored. The pattern
 * ({@link Grammar#getName()}) is unique within a profile.
 */
public interface GrammarService extends LanguageBoundService<Grammar, GrammarRepository> {

    /**
     * @return the grammar point of the profile with the pattern (trimmed), if there is one
     */
    Optional<Grammar> findByName(Language language, String name) throws Exception;

    /**
     * Whether another grammar point of the profile has the pattern of this one (the one itself does not count).
     */
    boolean isDuplicate(Language language, Grammar grammar) throws Exception;

}
