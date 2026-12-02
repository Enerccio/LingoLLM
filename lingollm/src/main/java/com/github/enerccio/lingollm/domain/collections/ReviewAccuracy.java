package com.github.enerccio.lingollm.domain.collections;

import com.github.enerccio.lingollm.domain.service.dto.ReviewCounts;
import com.github.enerccio.lingollm.loc.LL_L;

/**
 * How often the reviews of an item were right, by the review history ({@code ReviewRecordService.countByItem}), for
 * filtering: never reviewed, or the share of right answers below a bound or at least 90 %.
 */
public enum ReviewAccuracy {
    NOT_REVIEWED,
    BELOW_50,
    BELOW_75,
    BELOW_90,
    AT_LEAST_90;

    /** Whether the counts of an item fall in the range ({@code null} counts as no reviews). */
    public boolean matches(ReviewCounts counts) {
        int percent = counts == null ? -1 : counts.percentRight();
        return switch (this) {
            case NOT_REVIEWED -> percent < 0;
            case BELOW_50 -> percent >= 0 && percent < 50;
            case BELOW_75 -> percent >= 0 && percent < 75;
            case BELOW_90 -> percent >= 0 && percent < 90;
            case AT_LEAST_90 -> percent >= 90;
        };
    }

    /** The key of the name of the range on the screen. */
    public LL_L getLabel() {
        return switch (this) {
            case NOT_REVIEWED -> LL_L.ENUM_ACCURACY_NOT_REVIEWED;
            case BELOW_50 -> LL_L.ENUM_ACCURACY_BELOW_50;
            case BELOW_75 -> LL_L.ENUM_ACCURACY_BELOW_75;
            case BELOW_90 -> LL_L.ENUM_ACCURACY_BELOW_90;
            case AT_LEAST_90 -> LL_L.ENUM_ACCURACY_AT_LEAST_90;
        };
    }
}
