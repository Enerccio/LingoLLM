package com.github.enerccio.lingollm.domain.model.impl;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.LanguageBoundEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.google.gson.JsonObject;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * One character of a writing system the learner practises: a kana, a kanji, a hanja, a Greek letter. It has its
 * {@link #getName() name} (the character itself), its main {@link #getReading() reading} and how well the learner knows
 * it ({@link #getSrsLevel()}).
 * <p>
 * The characters of a script come from the static data of the language (the Jōyō list, the kana tables); a glyph is
 * stored only when the learner changed it (or a synchronization did, see {@code WaniKaniService}), until then the
 * language shows its default. What a script needs beyond the reading is in {@link #getDetails()}: kanji keep their on
 * and kun readings, meanings and words there ({@code KanjiGlyph}).
 */
@Entity
@Table(name = "glyphs")
public class Glyph extends LanguageBoundEntity {

    /** The character, also the key of the glyph within a profile and a script. */
    @Column(length = 16)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private GlyphScript script;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private SrsLevel srsLevel = SrsLevel.NONE;

    /** The main reading: the romanization of a kana, a reading of a kanji. */
    @ExtendedAttribute
    @Transient
    private String reading;

    /**
     * What the script adds to a glyph (for kanji see {@code KanjiGlyph}), stored as {@code details_*} attributes of
     * the extended content.
     */
    @ExtendedAttribute(inject = true, injectPrefix = "details")
    @Transient
    private JsonObject details = new JsonObject();

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public GlyphScript getScript() {
        return script;
    }

    public void setScript(GlyphScript script) {
        this.script = script;
    }

    public SrsLevel getSrsLevel() {
        return srsLevel == null ? SrsLevel.NONE : srsLevel;
    }

    public void setSrsLevel(SrsLevel srsLevel) {
        this.srsLevel = srsLevel == null ? SrsLevel.NONE : srsLevel;
    }

    public String getReading() {
        return reading;
    }

    public void setReading(String reading) {
        this.reading = reading;
    }

    public JsonObject getDetails() {
        return details;
    }

    public void setDetails(JsonObject details) {
        this.details = details == null ? new JsonObject() : details;
    }

    /** The meanings of the glyph: the {@code meanings} list of {@link #getDetails()}, empty for a kana. */
    public List<String> getMeanings() {
        List<String> meanings = new ArrayList<>();
        JsonElement element = details.get("meanings");
        if (element != null && element.isJsonArray()) {
            for (JsonElement value : element.getAsJsonArray()) {
                if (value.isJsonPrimitive()) {
                    meanings.add(value.getAsString());
                }
            }
        }
        return meanings;
    }

    /**
     * A stored glyph is its row (the id, as every entity); a glyph that is still the default of the language has no id
     * and is its character in its script. Without that all the defaults would be equal and a grid would show one of
     * them in every row.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Glyph other)) {
            return false;
        }
        if (getId() != null || other.getId() != null) {
            return Objects.equals(getId(), other.getId());
        }
        return script == other.script && Objects.equals(name, other.name);
    }

    @Override
    public int hashCode() {
        return getId() != null ? Objects.hashCode(getId()) : Objects.hash(script, name);
    }

    /** Whether the glyph is stored, i.e. the learner (or a synchronization) changed it. */
    public boolean isStored() {
        return getId() != null;
    }
}
