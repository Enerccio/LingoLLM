package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.DailyStatistic;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.DailyStatisticRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * The daily statistics of the learner ({@link DailyStatistic}): logins, finished lessons and SRS changes per profile
 * and day. The services of words, glyphs and grammar points count the SRS changes when they save one whose level
 * changed ({@link SrsEntity#isSrsLevelChanged()}); the workspace counts a login when a session opens a profile on a
 * day; the lessons (still to come) count themselves with {@link #recordLesson}.
 */
public interface StatisticsService extends LanguageBoundService<DailyStatistic, DailyStatisticRepository> {

    /** The day as the statistics count it now. */
    LocalDate today();

    /** The clock of the learning side: the days of the statistics and the times of the SRS reviews. */
    Clock getClock();

    /** Counts a login (a session that opened the profile) today. */
    void recordLogin(Language language) throws Exception;

    /** Counts a finished lesson today. */
    void recordLesson(Language language) throws Exception;

    /**
     * Counts the answers given on WaniKani or Bunpro that a synchronization recorded, on the days they were given:
     * {@code days} maps a day to the number of answers. A day with answers counts for the streak.
     */
    void recordOutsideReviews(Language language, Map<LocalDate, Integer> days) throws Exception;

    /** Counts a changed SRS level of the word, glyph or grammar point today, in its profile. */
    void recordSrsChange(SrsEntity entity) throws Exception;

    /**
     * The statistics of the profile for every day of the last {@code days} days up to today, oldest first; a day
     * without any row is there with zeros.
     */
    List<DailyStatistic> lastDays(Language language, int days) throws Exception;

    /**
     * The number of days in a row, up to today or yesterday, on which the learner practised the profile: opened it, or
     * answered on WaniKani or Bunpro (as a synchronization recorded it, {@link #recordOutsideReviews}).
     */
    int streak(Language language) throws Exception;

}
