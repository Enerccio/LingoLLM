package com.github.enerccio.lingollm.domain.service.dto;

import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.SrsEntity;

import java.util.Date;

/**
 * The SRS level of an item one way with its schedule, as it was before an answer (so an undo can put it back).
 */
public record SrsState(SrsLevel level, Date nextReview, Date lastReviewed) {

    /** The state of the review: of its copy, or of its item the way of the review. */
    public static SrsState of(SrsReview card) {
        return new SrsState(card.level(), card.due(), card.lastReviewed());
    }

    public static SrsState of(SrsEntity item, SrsDirection direction) {
        return new SrsState(item.getSrsLevel(direction), item.getNextReview(direction),
                item.getLastReviewed(direction));
    }
}
