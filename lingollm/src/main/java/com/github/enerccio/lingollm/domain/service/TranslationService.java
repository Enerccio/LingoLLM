package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.repository.TranslationRepository;

import java.util.List;

/**
 * The translation exercises of the learner in a language profile (the tab Translations).
 */
public interface TranslationService extends LanguageBoundService<Translation, TranslationRepository> {

    /** @return the exercises of the current user in the profile, the newest first */
    List<Translation> findNewestFirst(Language language) throws Exception;

    /**
     * Keeps the learner's answers (by the order of the sentences; a missing or blank one is not answered). A changed
     * answer loses its grading, and the exercise its summary.
     *
     * @return the saved exercise
     */
    Translation saveAnswers(Translation translation, List<String> answers) throws Exception;
}
