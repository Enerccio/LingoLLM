package com.github.enerccio.lingollm.domain.model.impl;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.model.LanguageBoundEntity;
import com.github.enerccio.lingollm.domain.model.LessonItemOutcome;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.LessonSection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.llm.commons.domain.model.converter.LocalDateConverter;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * A lesson the model wrote for the learner: a {@link #getTitle() title}, an {@link #getExplanation() explanation} of
 * what is new (Markdown), and its exercises as a {@link Test} of the type {@code LESSON}. What the lesson is about is in
 * {@link #getItems()} (chosen by {@code LessonItemService}), and every question of the test practises one of them
 * ({@link #getQuestionItems()}: the index of the item for each question, by its ordinal), so the answers can move the SRS
 * level of exactly that item.
 */
@Entity
@Table(name = "lessons")
public class Lesson extends LanguageBoundEntity {

    private static final String ITEMS = "items";
    private static final String QUESTION_ITEMS = "questionItems";
    private static final String OUTCOMES = "outcomes";
    private static final String TOPIC_PART = "topicPart";
    private static final String SECTIONS = "sections";
    private static final String TOPIC_REVIEWS = "topicReviews";
    private static final String TOPIC_TRANSLATION = "topicTranslation";

    /** The day it is for, as the server counts days. */
    @Convert(converter = LocalDateConverter.class)
    @Column(length = 10)
    private LocalDate day;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private LessonKind kind = LessonKind.DAILY;

    /** The exercises; they belong to the lesson. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "test_id")
    @CleanupReference(Policy.OWNS)
    private Test test;

    /** The conversation with the tutor after the lesson, null until it is started; it belongs to the lesson. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chat_id")
    @CleanupReference(Policy.OWNS)
    private FreeChat chat;

    /** The topic the lesson is a part of, null for a lesson of its own; the lesson belongs to the topic. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "topic_id")
    @CleanupReference(Policy.OWNED_BY)
    private ComplexTopic topic;

    /** The learner has done the exercises. */
    @Column(nullable = false)
    private boolean finished = false;

    @ExtendedAttribute
    @Transient
    private String title;

    @ExtendedAttribute
    @Transient
    private String explanation;

    /** The items ({@value #ITEMS}) and which item each question practises ({@value #QUESTION_ITEMS}). */
    @ExtendedAttribute(inject = true, injectPrefix = "details")
    @Transient
    private JsonObject details = new JsonObject();

    public LocalDate getDay() {
        return day;
    }

    public void setDay(LocalDate day) {
        this.day = day;
    }

    public LessonKind getKind() {
        return kind;
    }

    public void setKind(LessonKind kind) {
        this.kind = kind == null ? LessonKind.DAILY : kind;
    }

    public Test getTest() {
        return test;
    }

    public void setTest(Test test) {
        this.test = test;
    }

    public FreeChat getChat() {
        return chat;
    }

    public void setChat(FreeChat chat) {
        this.chat = chat;
    }

    public ComplexTopic getTopic() {
        return topic;
    }

    public void setTopic(ComplexTopic topic) {
        this.topic = topic;
    }

    public boolean isFinished() {
        return finished;
    }

    public void setFinished(boolean finished) {
        this.finished = finished;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getExplanation() {
        return explanation;
    }

    public void setExplanation(String explanation) {
        this.explanation = explanation;
    }

    public JsonObject getDetails() {
        return details;
    }

    public void setDetails(JsonObject details) {
        this.details = details == null ? new JsonObject() : details;
    }

    /** What the lesson is about, new items first. */
    public List<LessonItemRef> getItems() {
        List<LessonItemRef> items = new ArrayList<>();
        JsonElement element = details.get(ITEMS);
        if (element == null || !element.isJsonArray()) {
            return items;
        }
        for (JsonElement value : element.getAsJsonArray()) {
            if (!value.isJsonObject()) {
                continue;
            }
            JsonObject item = value.getAsJsonObject();
            items.add(new LessonItemRef(
                    LessonItemRef.Type.valueOf(string(item, "type")),
                    LessonItemRef.Role.valueOf(string(item, "role")),
                    item.has("script") ? GlyphScript.valueOf(string(item, "script")) : null,
                    string(item, "name"), string(item, "reading"), string(item, "meaning"),
                    item.has("direction") ? SrsDirection.valueOf(string(item, "direction")) : null));
        }
        return items;
    }

    public void setItems(Collection<LessonItemRef> items) {
        JsonArray array = new JsonArray();
        for (LessonItemRef ref : items) {
            JsonObject item = new JsonObject();
            item.addProperty("type", ref.type().name());
            item.addProperty("role", ref.role().name());
            if (ref.script() != null) {
                item.addProperty("script", ref.script().name());
            }
            item.addProperty("name", ref.name());
            item.addProperty("reading", ref.reading());
            item.addProperty("meaning", ref.meaning());
            if (ref.isReverse()) {
                item.addProperty("direction", ref.direction().name());
            }
            array.add(item);
        }
        details.add(ITEMS, array);
    }

    /** For each question of the test (by its ordinal) the index in {@link #getItems()} of the item it practises. */
    public List<Integer> getQuestionItems() {
        List<Integer> indexes = new ArrayList<>();
        JsonElement element = details.get(QUESTION_ITEMS);
        if (element != null && element.isJsonArray()) {
            element.getAsJsonArray().forEach(index -> indexes.add(index.getAsInt()));
        }
        return indexes;
    }

    public void setQuestionItems(Collection<Integer> indexes) {
        JsonArray array = new JsonArray();
        indexes.forEach(array::add);
        details.add(QUESTION_ITEMS, array);
    }

    /**
     * What the exercises did to each item, in the order of {@link #getItems()}, null for an item that could not be found
     * any more; empty until the lesson is finished with judged answers.
     */
    public List<LessonItemOutcome> getOutcomes() {
        List<LessonItemOutcome> outcomes = new ArrayList<>();
        JsonElement element = details.get(OUTCOMES);
        if (element == null || !element.isJsonArray()) {
            return outcomes;
        }
        for (JsonElement value : element.getAsJsonArray()) {
            if (!value.isJsonObject()) {
                outcomes.add(null);
                continue;
            }
            JsonObject outcome = value.getAsJsonObject();
            outcomes.add(new LessonItemOutcome(outcome.get("correct").getAsBoolean(),
                    SrsLevel.valueOf(string(outcome, "before")), SrsLevel.valueOf(string(outcome, "after"))));
        }
        return outcomes;
    }

    public void setOutcomes(Collection<LessonItemOutcome> outcomes) {
        JsonArray array = new JsonArray();
        for (LessonItemOutcome outcome : outcomes) {
            if (outcome == null) {
                array.add(JsonNull.INSTANCE);
                continue;
            }
            JsonObject value = new JsonObject();
            value.addProperty("correct", outcome.correct());
            value.addProperty("before", outcome.before().name());
            value.addProperty("after", outcome.after().name());
            array.add(value);
        }
        details.add(OUTCOMES, array);
    }

    /** Which lesson of its {@link #getTopic() topic} it is (from 0), null for a lesson of its own. */
    public Integer getTopicPart() {
        JsonElement element = details.get(TOPIC_PART);
        return element == null || element.isJsonNull() ? null : element.getAsInt();
    }

    public void setTopicPart(Integer part) {
        if (part == null) {
            details.remove(TOPIC_PART);
        } else {
            details.addProperty(TOPIC_PART, part);
        }
    }

    /**
     * How many due cards of earlier lessons a lesson of a topic reviews after its exercises (the profile's setting when
     * the lesson was written); 0 for none.
     */
    public int getTopicReviews() {
        JsonElement element = details.get(TOPIC_REVIEWS);
        return element == null || element.isJsonNull() ? 0 : element.getAsInt();
    }

    public void setTopicReviews(int reviews) {
        details.addProperty(TOPIC_REVIEWS, Math.max(0, reviews));
    }

    /** The uuid of the {@link Translation} a lesson of a topic has the learner do at its end, null for none. */
    public String getTopicTranslation() {
        JsonElement element = details.get(TOPIC_TRANSLATION);
        return element == null || element.isJsonNull() ? null : element.getAsString();
    }

    public void setTopicTranslation(String uuid) {
        if (uuid == null) {
            details.remove(TOPIC_TRANSLATION);
        } else {
            details.addProperty(TOPIC_TRANSLATION, uuid);
        }
    }

    /**
     * The parts the explanation is split into for a topic, in their order: the learner reads one and does its
     * exercises (the questions about its items) before the next one. Empty for a lesson that is not split.
     */
    public List<LessonSection> getSections() {
        List<LessonSection> sections = new ArrayList<>();
        JsonElement element = details.get(SECTIONS);
        if (element == null || !element.isJsonArray()) {
            return sections;
        }
        for (JsonElement value : element.getAsJsonArray()) {
            if (!value.isJsonObject()) {
                continue;
            }
            JsonObject section = value.getAsJsonObject();
            List<Integer> items = new ArrayList<>();
            JsonElement indexes = section.get("items");
            if (indexes != null && indexes.isJsonArray()) {
                indexes.getAsJsonArray().forEach(index -> items.add(index.getAsInt()));
            }
            sections.add(new LessonSection(string(section, "title"), string(section, "text"), items));
        }
        return sections;
    }

    public void setSections(Collection<LessonSection> sections) {
        JsonArray array = new JsonArray();
        for (LessonSection section : sections) {
            JsonObject value = new JsonObject();
            value.addProperty("title", section.title());
            value.addProperty("text", section.text());
            JsonArray items = new JsonArray();
            section.items().forEach(items::add);
            value.add("items", items);
            array.add(value);
        }
        details.add(SECTIONS, array);
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }
}
