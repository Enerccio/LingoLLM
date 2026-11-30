package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;

import java.util.List;

/**
 * The tests a learner took in a language profile, for the tab Tests: every attempt (grade tests, the exercises of the
 * lessons, other tests) with its test and how many of its questions were answered right.
 */
public interface TestHistoryService {

    /**
     * An attempt at a test.
     *
     * @param questions the number of questions of the test
     * @param correct   the answers judged right
     * @param partial   the answers judged partly right
     */
    record TestAttempt(TestResult result, Test test, int questions, int correct, int partial) {

        /** @return whether the answers are judged (the attempt has a score) */
        public boolean judged() {
            return result.getScore() != null;
        }
    }

    /**
     * @return the attempts of the current user in the profile at its tests that are not deleted, newest first
     */
    List<TestAttempt> findAttempts(Language language) throws Exception;
}
