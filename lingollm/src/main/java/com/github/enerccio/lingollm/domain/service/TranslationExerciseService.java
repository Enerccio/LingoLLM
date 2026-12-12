package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;

import java.util.List;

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

    /**
     * As {@link #write(Language, AI, String, CEFR, int, TranslationCallback)}, and the sentences should use
     * {@code practise} (what the learner is learning now, e.g. the grammar points and words of a lesson; the prompt's
     * {@code practise}, not kept with the exercise). Null or blank for nothing in particular.
     */
    CancellationToken write(Language language, AI ai, String topic, String practise, CEFR level, int count,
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

    /** One message of a temporary chat about a sentence: the learner's question ({@code USER}) or the answer. */
    record Turn(LLMRole role, String text) {
    }

    /** Gets the answer to a question about a sentence. Called on another thread. */
    interface AskCallback {

        /** The next part of the answer, as the model writes it. */
        void onChunk(String chunk) throws Exception;

        /** The whole answer. */
        void onReply(String reply) throws Exception;

        void onError(Throwable error) throws Exception;

        default void onCancel() throws Exception {
        }
    }

    /**
     * Has the model answer a question of the learner about a sentence of the exercise (why a translation is wrong, how
     * else it could be said...). The model knows the sentence, a good translation, the learner's translation and, once
     * graded, the verdict, the correction and the explanation. The chat is temporary: nothing is saved, the caller
     * keeps the {@code history} and adds the question and the answer to it. The call returns at once; the answer is
     * streamed to the callback.
     *
     * @param sentence the number of the sentence, from 0
     * @param history  the earlier questions and answers of this chat, oldest first
     * @param question the learner's question
     * @return cancels the request
     */
    CancellationToken ask(Translation translation, int sentence, List<Turn> history, String question, AI ai,
                          AskCallback callback) throws Exception;

    /**
     * Has the translations of an exercise graded: a verdict, a correction and an explanation for every sentence, and a
     * summary. Every sentence must be answered.
     *
     * @return cancels the grading
     */
    CancellationToken grade(Translation translation, AI ai, TranslationCallback callback) throws Exception;
}
