package com.github.enerccio.lingollm.domain.model.impl;

import com.github.enerccio.lingollm.domain.model.LanguageBoundEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * A free conversation in the learned language, with no lesson behind it.
 */
@Entity
@Table(name = "free_chats")
public class FreeChat extends LanguageBoundEntity {

    @ExtendedAttribute
    @Transient
    private String rootPrompt;

    @ExtendedAttribute
    @Transient
    private String prompt;

    @ExtendedAttribute
    @Transient
    private String title;

    public String getRootPrompt() {
        return rootPrompt;
    }

    public void setRootPrompt(String rootPrompt) {
        this.rootPrompt = rootPrompt;
    }

    public String getPrompt() {
        return prompt;
    }

    public void setPrompt(String prompt) {
        this.prompt = prompt;
    }

    /**
     * The name the learner gave the chat, null when it was never renamed (the list then shows the topic,
     * {@link #getPrompt()}). Only a name: the system message keeps the topic the chat began with.
     */
    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    /** What the lists show for the chat: its name, else its topic; null when it has neither. */
    public String nameOrTopic() {
        return title != null && !title.isBlank() ? title : prompt != null && !prompt.isBlank() ? prompt : null;
    }
}
