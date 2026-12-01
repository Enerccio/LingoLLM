package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.Language;

import java.util.Date;

/**
 * The numbers of the Today tab that no other tab has: when the reviews of the profile come (words, glyphs and grammar,
 * each way by its own schedule).
 */
public interface DashboardService {

    /**
     * The reviews of the next hours.
     *
     * @param dueNow        reviews due at {@code now} (the overdue ones too), writing → reading and grammar
     * @param dueNowReverse reviews due at {@code now} reading → writing
     * @param perHour       the reviews that become due in each of the next hours: index 0 is (now, now + 1 h]
     * @param nextReview    the first review after {@code now}, {@code null} when nothing is scheduled
     */
    record ReviewForecast(int dueNow, int dueNowReverse, int[] perHour, Date nextReview) {

        public int totalDueNow() {
            return dueNow + dueNowReverse;
        }
    }

    /** The forecast of the profile for {@code hours} hours from {@code now}. */
    ReviewForecast forecast(Language language, Date now, int hours) throws Exception;
}
