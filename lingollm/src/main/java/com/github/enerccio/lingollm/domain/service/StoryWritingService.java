package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Story;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;

/**
 * Has the model write a short story from the learner's plot (the tab Fiction), then a second pass the reading
 * comprehension questions about it: a test of the type {@code STORY} ({@link LanguageDefinitionService#createTest})
 * whose instructions carry the story, so every question is answered from it.
 */
public interface StoryWritingService {

    /** How many questions the second pass writes. */
    int QUESTIONS = 5;

    /** How many times the model is asked for the story before the writing fails. */
    int MAX_ATTEMPTS = 3;

    /** Gets the story when it is written, or why not. Called on another thread. */
    interface StoryCallback {

        /** The story is written and saved; its questions are written next. */
        default void onStoryWritten(Story story) throws Exception {
        }

        /** {@code done} of the {@code total} questions are written (0 before the first request). */
        default void onProgress(int done, int total) throws Exception {
        }

        /** The story and its questions are saved. */
        void onStory(Story story) throws Exception;

        /**
         * The writing failed. A story that was written stays saved without questions
         * ({@link #writeQuestions} writes them again).
         */
        void onError(Throwable error) throws Exception;

        default void onCancel() throws Exception {
        }
    }

    /**
     * Starts writing a story and then its questions. The call returns at once (the request is sent from the calling
     * thread, so a missing prompt or a limit of the user fails here); the callback gets the results later.
     *
     * @param language the profile of the story
     * @param plot     what the story should be about, as the learner wrote it
     * @param level    the CEFR level of the story, null for the level of the profile
     * @return cancels the writing
     */
    CancellationToken write(Language language, AI ai, String plot, CEFR level, StoryCallback callback) throws Exception;

    /**
     * Writes the questions of a story that has none (or replaces them: the old test is deleted when the new one is
     * saved).
     */
    CancellationToken writeQuestions(Story story, AI ai, StoryCallback callback) throws Exception;

    /** About how many words long a story of the level is: 120 at A1 up to 700 at C2. */
    static int words(CEFR level) {
        return switch (level == null ? CEFR.A1 : level) {
            case A1 -> 120;
            case A2 -> 200;
            case B1 -> 320;
            case B2 -> 450;
            case C1 -> 600;
            case C2 -> 700;
        };
    }
}
