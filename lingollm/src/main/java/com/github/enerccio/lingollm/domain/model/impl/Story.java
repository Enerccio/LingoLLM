package com.github.enerccio.lingollm.domain.model.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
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

/**
 * A short story the model wrote for the learner (the tab Fiction): from the {@link #getPlot() plot} the learner
 * proposed, at a CEFR {@link #getLevel() level}, in the language of the profile ({@link #getText()}, Markdown; for
 * Japanese with readings in brackets after the kanji above the level), with an English {@link #getTranslation()}. A
 * second pass writes reading comprehension questions about it, a {@link Test} of the type {@code STORY} that belongs
 * to the story.
 */
@Entity
@Table(name = "stories")
public class Story extends LanguageBoundEntity {

    @Column(length = 255)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private CEFR level;

    /** The questions about the story, null until they are written; they belong to the story. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "test_id")
    @CleanupReference(Policy.OWNS)
    private Test test;

    /** What the learner asked the story to be about. */
    @ExtendedAttribute
    @Transient
    private String plot;

    @ExtendedAttribute
    @Transient
    private String text;

    @ExtendedAttribute
    @Transient
    private String translation;

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public CEFR getLevel() {
        return level;
    }

    public void setLevel(CEFR level) {
        this.level = level;
    }

    public Test getTest() {
        return test;
    }

    public void setTest(Test test) {
        this.test = test;
    }

    public String getPlot() {
        return plot;
    }

    public void setPlot(String plot) {
        this.plot = plot;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public String getTranslation() {
        return translation;
    }

    public void setTranslation(String translation) {
        this.translation = translation;
    }
}
