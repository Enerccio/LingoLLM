package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;

import java.util.List;

/**
 * Reads the learner's level from a judged attempt at the grade test ({@link TestJudgingService} judges it). Every
 * question was written for a CEFR level; a level is passed when its questions earned at least {@link #PASS_SHARE} of
 * their points (2 a right answer, 1 a partly right one), and the learner's level is the highest one passed with every
 * level below it passed too. A learner who does not pass A1 is A1, the lowest level there is.
 */
public interface GradeTestService {

    /** The share of the points of a level that passes it. */
    double PASS_SHARE = 0.6;

    /** The points the questions of one level earned. */
    record LevelScore(CEFR level, int score, int maxScore) {

        public boolean passed() {
            return maxScore > 0 && score >= PASS_SHARE * maxScore;
        }
    }

    /**
     * The level read from an attempt, the points of every level the test asked about (easiest first) and the
     * impressions the model wrote (may be null).
     */
    record GradeEvaluation(CEFR level, List<LevelScore> levels, String impressions) {
    }

    /**
     * @param definition the definition of the profile's language, for the levels of a grade test saved before the
     *                   questions kept them
     * @return the level the judged attempt shows; null when the attempt is not judged yet
     */
    GradeEvaluation evaluate(TestResult result, LanguageDefinitionService definition) throws Exception;

    /**
     * Evaluates the judged attempt and sets the level of the profile to it ({@link Language#getUserGrade()}). The
     * impressions of the model become the impressions of the profile ({@link Language#getUserGradeFineDetails()}) when
     * those are empty or are the impressions of an earlier grade test; else they are added below what the learner
     * wrote (in place of the impressions of an earlier grade test there).
     *
     * @return the evaluation and the saved profile
     */
    Applied apply(Language language, TestResult result, LanguageDefinitionService definition) throws Exception;

    record Applied(GradeEvaluation evaluation, Language language) {
    }

    /**
     * The level of the scores, see the class.
     */
    static CEFR levelOf(List<LevelScore> levels) {
        CEFR level = CEFR.A1;
        for (CEFR candidate : CEFR.values()) {
            LevelScore score = levels.stream().filter(s -> s.level() == candidate).findFirst().orElse(null);
            if (score == null || score.maxScore() == 0) {
                // the test did not ask about the level, it neither stops nor raises the result
                continue;
            }
            if (!score.passed()) {
                break;
            }
            level = candidate;
        }
        return level;
    }
}
