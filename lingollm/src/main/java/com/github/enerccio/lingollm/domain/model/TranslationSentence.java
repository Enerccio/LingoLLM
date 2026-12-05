package com.github.enerccio.lingollm.domain.model;

import com.github.enerccio.lingollm.domain.collections.TestVerdict;

import java.util.ArrayList;
import java.util.List;

/**
 * One sentence of a translation exercise ({@code Translation}): the English {@code sentence} the model wrote, a good
 * {@code sample} translation of it, the learner's {@code answer} (null while not answered) and, once the exercise is
 * graded, the {@code verdict}, a {@code correction} (the learner's answer made right, null when it was right) and an
 * {@code explanation} for the learner. The {@code helps} are the parts of the sentence the learner asked the model to
 * translate (never null, empty for none): the grading is told about them.
 */
public record TranslationSentence(String sentence, String sample, String answer, TestVerdict verdict,
                                  String correction, String explanation, List<TranslationHelp> helps) {

    public TranslationSentence {
        helps = helps == null ? List.of() : List.copyOf(helps);
    }

    /** A sentence as the model wrote it: not answered, not graded, no help. */
    public static TranslationSentence of(String sentence, String sample) {
        return new TranslationSentence(sentence, sample, null, null, null, null, List.of());
    }

    /** Whether the learner asked for help with a part of the sentence. */
    public boolean isHelped() {
        return !helps.isEmpty();
    }

    /**
     * The same sentence with one more help; a help for the same part (ignoring the case) replaces the earlier one. The
     * grading of the answer stays: the help is about the English.
     */
    public TranslationSentence withHelp(TranslationHelp help) {
        List<TranslationHelp> all = new ArrayList<>();
        for (TranslationHelp old : helps) {
            if (!old.part().equalsIgnoreCase(help.part())) {
                all.add(old);
            }
        }
        all.add(help);
        return new TranslationSentence(sentence, sample, answer, verdict, correction, explanation, all);
    }

    /** Whether the learner wrote something. */
    public boolean isAnswered() {
        return answer != null && !answer.isBlank();
    }

    /** The same sentence with the learner's answer (the grading of an old answer is dropped). */
    public TranslationSentence withAnswer(String newAnswer) {
        String trimmed = newAnswer == null || newAnswer.isBlank() ? null : newAnswer.strip();
        return new TranslationSentence(sentence, sample, trimmed, null, null, null, helps);
    }

    /** The same sentence graded. */
    public TranslationSentence graded(TestVerdict newVerdict, String newCorrection, String newExplanation) {
        return new TranslationSentence(sentence, sample, answer, newVerdict, newCorrection, newExplanation, helps);
    }
}
