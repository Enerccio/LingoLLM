package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;

import java.util.List;

/**
 * Has the model write a lesson. {@link LessonItemService} chooses what it is about; the model writes the explanation in
 * one request (asked again when the answer is not what was asked, up to three times), then the exercises as a test of
 * the language ({@link LanguageDefinitionService#createTest}), every question practising one item of the lesson. The
 * lesson is saved with its exercises at the end; nothing is saved when anything fails. Practice of an earlier lesson
 * reuses its explanation and has only the exercises written.
 */
public interface LessonGenerationService {

    /**
     * Starts writing a lesson. The call returns at once (the first request is sent from the calling thread, so a
     * missing prompt or a limit of the user fails here); the callback gets the lesson or the failure later, on another
     * thread. The new items are the vetted ones (the grammar points of the profile and the words of the language not
     * learned yet) and those the model chooses itself, at least {@code SUGGESTED_GRAMMAR} grammar points and
     * {@code SUGGESTED_WORDS} words; what it chose that the profile doesn't have is stored with the lesson. So there is
     * always something to learn.
     *
     * @param kind         the daily lesson or an extra one
     * @param defaultWords the words of the static data of the language ({@code LanguageUI.getDefaultWords()})
     * @return cancels the writing
     */
    default CancellationToken createLesson(Language language, AI ai, LessonKind kind, List<Word> defaultWords,
                                           LessonCallback callback) throws Exception {
        return createLesson(language, ai, kind, null, defaultWords, callback);
    }

    /**
     * Starts writing a lesson as {@link #createLesson(Language, AI, LessonKind, List, LessonCallback)} does, about what
     * the learner wants to focus on.
     *
     * @param focus what the lesson should focus on, in the learner's words (prompt variable {@code focus}); null or
     *              blank for none
     */
    CancellationToken createLesson(Language language, AI ai, LessonKind kind, String focus, List<Word> defaultWords,
                                   LessonCallback callback) throws Exception;

    /**
     * Starts writing new exercises for the items of an earlier lesson: a lesson of the kind
     * {@link LessonKind#PRACTICE} with the title and the explanation of the earlier one (the model writes only the
     * exercises). Items that can't be found any more are left out.
     *
     * @throws NothingToLearnException when none of the items can be found any more
     */
    CancellationToken createPractice(Lesson source, AI ai, List<Word> defaultWords, LessonCallback callback)
            throws Exception;

    /**
     * Starts writing a lesson of the items the learner got wrong recently ({@link LessonService#findMistakes}, as many
     * as a daily lesson has reviews): a lesson of the kind {@link LessonKind#MISTAKES} whose explanation explains them
     * again.
     *
     * @throws NothingToLearnException when there are no mistakes
     */
    CancellationToken createMistakesLesson(Language language, AI ai, List<Word> defaultWords, LessonCallback callback)
            throws Exception;

    interface LessonCallback {

        /** The lesson is written and saved with its exercises. */
        void onLesson(Lesson lesson) throws Exception;

        /** The lesson could not be written. */
        void onError(Throwable error) throws Exception;

        /** The writing was cancelled. */
        default void onCancel() throws Exception {
        }

        /**
         * {@code done} of the {@code total} exercises are written: called with 0 when the explanation is written and
         * the exercises are asked for.
         */
        default void onProgress(int done, int total) throws Exception {
        }
    }

    /** There is nothing new to learn and nothing to review (or no mistake to practise): a lesson would be empty. */
    class NothingToLearnException extends Exception {
        public NothingToLearnException() {
            super("There is nothing to learn or review");
        }
    }
}
