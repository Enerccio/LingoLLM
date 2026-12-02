package com.github.enerccio.lingollm.domain.model.impl;

import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.LanguageBoundEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import java.util.Date;
import java.util.Objects;

/**
 * One card of a {@link Deck}: a <em>loose</em> link to a {@link Word} (by its name and reading), a {@link Glyph} (by
 * its script and name) or a {@link Grammar} point (by its pattern), not a foreign key. The word or glyph is usually the
 * default of the language and not stored, and it keeps its card when the learner changes or resets it. A word or a
 * glyph is on a card one {@link #getDirection() way}; a deck may have both cards of it, each practised and tracked on
 * its own ({@code SrsEntity.getSrsLevel(SrsDirection)}). The cards of a deck follow their {@link #getOrdinal() ordinal}.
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

    /** Which way the word or glyph is practised; {@code null} is {@link SrsDirection#FORWARD} (and grammar). */
    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private SrsDirection direction;

    /** The name of the word or glyph, the pattern of a grammar point. */
    @Column(length = 255)
    private String name;

    /** The reading of a word, {@code null} for a glyph. */
    @Column(length = 64)
    private String reading;

    private Integer ordinal;

    /**
     * A copy: the card has its own SRS level and schedule (below) instead of those of its word or glyph, so studying
     * it never changes the item and the item's level never changes the card. It starts as new.
     */
    @ExtendedAttribute
    @Transient
    private boolean ownProgress;

    /** The level of a copy ({@link #isOwnProgress()}). */
    @ExtendedAttribute
    @Transient
    private SrsLevel ownLevel;

    /** When a copy is due, as epoch milliseconds, {@code null} when it is not scheduled. */
    @ExtendedAttribute
    @Transient
    private Long ownNextReview;

    /** When a copy was last studied, as epoch milliseconds, {@code null} when never. */
    @ExtendedAttribute
    @Transient
    private Long ownLastReviewed;

    /** A card of the word, {@link SrsDirection#FORWARD} (not saved). */
    public static DeckCard of(Word word) {
        return of(word, SrsDirection.FORWARD);
    }

    /** A card of the word practised the given way (not saved). */
    public static DeckCard of(Word word, SrsDirection direction) {
        DeckCard card = new DeckCard();
        card.setType(DeckCardType.WORD);
        card.setName(word.getName());
        card.setReading(word.getReading());
        card.setDirection(direction);
        return card;
    }

    /** A card of the glyph, {@link SrsDirection#FORWARD} (not saved). */
    public static DeckCard of(Glyph glyph) {
        return of(glyph, SrsDirection.FORWARD);
    }

    /** A card of the glyph practised the given way (not saved). */
    public static DeckCard of(Glyph glyph, SrsDirection direction) {
        DeckCard card = new DeckCard();
        card.setType(DeckCardType.GLYPH);
        card.setScript(glyph.getScript());
        card.setName(glyph.getName());
        card.setDirection(direction);
        return card;
    }

    /** A card of the grammar point (not saved). */
    public static DeckCard of(Grammar grammar) {
        DeckCard card = new DeckCard();
        card.setType(DeckCardType.GRAMMAR);
        card.setName(grammar.getName());
        return card;
    }

    /**
     * What the card links to and which way; two cards of a deck never have the same. A forward card has the key it had
     * before cards had directions.
     */
    public String getKey() {
        String way = getDirection() == SrsDirection.REVERSE ? "\u0000R" : "";
        return switch (type) {
            case GLYPH -> "G\u0000" + script + "\u0000" + name + way;
            case GRAMMAR -> "P\u0000" + name;
            case WORD -> "W\u0000" + Word.key(name, reading) + way;
        };
    }

    /** What the card links to, whichever way: the key of the forward card of its item. */
    public String getItemKey() {
        String key = getKey();
        return getDirection() == SrsDirection.REVERSE ? key.substring(0, key.length() - 2) : key;
    }

    /** The key of the forward card of the glyph. */
    public static String key(Glyph glyph) {
        return of(glyph).getKey();
    }

    /** The key of the forward card of the word. */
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

    /** Which way the card is practised, {@link SrsDirection#FORWARD} for a grammar point. */
    public SrsDirection getDirection() {
        return direction == null || type == DeckCardType.GRAMMAR ? SrsDirection.FORWARD : direction;
    }

    public void setDirection(SrsDirection direction) {
        this.direction = direction;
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

    public boolean isOwnProgress() {
        return ownProgress;
    }

    public void setOwnProgress(boolean ownProgress) {
        this.ownProgress = ownProgress;
    }

    /** The level of a copy ({@code NONE} until it is studied). */
    public SrsLevel getOwnLevel() {
        return ownLevel == null ? SrsLevel.NONE : ownLevel;
    }

    public void setOwnLevel(SrsLevel ownLevel) {
        this.ownLevel = ownLevel;
    }

    public Date getOwnNextReview() {
        return ownNextReview == null ? null : new Date(ownNextReview);
    }

    public void setOwnNextReview(Date ownNextReview) {
        this.ownNextReview = ownNextReview == null ? null : ownNextReview.getTime();
    }

    public Date getOwnLastReviewed() {
        return ownLastReviewed == null ? null : new Date(ownLastReviewed);
    }

    public void setOwnLastReviewed(Date ownLastReviewed) {
        this.ownLastReviewed = ownLastReviewed == null ? null : ownLastReviewed.getTime();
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
