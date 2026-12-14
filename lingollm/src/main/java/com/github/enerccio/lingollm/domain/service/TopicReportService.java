package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService.TopicCallback;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;

import java.util.List;
import java.util.Map;

/**
 * The final report of a topic: the model evaluates how the learner did in all of its lessons (the scores of the
 * exercises, the items known and got wrong, the graded translations) and keeps it as {@link ComplexTopic#getReport()}.
 */
public interface TopicReportService {

    /** How many times the model is asked before the report fails. */
    int MAX_ATTEMPTS = 3;
    /** The most points of {@code strengths} and {@code weaknesses} kept. */
    int MAX_POINTS = 5;
    /** The most items to repeat kept. */
    int MAX_REPEAT = 10;

    /**
     * Has the model write the report of a finished topic (prompt {@code LanguageService.getReportTopicPrompt}, asked
     * again with the problems up to {@link #MAX_ATTEMPTS} times). Returns at once; {@code callback.onTopic} gets the
     * topic with its report, a failure {@code onError} (the topic keeps no report).
     *
     * @return cancels the writing
     */
    CancellationToken report(ComplexTopic topic, AI ai, TopicCallback callback) throws Exception;

    /**
     * How the learner did in the written lessons of the topic, as the report's prompt gets them (its {@code lessons}):
     * {@code number}, {@code title}, {@code goal}, {@code score} and {@code maxScore} (when judged), {@code known},
     * {@code mistakes} and {@code translation}.
     *
     * @param finishedOnly only the lessons the learner finished
     */
    List<Map<String, Object>> lessonResults(ComplexTopic topic, boolean finishedOnly) throws Exception;
}
