package com.github.enerccio.lingollm.domain.service.dto;

import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;

import java.util.Date;

/**
 * An item due for a review the given way: a word or a glyph is due forward and reverse on its own schedules. A card of
 * a deck with its own progress ({@link DeckCard#isOwnProgress()}, {@code copy}) has its level and schedule instead of
 * those of the item.
 *
 * @param copy the card with its own progress, {@code null} for the item's own progress
 */
public record SrsReview(SrsEntity item, SrsDirection direction, DeckCard copy) {

    public SrsReview(SrsEntity item, SrsDirection direction) {
        this(item, direction, null);
    }

    /** The review of the item as the card of a deck has it: a copy has its own progress. */
    public static SrsReview of(SrsEntity item, DeckCard card) {
        SrsDirection direction = card == null ? SrsDirection.FORWARD : card.getDirection();
        return new SrsReview(item, direction, card != null && card.isOwnProgress() ? card : null);
    }

    /** Whether the progress is the card's own and not the item's. */
    public boolean isCopy() {
        return copy != null;
    }

    /** The SRS level: the copy's, or the item's the way of the review. */
    public SrsLevel level() {
        return copy != null ? copy.getOwnLevel() : item.getSrsLevel(direction);
    }

    /** The time the review is due. */
    public Date due() {
        return copy != null ? copy.getOwnNextReview() : item.getNextReview(direction);
    }

    /** When it was last reviewed. */
    public Date lastReviewed() {
        return copy != null ? copy.getOwnLastReviewed() : item.getLastReviewed(direction);
    }

    /**
     * Whether the card was ever reviewed: from its first graded answer (in a lesson or a study session) on it has a time
     * it was last reviewed, and taking that answer back ({@code StudyService.undo}) makes it never reviewed again. A
     * level set by hand or by a synchronization is not a review.
     */
    public boolean reviewed() {
        return lastReviewed() != null;
    }
}
