package com.github.enerccio.lingollm.domain.collections;

import com.github.enerccio.lingollm.loc.LL_L;

import java.util.Locale;

/**
 * What a model is asked to do. A language profile and the user's settings can name a model for each task
 * ({@code Language.getTaskModel}, {@code UserSetting.getTaskModel}), so a strong model can write the tests while a
 * cheap one grades the answers, or an AI with prompt caching serves the chats while one without it writes the lessons
 * ({@code ModelChooser}).
 */
public enum ModelTask {
    /** Free chats and the chats of lessons: many turns over a growing history. */
    CHAT,
    /** Writing lessons. */
    LESSONS,
    /** Writing tests (practice tests and the grade test) and the sentences of translation exercises. */
    TESTS,
    /** Grading answers (tests, lessons, stories, translations) and the summaries of the grading. */
    GRADING,
    /** Writing stories. */
    STORIES,
    /** Writing grammar points and their sentences. */
    GRAMMAR;

    /** The key of the name of the task on the screen. */
    public LL_L getLabel() {
        return switch (this) {
            case CHAT -> LL_L.ENUM_MODEL_TASK_CHAT;
            case LESSONS -> LL_L.ENUM_MODEL_TASK_LESSONS;
            case TESTS -> LL_L.ENUM_MODEL_TASK_TESTS;
            case GRADING -> LL_L.ENUM_MODEL_TASK_GRADING;
            case STORIES -> LL_L.ENUM_MODEL_TASK_STORIES;
            case GRAMMAR -> LL_L.ENUM_MODEL_TASK_GRAMMAR;
        };
    }

    /** The name of the task in the HTTP API and in the stored settings ({@code chat}, {@code lessons}...). */
    public String getKey() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The task of the key ({@link #getKey()}), null for none. */
    public static ModelTask ofKey(String key) {
        for (ModelTask task : values()) {
            if (task.getKey().equals(key)) {
                return task;
            }
        }
        return null;
    }
}
