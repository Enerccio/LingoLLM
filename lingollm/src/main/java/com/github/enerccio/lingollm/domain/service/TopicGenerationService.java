package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Has the model write a topic ({@link ComplexTopic}): first the plan (a title and a goal for every lesson, one request),
 * then the lessons one at a time. A lesson is written as any lesson is ({@link LessonGenerationService}, of the kind
 * {@code TOPIC}, about the goal of its part), then split into sections by one more request ({@code start} block and
 * items of each section; asked again up to three times, else the lesson stays one section), and a translation exercise
 * of a few sentences about it is written for its end ({@code TranslationExerciseService.write}; without it when that
 * fails). The first lesson is written
 * with the plan; the next one when the learner asks, or overnight ({@link #prepareAll}) once the lessons before it are
 * finished.
 */
public interface TopicGenerationService {

    /** How many times the model is asked for the plan or the split before giving up. */
    int MAX_ATTEMPTS = 3;
    /** How many sections a lesson is split into: at least, at most. */
    int MIN_SECTIONS = 2;
    int MAX_SECTIONS = 3;
    /** The hour from which the next lessons are written overnight, unless the profile names another. */
    int DEFAULT_HOUR = 3;
    /** How many due cards of earlier lessons a lesson reviews after its exercises, unless the profile says. */
    int DEFAULT_REVIEW_CARDS = 5;
    /** The most due cards a lesson reviews after its exercises. */
    int MAX_REVIEW_CARDS = 20;
    /** How many sentences about a lesson the learner translates at its end, unless the profile says. */
    int DEFAULT_SENTENCES = 2;
    /** The most sentences to translate at the end of a lesson. */
    int MAX_SENTENCES = 5;
    /** How long the overnight preparation waits for one lesson. */
    long PREPARE_TIMEOUT_MINUTES = 30;
    /** How many lessons of the plan one request plans: a longer topic is planned in batches, each after the last. */
    int PLAN_BATCH = 10;
    /** How many planned lessons the model revises from the learner's results before the next lesson is written. */
    int REVISE_AHEAD = 3;
    /** How many of the last finished lessons the revision reads the results of. */
    int REVISE_RESULTS = 5;

    /**
     * Starts writing a topic: the plan, then the first lesson. The plan is asked for {@link #PLAN_BATCH} lessons at a
     * time, each batch continuing the lessons planned before it ({@link TopicCallback#onPlanProgress}). The call returns
     * at once (the first request is sent from the calling thread); the callback gets the topic when the plan is saved
     * ({@link TopicCallback#onPlanned}) and
     * again with its first lesson ({@link TopicCallback#onTopic}). A failure of the first lesson leaves the planned topic
     * with the error ({@link ComplexTopic#getError()}).
     *
     * @param focus        what the topic is about, in the learner's words (required)
     * @param lessons      how many lessons, 1 to {@link ComplexTopicService#MAX_LESSONS}
     * @param defaultWords the words of the static data of the language ({@code LanguageUI.getDefaultWords()})
     * @return cancels the writing
     */
    CancellationToken create(Language language, AI ai, String focus, int lessons, List<Word> defaultWords,
                             TopicCallback callback) throws Exception;

    /**
     * Starts writing the first lesson of the topic that is not written yet, as {@link #create} writes the first one.
     * When lessons of the topic are finished, the model first revises the next {@link #REVISE_AHEAD} planned lessons
     * (from this one on) with the results of the last {@link #REVISE_RESULTS} finished ones (prompt
     * {@code LanguageService.getReviseTopicPrompt}); the plan stays as it is when the revision fails.
     *
     * @throws IllegalStateException when every lesson is written
     */
    CancellationToken writeNext(ComplexTopic topic, AI ai, List<Word> defaultWords, TopicCallback callback)
            throws Exception;

    /**
     * The overnight preparation: for every unfinished topic of every user whose next lesson is due
     * ({@link #needsLesson}) and whose profile writes them overnight, from its hour on and once a day, writes the next
     * lesson as the owner, with the model the settings name for writing lessons. Waits for each lesson; a failure is
     * kept on the topic.
     *
     * @param now the time of the server
     * @return how many lessons were written and how many failed
     */
    Round prepareAll(LocalDateTime now);

    /**
     * Prepares one topic as {@link #prepareAll} does.
     *
     * @return whether its next lesson was written; null when it was not due (not its time, prepared today already, not
     * needed, overnight preparation off)
     */
    Boolean prepare(ComplexTopic topic, LocalDateTime now);

    /** What {@link #prepareAll} did. */
    record Round(int written, int failed) {
    }

    /**
     * Whether the topic's next lesson should be written: the topic is not finished, a lesson is not written yet, and
     * every lesson written is finished (at most one lesson waits for the learner).
     *
     * @param lessons the lessons of the topic ({@link ComplexTopicService#findLessons})
     */
    static boolean needsLesson(ComplexTopic topic, List<Lesson> lessons) {
        if (topic.isFinished()) {
            return false;
        }
        for (Lesson lesson : lessons) {
            if (lesson == null) {
                return true;
            }
            if (!lesson.isFinished()) {
                return false;
            }
        }
        return false;
    }

    interface TopicCallback {

        /** {@code planned} of the {@code total} lessons of a new topic are planned, the next batch is asked for. */
        default void onPlanProgress(int planned, int total) throws Exception {
        }

        /** The plan is written and the topic saved, its first lesson is being written. */
        default void onPlanned(ComplexTopic topic) throws Exception {
        }

        /** The lesson is written and saved with its sections: the topic as it is now. */
        void onTopic(ComplexTopic topic) throws Exception;

        /** Something could not be written. */
        void onError(Throwable error) throws Exception;

        /** The writing was cancelled. */
        default void onCancel() throws Exception {
        }

        /** {@code done} of the {@code total} exercises of the lesson are written (as {@code LessonCallback.onProgress}). */
        default void onProgress(int done, int total) throws Exception {
        }
    }
}
