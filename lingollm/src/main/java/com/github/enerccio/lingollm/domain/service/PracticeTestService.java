package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService.TestCallback;
import com.github.enerccio.lingollm.domain.service.LessonGenerationService.NothingToLearnException;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;

import java.util.List;

/**
 * The test of the tab Tests (<i>Take new test</i>): a test of what the learner has practised so far. {@link #pick}
 * chooses the items, the model writes one question about each of them (the questions a lesson reviews them with) and
 * the test is saved as a {@code REGULAR} test; the learner's answers are then graded by the model
 * ({@code TestJudgingService.judgeWithModel}). The test moves no SRS level.
 */
public interface PracticeTestService {

    /** How many items (and so questions) a test has at most. */
    int QUESTIONS = 10;

    /** How many of them are recent mistakes at most. */
    int MISTAKES = 4;

    /** How many days back a wrong answer counts as a recent mistake. */
    int MISTAKE_DAYS = 14;

    /** How many of the words the learner knows the model is given to build the sentences of. */
    int KNOWN_WORDS = 30;

    /**
     * Chooses the items of a test among those the learner has practised (a word or glyph either way, its level in that
     * direction not {@code NONE}; a grammar point): first the recent mistakes ({@link #MISTAKES} at most, the newest
     * first, each item once), then a random choice of the rest taking grammar points, words and glyphs in turn, the
     * items of lower SRS levels more likely.
     *
     * @return at most {@link #QUESTIONS} items, empty when the learner has practised nothing yet
     */
    List<SrsReview> pick(Language language) throws Exception;

    /**
     * Starts writing a test of {@link #pick picked} items. The call returns at once; the callback gets the saved test
     * or the failure later, on another thread.
     *
     * @param name the name of the test
     * @return cancels the writing
     * @throws NothingToLearnException when the learner has practised nothing yet
     */
    CancellationToken create(Language language, AI ai, String name, TestCallback callback) throws Exception;
}
