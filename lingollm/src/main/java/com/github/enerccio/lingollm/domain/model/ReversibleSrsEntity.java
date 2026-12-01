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
 * Something practised both ways, a word or a glyph: besides the level of {@link SrsDirection#FORWARD} (writing to
 * reading, the one WaniKani has) it has a level of its own for {@link SrsDirection#REVERSE} (reading to writing) with
 * its own schedule. The reverse level is never taken from WaniKani; it starts when the item is put on a deck the
 * reverse way ({@code DeckCardService.addToDeck}) and moves with the reverse reviews of the lessons.
 */
@MappedSuperclass
public abstract class ReversibleSrsEntity extends SrsEntity {

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private SrsLevel reverseSrsLevel = SrsLevel.NONE;

    @SuppressWarnings("deprecation")
    @Temporal(TemporalType.TIMESTAMP)
    private Date reverseNextReview;

    @SuppressWarnings("deprecation")
    @Temporal(TemporalType.TIMESTAMP)
    private Date reverseLastReviewed;

    @Transient
    private SrsLevel savedReverseSrsLevel = SrsLevel.NONE;

    @Override
    public boolean isReversible() {
        return true;
    }

    public SrsLevel getReverseSrsLevel() {
        return reverseSrsLevel == null ? SrsLevel.NONE : reverseSrsLevel;
    }

    public void setReverseSrsLevel(SrsLevel reverseSrsLevel) {
        this.reverseSrsLevel = reverseSrsLevel == null ? SrsLevel.NONE : reverseSrsLevel;
    }

    public Date getReverseNextReview() {
        return reverseNextReview;
    }

    public void setReverseNextReview(Date reverseNextReview) {
        this.reverseNextReview = reverseNextReview;
    }

    public Date getReverseLastReviewed() {
        return reverseLastReviewed;
    }

    public void setReverseLastReviewed(Date reverseLastReviewed) {
        this.reverseLastReviewed = reverseLastReviewed;
    }

    @Override
    public SrsLevel getSrsLevel(SrsDirection direction) {
        return direction == SrsDirection.REVERSE ? getReverseSrsLevel() : getSrsLevel();
    }

    @Override
    public void setSrsLevel(SrsDirection direction, SrsLevel level) {
        if (direction == SrsDirection.REVERSE) {
            setReverseSrsLevel(level);
        } else {
            setSrsLevel(level);
        }
    }

    @Override
    public Date getNextReview(SrsDirection direction) {
        return direction == SrsDirection.REVERSE ? reverseNextReview : getNextReview();
    }

    @Override
    public void setNextReview(SrsDirection direction, Date nextReview) {
        if (direction == SrsDirection.REVERSE) {
            reverseNextReview = nextReview;
        } else {
            setNextReview(nextReview);
        }
    }

    @Override
    public Date getLastReviewed(SrsDirection direction) {
        return direction == SrsDirection.REVERSE ? reverseLastReviewed : getLastReviewed();
    }

    @Override
    public void setLastReviewed(SrsDirection direction, Date lastReviewed) {
        if (direction == SrsDirection.REVERSE) {
            reverseLastReviewed = lastReviewed;
        } else {
            setLastReviewed(lastReviewed);
        }
    }

    @PostLoad
    protected void rememberReverseSrsLevel() {
        savedReverseSrsLevel = getReverseSrsLevel();
    }

    /** Whether either level differs from the stored one. */
    @Override
    public boolean isSrsLevelChanged() {
        return super.isSrsLevelChanged() || getReverseSrsLevel() != savedReverseSrsLevel;
    }

    @Override
    public void srsLevelSaved() {
        super.srsLevelSaved();
        savedReverseSrsLevel = getReverseSrsLevel();
    }
}
