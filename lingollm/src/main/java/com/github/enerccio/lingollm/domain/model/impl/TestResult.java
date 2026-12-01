package com.github.enerccio.lingollm.domain.model.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.model.LanguageBoundEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.*;

/**
 * One attempt at a {@link Test}, its answers are {@link TestQuestionResult}s.
 */
@Entity
@Table(name = "test_results")
public class TestResult extends LanguageBoundEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "test_id")
    @CleanupReference(Policy.OWNED_BY)
    private Test test;

    /**
     * The learner has finished the attempt. The result is created when the test is started and its answers are recorded
     * as they are given, so an attempt that is not finished can be continued (a column: the application looks for it).
     */
    @Column(name = "finished", nullable = false)
    private boolean finished = false;

    @ExtendedAttribute
    @Transient
    private Integer score;

    @ExtendedAttribute
    @Transient
    private Integer maxScore;

    // set when the answers are judged, so a list of attempts needs not load the answers
    @ExtendedAttribute
    @Transient
    private Integer questionCount;

    @ExtendedAttribute
    @Transient
    private Integer correctCount;

    @ExtendedAttribute
    @Transient
    private Integer partialCount;

    // the level a judged grade test shows, null for other tests
    @ExtendedAttribute
    @Transient
    private CEFR level;

    // what the model thinks of the learner after a grade test (strong and weak points), null for other tests
    @ExtendedAttribute
    @Transient
    private String impressions;

    // what the model told the learner about the whole attempt when they had it graded with AI, null otherwise
    @ExtendedAttribute
    @Transient
    private String aiSummary;

    public Test getTest() {
        return test;
    }

    public void setTest(Test test) {
        this.test = test;
    }

    public boolean isFinished() {
        return finished;
    }

    public void setFinished(boolean finished) {
        this.finished = finished;
    }

    public Integer getScore() {
        return score;
    }

    public void setScore(Integer score) {
        this.score = score;
    }

    public Integer getMaxScore() {
        return maxScore;
    }

    public void setMaxScore(Integer maxScore) {
        this.maxScore = maxScore;
    }

    /**
     * @return the number of questions of the test when the answers were judged; null before (and for attempts judged
     * before it was kept)
     */
    public Integer getQuestionCount() {
        return questionCount;
    }

    public void setQuestionCount(Integer questionCount) {
        this.questionCount = questionCount;
    }

    /** @return the answers judged right, null like {@link #getQuestionCount()} */
    public Integer getCorrectCount() {
        return correctCount;
    }

    public void setCorrectCount(Integer correctCount) {
        this.correctCount = correctCount;
    }

    /** @return the answers judged partly right, null like {@link #getQuestionCount()} */
    public Integer getPartialCount() {
        return partialCount;
    }

    public void setPartialCount(Integer partialCount) {
        this.partialCount = partialCount;
    }

    /**
     * @return the level a judged grade test shows ({@code GradeTestService.apply} keeps it); null for other tests and
     * before
     */
    public CEFR getLevel() {
        return level;
    }

    public void setLevel(CEFR level) {
        this.level = level;
    }

    /**
     * @return the impressions the model wrote when it evaluated a grade test: the level the answers show, the
     * learner's strong and weak points, what to practise; null when there are none
     */
    public String getImpressions() {
        return impressions;
    }

    public void setImpressions(String impressions) {
        this.impressions = impressions;
    }

    public String getAiSummary() {
        return aiSummary;
    }

    public void setAiSummary(String aiSummary) {
        this.aiSummary = aiSummary;
    }

    /** Whether the learner had the attempt graded with AI (every answer reviewed by the model). */
    public boolean isAiGraded() {
        return aiSummary != null;
    }
}
