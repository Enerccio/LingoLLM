package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.SrsRepository;

import java.util.Date;
import java.util.List;

/**
 * The service of what the learner practises with SRS levels (glyphs, words, grammar points): the reviews of a lesson
 * move the level and schedule the next review.
 */
public interface SrsService<T extends SrsEntity, R extends SrsRepository<T>> extends LanguageBoundService<T, R> {

    /**
     * @return at most {@code limit} stored items of the profile whose review is due at {@code by}, the longest overdue
     * first
     */
    List<T> findDue(Language language, Date by, int limit) throws Exception;

    /**
     * Records the answer of a review: a right one raises the level by a stage, a wrong one lowers it
     * ({@link com.github.enerccio.lingollm.domain.collections.SrsLevel#afterMiss()}), and the next review is scheduled
     * after the interval of the new level (none once burned). A stored item is loaded again; a default one is stored
     * in the profile.
     *
     * @return the saved item
     */
    T review(Language language, T item, boolean correct) throws Exception;

}
