package com.github.enerccio.lingollm.domain.repository;

import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.Collection;
import java.util.List;

public interface WordRepository extends LanguageBoundRepository<Word> {

    /**
     * @return the stored words in the language profile of the user whose names are among the names
     */
    List<Word> findByNames(User user, Language language, Collection<String> names) throws Exception;

    /**
     * @return the stored words in the language profile of the user that have the SRS level
     */
    List<Word> findBySrsLevel(User user, Language language, SrsLevel level) throws Exception;

}
