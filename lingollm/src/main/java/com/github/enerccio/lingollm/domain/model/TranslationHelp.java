package com.github.enerccio.lingollm.domain.model;

/**
 * A help the learner asked for while translating a sentence of a translation exercise: the {@code part} of the English
 * sentence they selected, how the model says it in the language of the profile ({@code translation}) and a
 * {@code note} for the learner. The grading is told about every help, as the learner did not know that part.
 */
public record TranslationHelp(String part, String translation, String note) {
}
