package com.github.enerccio.lingollm.domain.repository;

import com.github.enerccio.lingollm.domain.model.impl.DailyStatistic;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.time.LocalDate;
import java.util.List;

public interface DailyStatisticRepository extends LanguageBoundRepository<DailyStatistic> {

    /**
     * @return the rows of the language profile of the user from the day {@code from} to the day {@code to} (both
     * included), oldest first
     */
    List<DailyStatistic> findDays(User user, Language language, LocalDate from, LocalDate to) throws Exception;

    /**
     * @return the days of the language profile of the user on which they were active ({@link DailyStatistic#isActive()}:
     * logged in or answered on WaniKani or Bunpro), newest first
     */
    List<LocalDate> findActiveDays(User user, Language language) throws Exception;

}
