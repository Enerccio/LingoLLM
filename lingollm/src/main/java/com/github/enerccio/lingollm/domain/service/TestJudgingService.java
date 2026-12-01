package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionResult;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;

import java.util.List;

/**
 * Judges the answers of an attempt at a test. The server judges what it can compare with the stored correct answers
 * ({@code TestQuestionHandler.judge}: the choices, the word order); the answers it can't (what the learner wrote) are
 * judged by the model in one request, each against the question's answer key, with a short feedback. A question the
 * learner did not answer, or answered with "I don't know", is wrong. The verdicts are saved on the answers
 * ({@code verdict}, {@code gradedBy}, {@code feedback}; a question never answered gets an answer record), the score on the
 * attempt (2 points a right answer, 1 a partly right one).
 * <p>
 * A grade test goes to the model whole, in one request: it judges the written answers, may accept a wrong answer of a
 * question with other correct answers (a word order), explains every question (the explanation is the feedback of
 * every answer) and writes the impressions of the learner ({@code TestResult.impressions}). It always needs the model.
 */
public interface TestJudgingService {

    /** One question of the attempt with its answer (saved) and its verdict. */
    record JudgedQuestion(TestQuestion question, TestQuestionResult answer, TestVerdict verdict) {
    }

    /**
     * @return whether the attempt has answers only the model can judge, so {@link #judge} needs an AI
     */
    boolean needsModel(TestResult result) throws Exception;

    /**
     * Judges the attempt. Without answers for the model the callback gets the verdicts before this returns; else the
     * model is asked (asked again when the answer is not what was asked, up to three times) and the callback is called
     * later, on another thread.
     *
     * @param ai the model that judges, may be null when {@link #needsModel} is false
     * @return cancels the request of the model
     */
    CancellationToken judge(Language language, TestResult result, AI ai, JudgeCallback callback) throws Exception;

    /**
     * Judges the attempt with the model, as the learner asks (<i>Grade with AI</i>): every question goes to the model,
     * which judges the written answers, keeps the server's verdicts (a word order it finds correct too is right) and
     * explains every question ({@code feedback}), and writes a summary ({@code TestResult.aiSummary}). A grade test is
     * evaluated as {@link #judge} does it. The callback is called later, on another thread.
     *
     * @param ai the model, required
     * @return cancels the request of the model
     */
    CancellationToken judgeWithModel(Language language, TestResult result, AI ai, JudgeCallback callback) throws Exception;

    interface JudgeCallback {

        /** Every question is judged and the verdicts saved, in the order of the questions. */
        void onJudged(List<JudgedQuestion> judged) throws Exception;

        /** The answers could not be judged; nothing was saved. */
        void onError(Throwable error) throws Exception;

        /** The request of the model was cancelled; nothing was saved. */
        default void onCancel() throws Exception {
        }
    }
}
