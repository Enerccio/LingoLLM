package com.github.enerccio.lingollm.domain.model.impl;

import com.github.enerccio.lingollm.domain.collections.NoteCategory;
import com.github.enerccio.lingollm.domain.model.LanguageBoundEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * A note the learner writes in a language profile (the tab Notes): a title, a category (grammar, words, other) and the
 * text. A note marked for the lesson planner is given to the model when it writes a daily or extra lesson.
 */
@Entity
@Table(name = "user_notes")
public class UserNote extends LanguageBoundEntity {

    @Column(length = 255)
    private String title;

    @ExtendedAttribute
    @Transient
    private NoteCategory category = NoteCategory.OTHER;

    @ExtendedAttribute
    @Transient
    private String text;

    /** Whether the model gets the note when it writes a lesson. */
    @ExtendedAttribute
    @Transient
    private boolean forLessonPlanner;

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public NoteCategory getCategory() {
        return category;
    }

    public void setCategory(NoteCategory category) {
        this.category = category;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public boolean isForLessonPlanner() {
        return forLessonPlanner;
    }

    public void setForLessonPlanner(boolean forLessonPlanner) {
        this.forLessonPlanner = forLessonPlanner;
    }
}
