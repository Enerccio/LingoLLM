package com.github.enerccio.lingollm.domain.model;

import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.Transient;

/**
 * Something the learner practises with a spaced repetition system: a glyph, a word, a grammar point. Besides the
 * {@link #getSrsLevel() level} it remembers the level it was loaded with, so a save knows whether the level changed
 * ({@link #isSrsLevelChanged()}) and the statistics can count it. A new one counts as loaded with
 * {@link SrsLevel#NONE}, the level of a default that was never stored.
 */
@MappedSuperclass
public abstract class SrsEntity extends LanguageBoundEntity {

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private SrsLevel srsLevel = SrsLevel.NONE;

    /** The level as the database has it (or {@code NONE} for a new one). */
    @Transient
    private SrsLevel savedSrsLevel = SrsLevel.NONE;

    public SrsLevel getSrsLevel() {
        return srsLevel == null ? SrsLevel.NONE : srsLevel;
    }

    public void setSrsLevel(SrsLevel srsLevel) {
        this.srsLevel = srsLevel == null ? SrsLevel.NONE : srsLevel;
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
