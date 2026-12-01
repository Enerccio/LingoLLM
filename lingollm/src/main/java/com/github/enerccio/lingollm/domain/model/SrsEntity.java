package com.github.enerccio.lingollm.domain.model;

import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.Temporal;
import jakarta.persistence.TemporalType;
import jakarta.persistence.Transient;

import java.util.Date;

/**
 * Something the learner practises with a spaced repetition system: a glyph, a word, a grammar point. Besides the
 * {@link #getSrsLevel() level} it remembers the level it was loaded with, so a save knows whether the level changed
 * ({@link #isSrsLevelChanged()}) and the statistics can count it. A new one counts as loaded with
 * {@link SrsLevel#NONE}, the level of a default that was never stored.
 * <p>
 * A review in a lesson ({@code SrsService.review}) schedules the next one: {@link #getNextReview()} is when the item is
 * due again, {@link #getLastReviewed()} when it was last answered. An item whose level was set some other way (the
 * dialogs, a mass change, a WaniKani synchronization) has no next review: it counts as known at its level, but is
 * never due until a lesson reviews it.
 * <p>
 * The level and the schedule above are of {@link SrsDirection#FORWARD}; words and glyphs have a reverse one too
 * ({@link ReversibleSrsEntity}). The methods that take a {@link SrsDirection} read and write either.
 */
@MappedSuperclass
public abstract class SrsEntity extends LanguageBoundEntity {

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private SrsLevel srsLevel = SrsLevel.NONE;

    /** When the item is due for a review again, {@code null} when it is not scheduled. */
    @SuppressWarnings("deprecation")
    @Temporal(TemporalType.TIMESTAMP)
    private Date nextReview;

    /** When the item was last reviewed in a lesson, {@code null} when never. */
    @SuppressWarnings("deprecation")
    @Temporal(TemporalType.TIMESTAMP)
    private Date lastReviewed;

    /** The level as the database has it (or {@code NONE} for a new one). */
    @Transient
    private SrsLevel savedSrsLevel = SrsLevel.NONE;

    public SrsLevel getSrsLevel() {
        return srsLevel == null ? SrsLevel.NONE : srsLevel;
    }

    public void setSrsLevel(SrsLevel srsLevel) {
        this.srsLevel = srsLevel == null ? SrsLevel.NONE : srsLevel;
    }

    public Date getNextReview() {
        return nextReview;
    }

    public void setNextReview(Date nextReview) {
        this.nextReview = nextReview;
    }

    public Date getLastReviewed() {
        return lastReviewed;
    }

    public void setLastReviewed(Date lastReviewed) {
        this.lastReviewed = lastReviewed;
    }

    /** Whether the item has a level of {@link SrsDirection#REVERSE} too ({@link ReversibleSrsEntity}). */
    public boolean isReversible() {
        return false;
    }

    /** The level of the direction; an item that is not {@link #isReversible() reversible} is never learned reverse. */
    public SrsLevel getSrsLevel(SrsDirection direction) {
        return direction == SrsDirection.REVERSE ? SrsLevel.NONE : getSrsLevel();
    }

    public void setSrsLevel(SrsDirection direction, SrsLevel level) {
        requireForward(direction);
        setSrsLevel(level);
    }

    public Date getNextReview(SrsDirection direction) {
        return direction == SrsDirection.REVERSE ? null : getNextReview();
    }

    public void setNextReview(SrsDirection direction, Date nextReview) {
        requireForward(direction);
        setNextReview(nextReview);
    }

    public Date getLastReviewed(SrsDirection direction) {
        return direction == SrsDirection.REVERSE ? null : getLastReviewed();
    }

    public void setLastReviewed(SrsDirection direction, Date lastReviewed) {
        requireForward(direction);
        setLastReviewed(lastReviewed);
    }

    private void requireForward(SrsDirection direction) {
        if (direction == SrsDirection.REVERSE) {
            throw new UnsupportedOperationException(getClass().getSimpleName() + " is practised only forward");
        }
    }

    /** Whether a review is scheduled and its time has come. */
    public boolean isDue(Date now) {
        return nextReview != null && !nextReview.after(now);
    }

    @PostLoad
    protected void rememberSrsLevel() {
        savedSrsLevel = getSrsLevel();
    }

    /** Whether the level differs from the stored one (a new one: from {@code NONE}). */
    public boolean isSrsLevelChanged() {
        return getSrsLevel() != savedSrsLevel;
    }

    /** The level was stored: it is the one to compare with from now on. */
    public void srsLevelSaved() {
        savedSrsLevel = getSrsLevel();
    }
}
