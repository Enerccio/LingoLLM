package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.repository.WordRepository;

import java.util.Collection;
import java.util.List;

/**
 * The vocabulary of the learner. As with {@link GlyphService}, the words come from the static data of the language
 * and a {@link Word} is stored only when it differs from that default, so the service merges the stored ones into the
 * defaults a caller gives it ({@link #withStored}). A word is its name with its reading ({@link Word#getKey()}).
 */
public interface WordService extends LanguageBoundService<Word, WordRepository> {

    /**
     * The words as the learner has them: every default (unsaved, {@link Word#isStored()} false) is replaced by the
     * stored word of the same name and reading, if there is one. The order is the order of the defaults.
     */
    List<Word> withStored(Language language, List<Word> defaults) throws Exception;

    /**
     * @return the stored words in the language profile written as one of the names (any reading)
     */
    List<Word> findByNames(Language language, Collection<String> names) throws Exception;

    /**
     * @return the stored words in the language profile with the SRS level
     */
    List<Word> findBySrsLevel(Language language, SrsLevel level) throws Exception;

    /**
     * Saves the words in one transaction (a new word belongs to the language it has, or to the profile of the
     * session).
     */
    List<Word> saveAll(Collection<Word> words) throws Exception;

    /**
     * Gives the words the level. A stored word is loaded again and saved when its level differs; a default one is
     * stored with the level, unless the level is {@link SrsLevel#NONE}, which the default has already.
     *
     * @param language the profile a default word is stored in
     * @return how many words changed
     */
    int setSrsLevel(Language language, Collection<Word> words, SrsLevel level) throws Exception;

    /**
     * Goes back to the default of the word: the stored word is removed for good (it is only a changed copy of the
     * static data, there is nothing for the trash to keep).
     */
    void reset(Word word) throws Exception;

}
