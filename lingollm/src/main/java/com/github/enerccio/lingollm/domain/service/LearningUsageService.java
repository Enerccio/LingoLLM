package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.dto.DailyUsage;

import java.util.List;

/**
 * What the learner did, day by day ({@link DailyUsage}): the daily statistics ({@link StatisticsService}), the review
 * history ({@link ReviewRecordService}), the tests started, the stories written and the learner's chat messages.
 * The days are those of {@link StatisticsService#getClock()}.
 */
public interface LearningUsageService {

    /** The longest period one call reads. */
    int MAX_DAYS = 366;

    /**
     * The last {@code days} days of the profile up to today (1 to {@link #MAX_DAYS}), oldest first; a day without
     * anything is there with zeros.
     */
    List<DailyUsage> lastDays(Language language, int days) throws Exception;
}
