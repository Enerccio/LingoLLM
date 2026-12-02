package com.github.enerccio.lingollm.domain.service.dto;

/**
 * How many answers of the review history were right and wrong.
 */
public record ReviewCounts(long right, long wrong) {

    public static final ReviewCounts NONE = new ReviewCounts(0, 0);

    public long total() {
        return right + wrong;
    }

    /** The share of right answers, 0 to 100 (rounded), or -1 when there are none. */
    public int percentRight() {
        return total() == 0 ? -1 : (int) Math.round(right * 100.0 / total());
    }
}
