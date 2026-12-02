package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.StudyGrade;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.service.dto.SrsState;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.SrsRepository;

import java.util.Date;
import java.util.List;

/**
 * The service of what the learner practises with SRS levels (glyphs, words, grammar points): the reviews of a lesson
 * move the level and schedule the next review. Words and glyphs are practised both ways, each {@link SrsDirection} with
 * its own level and schedule; the methods without a direction are about {@link SrsDirection#FORWARD}.
 */
public interface SrsService<T extends SrsEntity, R extends SrsRepository<T>> extends LanguageBoundService<T, R> {

    /**
     * @return at most {@code limit} stored items of the profile whose review is due at {@code by}, the longest overdue
     * first
     */
    List<T> findDue(Language language, Date by, int limit) throws Exception;

    /**
     * @return as {@link #findDue(Language, Date, int)} by the schedule of the direction (nothing reverse for grammar)
     */
    List<T> findDue(Language language, Date by, int limit, SrsDirection direction) throws Exception;

    /**
     * Records the answer of a review: a right one raises the level by a stage, a wrong one lowers it
     * ({@link com.github.enerccio.lingollm.domain.collections.SrsLevel#afterMiss()}), and the next review is scheduled
     * after the interval of the new level (none once burned). A stored item is loaded again; a default one is stored
     * in the profile.
     *
     * @return the saved item
     */
    T review(Language language, T item, boolean correct) throws Exception;

    /**
     * As {@link #review(Language, SrsEntity, boolean)}, for the level and the schedule of the direction.
     */
    T review(Language language, T item, boolean correct, SrsDirection direction) throws Exception;

    /**
     * As {@link #review(Language, SrsEntity, boolean, SrsDirection)} with a self-reported grade of the Study tab
     * ({@link StudyGrade#apply}): a right answer is {@link StudyGrade#NORMAL}, a wrong one {@link StudyGrade#FAIL}.
     */
    T grade(Language language, T item, StudyGrade grade, SrsDirection direction) throws Exception;

    /**
     * As {@link #grade(Language, SrsEntity, StudyGrade, SrsDirection)}, recorded in the review history
     * ({@code ReviewRecordService}) as given at {@code source}; the others record {@link ReviewSource#STUDY}, the
     * {@code review} methods {@link ReviewSource#LESSON}.
     */
    T grade(Language language, T item, StudyGrade grade, SrsDirection direction, ReviewSource source) throws Exception;

    /**
     * Puts the level and the schedule of the direction back as they were ({@link SrsState}, taken before a grade), when
     * the learner takes an answer back. A stored item is loaded again; a default one is stored.
     *
     * @return the saved item
     */
    T restore(Language language, T item, SrsDirection direction, SrsState state) throws Exception;

    /**
     * The times of the reviews of the profile the given way scheduled at or before {@code until}, overdue ones too.
     */
    List<Date> findReviewTimes(Language language, Date until, SrsDirection direction) throws Exception;

    /** The first review of the profile the given way after {@code after}, {@code null} when none is scheduled. */
    Date findNextReview(Language language, Date after, SrsDirection direction) throws Exception;

    /**
     * Starts the reviews of the item the given way when it has not started: an item not learned that way
     * ({@link com.github.enerccio.lingollm.domain.collections.SrsLevel#NONE}) and with no review scheduled is due now.
     * A default item is stored in the profile then; an item whose reviews started is left as it is.
     *
     * @return the saved item, or the item as it was when nothing changed
     */
    T startReviews(Language language, T item, SrsDirection direction) throws Exception;

}
