package com.github.enerccio.lingollm.domain.model;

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
