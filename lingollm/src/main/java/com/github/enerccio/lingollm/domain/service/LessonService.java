package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.repository.LessonRepository;

import java.util.List;

/**
 * The lessons of the learner; they are written by the model ({@link LessonGenerationService}). Deleting a lesson
 * deletes its exercises.
 */
public interface LessonService extends LanguageBoundService<Lesson, LessonRepository> {

    /** How many days back {@link #findMistakes} looks. */
    int MISTAKE_DAYS = 14;

    /**
     * @return the daily lesson of the profile for today, null when there is none yet
     */
    Lesson findToday(Language language) throws Exception;

    /**
     * @return the lessons of the profile, newest first
     */
    List<Lesson> findNewestFirst(Language language) throws Exception;

    /**
     * @return the exercises of the lesson, loaded
     */
    Test findTest(Lesson lesson) throws Exception;

    /**
     * The learner has done the exercises: the lesson is finished and counted in the statistics of the day. Does nothing
     * for a lesson that is finished already.
     *
     * @return the lesson as saved
     */
    Lesson finish(Lesson lesson) throws Exception;

    /**
     * Finishes the lesson with the judged answers of its exercises: an item is right when none of the answers about it
     * is wrong (partly right ones count as right). For a lesson whose kind {@linkplain LessonKind#movesSrs() moves the
     * SRS levels} every item is reviewed ({@code SrsService.review}); practice leaves the levels as they are. What
     * happened is kept ({@link Lesson#getOutcomes()}); then the lesson is finished as {@link #finish} does. A lesson that
     * is finished already is left as it is (its items are not reviewed twice).
     *
     * @param judged       the questions of the exercises with their verdicts
     * @param defaultWords the words of the static data of the language, for a new word that is not stored yet
     * @return the lesson as saved
     */
    Lesson complete(Lesson lesson, List<TestJudgingService.JudgedQuestion> judged, List<Word> defaultWords) throws Exception;

    /**
     * The items the learner got wrong in the finished lessons of the last {@value #MISTAKE_DAYS} days (today
     * included): for every item the newest outcome decides, so an item answered right since then is not a mistake. The
     * newest mistakes first, as reviews.
     */
    List<LessonItemRef> findMistakes(Language language, int limit) throws Exception;

    /**
     * @return the kind of lesson a lesson made now would be: the daily one while today has none, else an extra one
     */
    LessonKind nextKind(Language language) throws Exception;

}
