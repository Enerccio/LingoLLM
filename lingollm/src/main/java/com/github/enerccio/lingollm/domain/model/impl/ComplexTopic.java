package com.github.enerccio.lingollm.domain.model.impl;

import com.github.enerccio.lingollm.domain.model.LanguageBoundEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * A topic: a sequence of lessons about one subject the learner chose, planned together by the model. The plan
 * ({@link #getParts()}: a title and a goal for each lesson) is written first; the lessons ({@link Lesson}s of the kind
 * {@code TOPIC}, linked to the topic) are written one at a time, the first at once and the next ones overnight or when
 * the learner asks. Every lesson is split into sections, and the learner goes through them in order: a section's text,
 * then its exercises. Where the learner is, is {@link #getStep()}, so a topic can be left and continued.
 */
@Entity
@Table(name = "complex_topics")
public class ComplexTopic extends LanguageBoundEntity {

    private static final String PARTS = "parts";

    /** The learner went through every lesson of the topic. */
    @Column(nullable = false)
    private boolean finished = false;

    @ExtendedAttribute
    @Transient
    private String title;

    /** What the learner wants the topic to be about, in their words. */
    @ExtendedAttribute
    @Transient
    private String focus;

    /** Where the learner is: the index of the step ({@code ComplexTopicService.steps}) that is to be done next. */
    @ExtendedAttribute
    @Transient
    private Integer step;

    /** Why the next lesson could not be written the last time it was tried, null when it was not tried or worked. */
    @ExtendedAttribute
    @Transient
    private String error;

    /** The day (ISO) the next lesson was last prepared overnight, so a night tries once. */
    @ExtendedAttribute
    @Transient
    private String prepared;

    /** The plan ({@value #PARTS}). */
    @ExtendedAttribute(inject = true, injectPrefix = "details")
    @Transient
    private JsonObject details = new JsonObject();

    /** One lesson of the plan: its title and what it is to teach. */
    public record Part(String title, String goal) {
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

    public String getFocus() {
        return focus;
    }

    public void setFocus(String focus) {
        this.focus = focus;
    }

    public int getStep() {
        return step == null ? 0 : step;
    }

    public void setStep(int step) {
        this.step = step;
    }

    public String getError() {
        return error;
    }

    public void setError(String error) {
        this.error = error;
    }

    public String getPrepared() {
        return prepared;
    }

    public void setPrepared(String prepared) {
        this.prepared = prepared;
    }

    public JsonObject getDetails() {
        return details;
    }

    public void setDetails(JsonObject details) {
        this.details = details == null ? new JsonObject() : details;
    }

    /** The lessons of the plan, in their order. */
    public List<Part> getParts() {
        List<Part> parts = new ArrayList<>();
        JsonElement element = details.get(PARTS);
        if (element == null || !element.isJsonArray()) {
            return parts;
        }
        for (JsonElement value : element.getAsJsonArray()) {
            if (value.isJsonObject()) {
                JsonObject part = value.getAsJsonObject();
                parts.add(new Part(string(part, "title"), string(part, "goal")));
            }
        }
        return parts;
    }

    public void setParts(Collection<Part> parts) {
        JsonArray array = new JsonArray();
        for (Part part : parts) {
            JsonObject value = new JsonObject();
            value.addProperty("title", part.title());
            value.addProperty("goal", part.goal());
            array.add(value);
        }
        details.add(PARTS, array);
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }
}
