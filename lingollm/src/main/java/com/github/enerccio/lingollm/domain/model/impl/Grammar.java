package com.github.enerccio.lingollm.domain.model.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.lingollm.domain.model.GrammarSentence;
import com.github.enerccio.lingollm.domain.model.GrammarSentence.NearMiss;
import com.google.gson.JsonArray;
import org.apache.commons.lang3.StringUtils;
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

/**
 * One grammar point the learner practises in a language profile: its {@link #getName() pattern} (〜ている, "the
 * present perfect"), how it is read where the writing does not say it, its {@link #getMeaning() meaning}, an
 * {@link #getExplanation() explanation} and {@link #getExamples() examples}, how hard it is ({@link #getLevel()}, a
 * CEFR level) and how well the learner knows it ({@link #getSrsLevel()}).
 * <p>
 * Unlike {@link Word} and {@link Glyph} there is no static data of grammar: every grammar point is stored, made by
 * the learner (or later imported), and deleted to the trash. Within a profile the pattern is unique
 * ({@code GrammarService.findByName}). What a language or an import adds is in {@link #getDetails()}.
 */
@Entity
@Table(name = "grammar_points")
public class Grammar extends SrsEntity {

    /** The key of the examples in {@link #getDetails()}. */
    public static final String EXAMPLES = "examples";

    /** The key of the marked example sentences in {@link #getDetails()}. */
    public static final String SENTENCES = "sentences";

    /** The pattern, the name of the grammar point. */
    @Column(length = 255)
    private String name;

    /** How hard the grammar point is, {@code null} when not known. */
    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private CEFR level;


    /** How the pattern is read (for Japanese the kana), empty when the writing says it. */
    @ExtendedAttribute
    @Transient
    private String reading;

    /** What it means or does, short. */
    @ExtendedAttribute
    @Transient
    private String meaning;

    /** How it is used, as long as the learner wants. */
    @ExtendedAttribute
    @Transient
    private String explanation;

    /**
     * One short sentence in the learned language that says what the grammar point expresses without using it, the key
     * words in {@code **bold**}: the last hint of a grammar review.
     */
    @ExtendedAttribute
    @Transient
    private String clue;

    /**
     * The examples ({@value #EXAMPLES}) and what a language or an import adds, stored as {@code details_*} attributes
     * of the extended content.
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

    public CEFR getLevel() {
        return level;
    }

    public void setLevel(CEFR level) {
        this.level = level;
    }


    public String getReading() {
        return reading;
    }

    public void setReading(String reading) {
        this.reading = reading;
    }

    public String getMeaning() {
        return meaning;
    }

    public void setMeaning(String meaning) {
        this.meaning = meaning;
    }

    public String getExplanation() {
        return explanation;
    }

    public void setExplanation(String explanation) {
        this.explanation = explanation;
    }

    public String getClue() {
        return clue;
    }

    public void setClue(String clue) {
        this.clue = clue;
    }

    public JsonObject getDetails() {
        return details;
    }

    public void setDetails(JsonObject details) {
        this.details = details == null ? new JsonObject() : details;
    }

    /** The example sentences, in their order. */
    public List<String> getExamples() {
        List<String> examples = new ArrayList<>();
        JsonElement element = details.get(EXAMPLES);
        if (element != null && element.isJsonArray()) {
            for (JsonElement value : element.getAsJsonArray()) {
                if (value.isJsonPrimitive()) {
                    examples.add(value.getAsString());
                }
            }
        }
        return examples;
    }

    /** Sets the example sentences (blank ones left out, the rest trimmed). */
    public void setExamples(Collection<String> examples) {
        JsonArray array = new JsonArray();
        for (String example : examples) {
            if (example != null && !example.isBlank()) {
                array.add(example.trim());
            }
        }
        details.add(EXAMPLES, array);
    }

    /**
     * The example sentences with the grammar marked (written by the model), in their order: the fill-in-the-blank
     * reviews of the grammar point ({@link GrammarSentence}).
     */
    public List<GrammarSentence> getSentences() {
        List<GrammarSentence> sentences = new ArrayList<>();
        JsonElement element = details.get(SENTENCES);
        if (element != null && element.isJsonArray()) {
            for (JsonElement value : element.getAsJsonArray()) {
                if (value.isJsonObject()) {
                    JsonObject object = value.getAsJsonObject();
                    List<String> alternatives = new ArrayList<>();
                    if (object.get("alternatives") != null && object.get("alternatives").isJsonArray()) {
                        object.getAsJsonArray("alternatives").forEach(alternative -> {
                            if (alternative.isJsonPrimitive()) {
                                alternatives.add(alternative.getAsString());
                            }
                        });
                    }
                    List<NearMiss> nearMisses = new ArrayList<>();
                    if (object.get("nearMisses") != null && object.get("nearMisses").isJsonArray()) {
                        object.getAsJsonArray("nearMisses").forEach(miss -> {
                            if (miss.isJsonObject()) {
                                nearMisses.add(new NearMiss(string(miss.getAsJsonObject(), "answer"),
                                        string(miss.getAsJsonObject(), "nudge")));
                            }
                        });
                    }
                    GrammarSentence sentence = new GrammarSentence(string(object, "sentence"),
                            string(object, "target"), string(object, "translation"), string(object, "hint"),
                            string(object, "reading"), string(object, "cue"), alternatives, nearMisses);
                    if (sentence.isValid()) {
                        sentences.add(sentence);
                    }
                }
            }
        }
        return sentences;
    }

    /** Sets the marked example sentences (those whose target is not part of the sentence left out). */
    public void setSentences(Collection<GrammarSentence> sentences) {
        JsonArray array = new JsonArray();
        for (GrammarSentence sentence : sentences) {
            if (sentence != null && sentence.isValid()) {
                JsonObject object = new JsonObject();
                object.addProperty("sentence", sentence.sentence());
                object.addProperty("target", sentence.target());
                object.addProperty("translation", StringUtils.defaultString(sentence.translation()));
                if (StringUtils.isNotBlank(sentence.hint())) {
                    object.addProperty("hint", sentence.hint());
                }
                if (StringUtils.isNotBlank(sentence.reading())) {
                    object.addProperty("reading", sentence.reading());
                }
                if (StringUtils.isNotBlank(sentence.cue())) {
                    object.addProperty("cue", sentence.cue());
                }
                if (!sentence.alternatives().isEmpty()) {
                    JsonArray alternatives = new JsonArray();
                    sentence.alternatives().forEach(alternatives::add);
                    object.add("alternatives", alternatives);
                }
                if (!sentence.nearMisses().isEmpty()) {
                    JsonArray nearMisses = new JsonArray();
                    for (NearMiss miss : sentence.nearMisses()) {
                        JsonObject value = new JsonObject();
                        value.addProperty("answer", miss.answer());
                        value.addProperty("nudge", StringUtils.defaultString(miss.nudge()));
                        nearMisses.add(value);
                    }
                    object.add("nearMisses", nearMisses);
                }
                array.add(object);
            }
        }
        details.add(SENTENCES, array);
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || !value.isJsonPrimitive() ? null : value.getAsString();
    }
}
