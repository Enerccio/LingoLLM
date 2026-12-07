package com.github.enerccio.lingollm.domain.model.impl;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.model.LanguageBoundEntity;
import com.github.enerccio.llm.commons.domain.model.converter.LocalDateConverter;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import java.time.LocalDate;

/**
 * What the learner did on one day in one language profile: how many times they opened it (logins), how many lessons
 * they finished, and how many SRS levels of words, glyphs and grammar points changed (by hand, a mass change or a
 * synchronization). One row per profile and day, made on the first event of the day; the changes of the glyphs are
 * also counted per script in {@link #getDetails()}, and so are the answers given on WaniKani or Bunpro that a
 * synchronization recorded on the day they were given ({@link #getOutsideReviews()}).
 */
@Entity
@Table(name = "daily_statistics")
public class DailyStatistic extends LanguageBoundEntity {

    /** The day, as the server counts days. */
    @Convert(converter = LocalDateConverter.class)
    @Column(length = 10)
    private LocalDate day;

    private int logins;

    private int lessons;

    private int wordSrsChanges;

    private int glyphSrsChanges;

    private int grammarSrsChanges;

    /** The SRS changes of the glyphs per script ({@code glyphSrsChanges_KANJI}...). */
    @ExtendedAttribute(inject = true, injectPrefix = "details")
    @Transient
    private JsonObject details = new JsonObject();

    public LocalDate getDay() {
        return day;
    }

    public void setDay(LocalDate day) {
        this.day = day;
    }

    public int getLogins() {
        return logins;
    }

    public void setLogins(int logins) {
        this.logins = logins;
    }

    public int getLessons() {
        return lessons;
    }

    public void setLessons(int lessons) {
        this.lessons = lessons;
    }

    public int getWordSrsChanges() {
        return wordSrsChanges;
    }

    public void setWordSrsChanges(int wordSrsChanges) {
        this.wordSrsChanges = wordSrsChanges;
    }

    public int getGlyphSrsChanges() {
        return glyphSrsChanges;
    }

    public void setGlyphSrsChanges(int glyphSrsChanges) {
        this.glyphSrsChanges = glyphSrsChanges;
    }

    public int getGrammarSrsChanges() {
        return grammarSrsChanges;
    }

    public void setGrammarSrsChanges(int grammarSrsChanges) {
        this.grammarSrsChanges = grammarSrsChanges;
    }

    public JsonObject getDetails() {
        return details;
    }

    public void setDetails(JsonObject details) {
        this.details = details == null ? new JsonObject() : details;
    }

    /** The key of the answers given outside the app in {@link #getDetails()}. */
    private static final String OUTSIDE_REVIEWS = "outsideReviews";

    /** The answers given on WaniKani or Bunpro on the day (recorded by a synchronization). */
    public int getOutsideReviews() {
        JsonElement element = details.get(OUTSIDE_REVIEWS);
        return element != null && element.isJsonPrimitive() ? element.getAsInt() : 0;
    }

    public void setOutsideReviews(int reviews) {
        details.addProperty(OUTSIDE_REVIEWS, reviews);
    }

    /** Whether the learner practised on the day: opened the profile or answered on WaniKani or Bunpro. */
    public boolean isActive() {
        return logins > 0 || getOutsideReviews() > 0;
    }

    private static String scriptKey(GlyphScript script) {
        return "glyphSrsChanges_" + script.name();
    }

    /** The SRS changes of the glyphs of the script. */
    public int getGlyphSrsChanges(GlyphScript script) {
        JsonElement element = details.get(scriptKey(script));
        return element != null && element.isJsonPrimitive() ? element.getAsInt() : 0;
    }

    public void setGlyphSrsChanges(GlyphScript script, int changes) {
        details.addProperty(scriptKey(script), changes);
    }

    /** All the SRS changes of the day. */
    public int getSrsChanges() {
        return wordSrsChanges + glyphSrsChanges + grammarSrsChanges;
    }

    /** Adds the counts of another row of the same day (two sessions may each have made one). */
    public void add(DailyStatistic other) {
        logins += other.logins;
        lessons += other.lessons;
        wordSrsChanges += other.wordSrsChanges;
        glyphSrsChanges += other.glyphSrsChanges;
        grammarSrsChanges += other.grammarSrsChanges;
        for (GlyphScript script : GlyphScript.values()) {
            int changes = other.getGlyphSrsChanges(script);
            if (changes != 0) {
                setGlyphSrsChanges(script, getGlyphSrsChanges(script) + changes);
            }
        }
        if (other.getOutsideReviews() != 0) {
            setOutsideReviews(getOutsideReviews() + other.getOutsideReviews());
        }
    }
}
