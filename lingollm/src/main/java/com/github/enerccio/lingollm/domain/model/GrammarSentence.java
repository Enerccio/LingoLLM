package com.github.enerccio.lingollm.domain.model;

import org.apache.commons.lang3.StringUtils;

/**
 * An example sentence of a grammar point: the sentence, the part of it that is the grammar point ({@code target}, a
 * part of the sentence as it is written there) and its English translation. A grammar review blanks the target.
 */
public record GrammarSentence(String sentence, String target, String translation) {

    /** Whether the target is a non-blank part of the sentence. */
    public boolean isValid() {
        return StringUtils.isNotBlank(sentence) && StringUtils.isNotBlank(target) && sentence.contains(target);
    }

    /**
     * Whether a typed answer is the target: compared without case, Unicode width forms (NFKC), surrounding spaces and
     * punctuation, with runs of spaces as one.
     */
    public boolean matches(String answer) {
        return answer != null && normalize(answer).equals(normalize(target));
    }

    static String normalize(String text) {
        String normalized = java.text.Normalizer.normalize(StringUtils.defaultString(text), java.text.Normalizer.Form.NFKC)
                .toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+", " ").trim();
        return normalized.replaceAll("^[\\p{Punct}\\p{IsPunctuation}\\s]+|[\\p{Punct}\\p{IsPunctuation}\\s]+$", "");
    }

    /** The text before the target. */
    public String before() {
        int index = sentence.indexOf(target);
        return index < 0 ? sentence : sentence.substring(0, index);
    }

    /** The text after the target. */
    public String after() {
        int index = sentence.indexOf(target);
        return index < 0 ? "" : sentence.substring(index + target.length());
    }
}
