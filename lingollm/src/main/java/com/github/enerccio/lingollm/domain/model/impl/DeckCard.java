package com.github.enerccio.lingollm.domain.model.impl;

import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.model.LanguageBoundEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.Objects;

/**
 * One card of a {@link Deck}: a <em>loose</em> link to a {@link Word} (by its name and reading) or a {@link Glyph} (by
 * its script and name), not a foreign key. The word or glyph is usually the default of the language and not stored,
 * and it keeps its card when the learner changes or resets it. The cards of a deck follow their
 * {@link #getOrdinal() ordinal}.
 */
@Entity
@Table(name = "deck_cards")
public class DeckCard extends LanguageBoundEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parentDeck_id")
    @CleanupReference(Policy.OWNED_BY)
    private Deck parentDeck;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private DeckCardType type;

    /** The script of a glyph, {@code null} for a word. */
    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private GlyphScript script;

    /** The name of the word or glyph. */
    @Column(length = 64)
    private String name;

    /** The reading of a word, {@code null} for a glyph. */
    @Column(length = 64)
    private String reading;

    private Integer ordinal;

    /** A card of the word (not saved). */
    public static DeckCard of(Word word) {
        DeckCard card = new DeckCard();
        card.setType(DeckCardType.WORD);
        card.setName(word.getName());
        card.setReading(word.getReading());
        return card;
    }

    /** A card of the glyph (not saved). */
    public static DeckCard of(Glyph glyph) {
        DeckCard card = new DeckCard();
        card.setType(DeckCardType.GLYPH);
        card.setScript(glyph.getScript());
        card.setName(glyph.getName());
        return card;
    }

    /** What the card links to; two cards of a deck never have the same. */
    public String getKey() {
        return type == DeckCardType.GLYPH ? "G\u0000" + script + "\u0000" + name : "W\u0000" + Word.key(name, reading);
    }

    /** The key of the card of the glyph. */
    public static String key(Glyph glyph) {
        return of(glyph).getKey();
    }

    /** The key of the card of the word. */
    public static String key(Word word) {
        return of(word).getKey();
    }

    public Deck getParentDeck() {
        return parentDeck;
    }

    public void setParentDeck(Deck parentDeck) {
        this.parentDeck = parentDeck;
    }

    public DeckCardType getType() {
        return type;
    }

    public void setType(DeckCardType type) {
        this.type = type;
    }

    public GlyphScript getScript() {
        return script;
    }

    public void setScript(GlyphScript script) {
        this.script = script;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getReading() {
        return reading;
    }

    public void setReading(String reading) {
        this.reading = reading;
    }

    public int getOrdinal() {
        return ordinal == null ? 0 : ordinal;
    }

    public void setOrdinal(int ordinal) {
        this.ordinal = ordinal;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof DeckCard other)) {
            return false;
        }
        if (getId() != null || other.getId() != null) {
            return Objects.equals(getId(), other.getId());
        }
        return getKey().equals(other.getKey());
    }

    @Override
    public int hashCode() {
        return getId() != null ? Objects.hashCode(getId()) : getKey().hashCode();
    }
}
