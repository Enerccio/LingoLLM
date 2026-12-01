package com.github.enerccio.lingollm.domain.model.impl;

import com.github.enerccio.lingollm.domain.model.LanguageBoundEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * A deck of cards the learner puts together in a language profile: words and glyphs to practise together. The cards
 * are {@link DeckCard}s, links to the words and glyphs by their keys (a word or a glyph is often only the default of
 * the language and not stored). Deleting a deck deletes its cards.
 */
@Entity
@Table(name = "decks")
public class Deck extends LanguageBoundEntity {

    @Column(length = 255)
    private String name;

    @ExtendedAttribute
    @Transient
    private String description;

    /**
     * Whether the Study tab shows a failed card again in the same session until it passes; {@code null} takes the
     * default of the profile ({@link Language#getStudyRepeatFailed()}), then of the user.
     */
    @ExtendedAttribute
    @Transient
    private Boolean repeatFailed;

    public Boolean getRepeatFailed() {
        return repeatFailed;
    }

    public void setRepeatFailed(Boolean repeatFailed) {
        this.repeatFailed = repeatFailed;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}
