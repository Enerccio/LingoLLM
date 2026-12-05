package com.github.enerccio.lingollm.domain.model.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.model.LanguageBoundEntity;
import com.github.enerccio.lingollm.domain.model.TranslationHelp;
import com.github.enerccio.lingollm.domain.model.TranslationSentence;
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

/**
 * A translation exercise of the tab Translations: the model wrote English {@link #getSentences() sentences} about the
 * learner's {@link #getTopic() topic} at a CEFR {@link #getLevel() level}; the learner translates them into the
 * language of the profile, one by one, and may stop and come back any time (the answers are saved as they are
 * written). When every sentence is answered the model grades the translations ({@link #isGraded()}) and writes a
 * {@link #getSummary() summary}.
 */
@Entity
@Table(name = "translations")
public class Translation extends LanguageBoundEntity {

    private static final String SENTENCES = "sentences";

    @Column(length = 255)
    private String topic;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private CEFR level;

    /** The sentences ({@value #SENTENCES}). */
    @ExtendedAttribute(inject = true, injectPrefix = "details")
    @Transient
    private JsonObject details = new JsonObject();

    /** What the grading says about the whole exercise, null until it is graded. */
    @ExtendedAttribute
    @Transient
    private String summary;

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic;
    }

    public CEFR getLevel() {
        return level;
    }

    public void setLevel(CEFR level) {
        this.level = level;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    /** The sentences, in their order. */
    public List<TranslationSentence> getSentences() {
        List<TranslationSentence> sentences = new ArrayList<>();
        JsonElement element = details == null ? null : details.get(SENTENCES);
        if (element == null || !element.isJsonArray()) {
            return sentences;
        }
        for (JsonElement value : element.getAsJsonArray()) {
            if (!value.isJsonObject()) {
                continue;
            }
            JsonObject sentence = value.getAsJsonObject();
            String verdict = string(sentence, "verdict");
            List<TranslationHelp> helps = new ArrayList<>();
            JsonElement helpArray = sentence.get("helps");
            if (helpArray != null && helpArray.isJsonArray()) {
                for (JsonElement helpValue : helpArray.getAsJsonArray()) {
                    if (helpValue.isJsonObject()) {
                        JsonObject help = helpValue.getAsJsonObject();
                        helps.add(new TranslationHelp(string(help, "part"), string(help, "translation"),
                                string(help, "note")));
                    }
                }
            }
            sentences.add(new TranslationSentence(string(sentence, "sentence"), string(sentence, "sample"),
                    string(sentence, "answer"), verdict == null ? null : TestVerdict.valueOf(verdict),
                    string(sentence, "correction"), string(sentence, "explanation"), helps));
        }
        return sentences;
    }

    public void setSentences(Collection<TranslationSentence> sentences) {
        JsonArray array = new JsonArray();
        for (TranslationSentence sentence : sentences) {
            JsonObject value = new JsonObject();
            value.addProperty("sentence", sentence.sentence());
            value.addProperty("sample", sentence.sample());
            if (sentence.answer() != null) {
                value.addProperty("answer", sentence.answer());
            }
            if (sentence.verdict() != null) {
                value.addProperty("verdict", sentence.verdict().name());
            }
            if (sentence.correction() != null) {
                value.addProperty("correction", sentence.correction());
            }
            if (sentence.explanation() != null) {
                value.addProperty("explanation", sentence.explanation());
            }
            if (sentence.isHelped()) {
                JsonArray helps = new JsonArray();
                for (TranslationHelp help : sentence.helps()) {
                    JsonObject helpValue = new JsonObject();
                    helpValue.addProperty("part", help.part());
                    helpValue.addProperty("translation", help.translation());
                    if (help.note() != null) {
                        helpValue.addProperty("note", help.note());
                    }
                    helps.add(helpValue);
                }
                value.add("helps", helps);
            }
            array.add(value);
        }
        if (details == null) {
            details = new JsonObject();
        }
        details.add(SENTENCES, array);
    }

    /** How many sentences the learner has answered. */
    public int getAnswered() {
        return (int) getSentences().stream().filter(TranslationSentence::isAnswered).count();
    }

    /** Whether every sentence has a verdict. */
    public boolean isGraded() {
        List<TranslationSentence> sentences = getSentences();
        return !sentences.isEmpty() && sentences.stream().allMatch(sentence -> sentence.verdict() != null);
    }

    /** The points of the graded sentences: 2 for a correct translation, 1 for a partly correct one. */
    public int getScore() {
        int score = 0;
        for (TranslationSentence sentence : getSentences()) {
            if (sentence.verdict() == TestVerdict.CORRECT) {
                score += 2;
            } else if (sentence.verdict() == TestVerdict.PARTIAL) {
                score += 1;
            }
        }
        return score;
    }

    /** The points of a fully correct exercise. */
    public int getMaxScore() {
        return getSentences().size() * 2;
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }
}
