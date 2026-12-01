package com.github.enerccio.lingollm.domain.service.dto;

import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.model.SrsEntity;

/**
 * An item due for a review the given way: a word or a glyph is due forward and reverse on its own schedules.
 */
public record SrsReview(SrsEntity item, SrsDirection direction) {

    /** The time the review is due. */
    public java.util.Date due() {
        return item.getNextReview(direction);
    }
}
