package com.github.enerccio.lingollm.domain.model.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.LanguageBoundEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * One word of the vocabulary the learner practises: its {@link #getName() name} (how it is written), its
 * {@link #getReading() reading} (for Japanese the kana; for a language written as it is read, empty), its
 * {@link #getMeanings() meanings}, how hard it is ({@link #getLevel()}, a CEFR level) and how well the learner knows it
 * ({@link #getSrsLevel()}).
 * <p>
 * As {@link Glyph}, the words of a language come from its static data (Japanese: the JLPT word lists, see
 * {@code JapaneseWord}); a word is stored only when the learner changed it, until then the language shows its default.
 * A word is the name with the reading: Japanese has words written alike and read differently (明日: あした, あす).
 * What a language needs beyond that is in {@link #getDetails()}.
 */
@Entity
@Table(name = "words")
public class Word extends LanguageBoundEntity {

    /** The key of the meanings in {@link #getDetails()}. */
    public static final String MEANINGS = "meanings";

    /** How the word is written. */
    @Column(length = 64)
    private String name;

    /** How the word is read, empty when the writing says it. */
    @Column(length = 64)
    private String reading;

    /** How hard the word is, {@code null} when not known. */
    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private CEFR level;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private SrsLevel srsLevel = SrsLevel.NONE;

    /**
     * The meanings ({@value #MEANINGS}) and what the language adds to a word (for Japanese see {@code JapaneseWord}),
     * stored as {@code details_*} attributes of the extended content.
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

    public String getReading() {
        return reading;
    }

    public void setReading(String reading) {
        this.reading = reading;
    }

    public CEFR getLevel() {
        return level;
    }

    public void setLevel(CEFR level) {
        this.level = level;
    }

    public SrsLevel getSrsLevel() {
        return srsLevel == null ? SrsLevel.NONE : srsLevel;
    }

    public void setSrsLevel(SrsLevel srsLevel) {
        this.srsLevel = srsLevel == null ? SrsLevel.NONE : srsLevel;
    }

    public JsonObject getDetails() {
        return details;
    }

    public void setDetails(JsonObject details) {
        this.details = details == null ? new JsonObject() : details;
    }

    public List<String> getMeanings() {
        return getDetailList(MEANINGS);
    }

    public void setMeanings(Collection<String> meanings) {
        setDetailList(MEANINGS, meanings);
    }

    /** A list of strings of {@link #getDetails()}, empty when the key is missing. */
    public List<String> getDetailList(String key) {
        List<String> values = new ArrayList<>();
        JsonElement element = details.get(key);
        if (element != null && element.isJsonArray()) {
            for (JsonElement value : element.getAsJsonArray()) {
                if (value.isJsonPrimitive()) {
                    values.add(value.getAsString());
                }
            }
        }
        return values;
    }

    /** Puts the values (blank ones left out, the rest trimmed) as a list under the key of {@link #getDetails()}. */
    public void setDetailList(String key, Collection<String> values) {
        JsonArray array = new JsonArray();
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                array.add(value.trim());
            }
        }
        details.add(key, array);
    }

    /** The key of a word within a profile: the name with the reading. */
    public String getKey() {
        return key(name, reading);
    }

    /** The key of the word written as the name and read as the reading. */
    public static String key(String name, String reading) {
        return Objects.toString(name, "") + "\u0000" + Objects.toString(reading, "");
    }

    /**
     * A stored word is its row (the id, as every entity); a word that is still the default of the language has no id
     * and is its name with its reading (else all the defaults would be equal).
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Word other)) {
            return false;
        }
        if (getId() != null || other.getId() != null) {
            return Objects.equals(getId(), other.getId());
        }
        return Objects.equals(name, other.name) && Objects.equals(reading, other.reading);
    }

    @Override
    public int hashCode() {
        return getId() != null ? Objects.hashCode(getId()) : Objects.hash(name, reading);
    }

    /** Whether the word is stored, i.e. the learner changed it. */
    public boolean isStored() {
        return getId() != null;
    }
}
