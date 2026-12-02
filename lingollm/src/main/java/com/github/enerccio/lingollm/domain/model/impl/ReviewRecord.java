package com.github.enerccio.lingollm.domain.model.impl;

import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.StudyGrade;
import com.github.enerccio.lingollm.domain.model.LanguageBoundEntity;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Temporal;
import jakarta.persistence.TemporalType;

import java.util.Date;

/**
 * One answer of the learner to a review of a word, a glyph or a grammar point: which item ({@link #getItemType()} with
 * {@link #getItemId()}, a deck card with its own progress in {@link #getCopyId()}), which way, the grade, whether it was
 * right, the SRS level before and after, when and where ({@link ReviewSource}). The history of the reviews: what the
 * items keep is only their current level. Real columns, because the history is counted and filtered in SQL (how often
 * an item was answered right). Taking an answer back in the Study tab deletes its record.
 */
@Entity
@Table(name = "review_records")
public class ReviewRecord extends LanguageBoundEntity {

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private DeckCardType itemType;

    /**
     * The id of the word, glyph or grammar point (a loose link: the item may be purged, the record stays); null for a
     * copy of an item that is not stored (a default of the language), which the copy names.
     */
    private Long itemId;

    /** The id of the deck card when the card is a copy with its own progress, else null. */
    private Long copyId;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private SrsDirection direction;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private StudyGrade grade;

    @Column(nullable = false)
    private boolean correct;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private SrsLevel levelBefore;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private SrsLevel levelAfter;

    @Temporal(TemporalType.TIMESTAMP)
    private Date reviewed;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private ReviewSource source;

    /** The type of the item a review is of. */
    public static DeckCardType typeOf(SrsEntity item) {
        return switch (item) {
            case Word ignored -> DeckCardType.WORD;
            case Glyph ignored -> DeckCardType.GLYPH;
            case Grammar ignored -> DeckCardType.GRAMMAR;
            default -> throw new IllegalArgumentException("Not an item with reviews: " + item);
        };
    }

    public DeckCardType getItemType() {
        return itemType;
    }

    public void setItemType(DeckCardType itemType) {
        this.itemType = itemType;
    }

    public Long getItemId() {
        return itemId;
    }

    public void setItemId(Long itemId) {
        this.itemId = itemId;
    }

    public Long getCopyId() {
        return copyId;
    }

    public void setCopyId(Long copyId) {
        this.copyId = copyId;
    }

    public SrsDirection getDirection() {
        return direction;
    }

    public void setDirection(SrsDirection direction) {
        this.direction = direction;
    }

    public StudyGrade getGrade() {
        return grade;
    }

    public void setGrade(StudyGrade grade) {
        this.grade = grade;
    }

    public boolean isCorrect() {
        return correct;
    }

    public void setCorrect(boolean correct) {
        this.correct = correct;
    }

    public SrsLevel getLevelBefore() {
        return levelBefore;
    }

    public void setLevelBefore(SrsLevel levelBefore) {
        this.levelBefore = levelBefore;
    }

    public SrsLevel getLevelAfter() {
        return levelAfter;
    }

    public void setLevelAfter(SrsLevel levelAfter) {
        this.levelAfter = levelAfter;
    }

    public Date getReviewed() {
        return reviewed;
    }

    public void setReviewed(Date reviewed) {
        this.reviewed = reviewed;
    }

    public ReviewSource getSource() {
        return source;
    }

    public void setSource(ReviewSource source) {
        this.source = source;
    }
}
