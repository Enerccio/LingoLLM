package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;

/**
 * The model's part of the translation exercises (the tab Translations): it writes English sentences about the
 * learner's topic, helps with a part of a sentence the learner can't translate, and grades the learner's translations
 * of them once all are answered.
 */
public interface TranslationExerciseService {

    /** The fewest sentences an exercise can have. */
    int MIN_SENTENCES = 1;

    /** The most sentences an exercise can have. */
    int MAX_SENTENCES = 30;

    /** How many sentences a new exercise has unless the learner chooses. */
    int DEFAULT_SENTENCES = 10;

    /** How many times the model is asked before the writing or the grading fails. */
    int MAX_ATTEMPTS = 3;

    /** Gets the exercise when the model is done, or why not. Called on another thread. */
    interface TranslationCallback {

        /** The exercise is saved: written, or graded. */
        void onDone(Translation translation) throws Exception;

        void onError(Throwable error) throws Exception;

        default void onCancel() throws Exception {
        }
    }

    /**
     * Starts writing a new exercise. The call returns at once (the request is sent from the calling thread, so a missing
     * prompt or a limit of the user fails here); the callback gets the saved exercise later.
     *
     * @param language the profile of the exercise
     * @param topic    what the sentences should be about, as the learner wrote it
     * @param level    the CEFR level of the sentences, null for the level of the profile
     * @param count    how many sentences ({@link #MIN_SENTENCES} to {@link #MAX_SENTENCES})
     * @return cancels the writing
     */
    CancellationToken write(Language language, AI ai, String topic, CEFR level, int count,
                            TranslationCallback callback) throws Exception;

    /** The longest part of a sentence the learner can ask about. */
    int MAX_HELP_PART = 200;

    /**
     * Has the model say how a part of a sentence is translated (the learner selected it while translating). The help
     * is saved with the sentence ({@code TranslationSentence.helps}) so the grading knows the learner did not know that
     * part; the callback gets the saved exercise. The exercise must not be graded.
     *
     * @param sentence the number of the sentence, from 0
     * @param part     the selected part of the English sentence (at most {@link #MAX_HELP_PART} characters)
     * @return cancels the request
     */
    CancellationToken help(Translation translation, int sentence, String part, AI ai, TranslationCallback callback)
            throws Exception;

    /**
     * Has the translations of an exercise graded: a verdict, a correction and an explanation for every sentence, and a
     * summary. Every sentence must be answered.
     *
     * @return cancels the grading
     */
    CancellationToken grade(Translation translation, AI ai, TranslationCallback callback) throws Exception;
}
