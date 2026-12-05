package com.github.enerccio.lingollm.domain.model;

import com.github.enerccio.lingollm.domain.collections.TestVerdict;

/**
 * One sentence of a translation exercise ({@code Translation}): the English {@code sentence} the model wrote, a good
 * {@code sample} translation of it, the learner's {@code answer} (null while not answered) and, once the exercise is
 * graded, the {@code verdict}, a {@code correction} (the learner's answer made right, null when it was right) and an
 * {@code explanation} for the learner.
 */
public record TranslationSentence(String sentence, String sample, String answer, TestVerdict verdict,
                                  String correction, String explanation) {

    /** A sentence as the model wrote it: not answered, not graded. */
    public static TranslationSentence of(String sentence, String sample) {
        return new TranslationSentence(sentence, sample, null, null, null, null);
    }

    /** Whether the learner wrote something. */
    public boolean isAnswered() {
        return answer != null && !answer.isBlank();
    }

    /** The same sentence with the learner's answer (the grading of an old answer is dropped). */
    public TranslationSentence withAnswer(String newAnswer) {
        String trimmed = newAnswer == null || newAnswer.isBlank() ? null : newAnswer.strip();
        return new TranslationSentence(sentence, sample, trimmed, null, null, null);
    }

    /** The same sentence graded. */
    public TranslationSentence graded(TestVerdict newVerdict, String newCorrection, String newExplanation) {
        return new TranslationSentence(sentence, sample, answer, newVerdict, newCorrection, newExplanation);
    }
}
