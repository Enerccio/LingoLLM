package com.github.enerccio.lingollm.domain.model;

import org.apache.commons.lang3.StringUtils;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * An example sentence of a grammar point, a fill-in-the-blank review of it as Bunpro has them.
 *
 * @param sentence    the sentence
 * @param target      what the learner fills in, copied from the sentence: the grammar with the word it changes
 *                    ({@code 作っています}); grammar split in the sentence has its parts in order separated by
 *                    {@value #PART_SEPARATOR} ({@code habe … geschrieben}, {@code weil … bin}) and is typed with a space
 *                    between the parts
 * @param translation the English translation; the words that translate the target are in {@code **bold**}
 * @param hint         the dictionary form of the word in the target that is not the grammar ({@code 作る}), shown in
 *                     brackets after the sentence so that only the grammar is tested; empty for none
 * @param reading      how the target is read where the writing doesn't say it (the hiragana of Japanese with kanji, the
 *                     parts separated as in the target), also accepted as the answer; empty for none
 * @param cue          a short label shown in the blank: what kind of grammar is missing or its nuance
 *                     ({@code particle}, {@code emphatic, advice}); empty for none
 * @param alternatives other answers that are right too, as the learner types them (parts separated as in the target)
 * @param nearMisses   answers that are good language but another grammar point: neither right nor wrong, the learner
 *                     is nudged towards the grammar point asked for and tries again
 */
public record GrammarSentence(String sentence, String target, String translation, String hint, String reading,
                              String cue, List<String> alternatives, List<NearMiss> nearMisses) {

    /**
     * An answer that is good language but another grammar point.
     *
     * @param answer as the learner types it
     * @param nudge  shown to the learner: what the grammar point asked for differs in, without giving it away
     */
    public record NearMiss(String answer, String nudge) {
    }

    public GrammarSentence {
        alternatives = alternatives == null ? List.of() : alternatives.stream()
                .filter(StringUtils::isNotBlank).map(String::trim).toList();
        nearMisses = nearMisses == null ? List.of() : nearMisses.stream()
                .filter(miss -> miss != null && StringUtils.isNotBlank(miss.answer())).toList();
    }

    /** Separates the parts of a target split in the sentence. */
    public static final String PART_SEPARATOR = "…";

    public GrammarSentence(String sentence, String target, String translation) {
        this(sentence, target, translation, null, null, null, List.of(), List.of());
    }

    /** A piece of the sentence: text, or a part of the target ({@code blank}). */
    public record Segment(String text, boolean blank) {
    }

    /** The parts of the target, in the order of the sentence. */
    public List<String> parts() {
        return split(target);
    }

    private static List<String> split(String value) {
        if (StringUtils.isBlank(value)) {
            return List.of();
        }
        return Arrays.stream(value.replace("...", PART_SEPARATOR).split(PART_SEPARATOR))
                .map(String::trim)
                .filter(StringUtils::isNotEmpty)
                .toList();
    }

    /** Whether every part of the target is a non-blank part of the sentence, in order. */
    public boolean isValid() {
        return StringUtils.isNotBlank(sentence) && !parts().isEmpty() && segments() != null;
    }

    /**
     * The sentence cut at the parts of the target (each part found after the previous one), null when a part is not in
     * the sentence.
     */
    public List<Segment> segments() {
        if (StringUtils.isBlank(sentence)) {
            return null;
        }
        List<Segment> segments = new ArrayList<>();
        int from = 0;
        for (String part : parts()) {
            int index = sentence.indexOf(part, from);
            if (index < 0) {
                return null;
            }
            if (index > from) {
                segments.add(new Segment(sentence.substring(from, index), false));
            }
            segments.add(new Segment(part, true));
            from = index + part.length();
        }
        if (from < sentence.length()) {
            segments.add(new Segment(sentence.substring(from), false));
        }
        return segments;
    }

    /**
     * Whether a typed answer is the target, its reading or one of the alternatives: the parts separated by spaces, compared without case,
     * Unicode width forms (NFKC), surrounding punctuation and with runs of spaces as one; an answer without the spaces
     * between the parts counts too.
     */
    public boolean matches(String answer) {
        if (answer == null) {
            return false;
        }
        if (matchesParts(answer, parts()) || matchesParts(answer, split(reading))) {
            return true;
        }
        return alternatives.stream().anyMatch(alternative -> matchesParts(answer, split(alternative)));
    }

    /** @return the near miss the typed answer is, null when it is none (right answers are checked first) */
    public NearMiss nearMiss(String answer) {
        if (answer == null) {
            return null;
        }
        return nearMisses.stream().filter(miss -> matchesParts(answer, split(miss.answer()))).findFirst().orElse(null);
    }

    private static boolean matchesParts(String answer, List<String> parts) {
        if (parts.isEmpty()) {
            return false;
        }
        String expected = normalize(String.join(" ", parts));
        String typed = normalize(answer);
        return typed.equals(expected) || typed.replace(" ", "").equals(expected.replace(" ", ""));
    }

    static String normalize(String text) {
        String normalized = Normalizer.normalize(StringUtils.defaultString(text), Normalizer.Form.NFKC)
                .replace(PART_SEPARATOR, " ").toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        return normalized.replaceAll("^[\\p{Punct}\\p{IsPunctuation}\\s]+|[\\p{Punct}\\p{IsPunctuation}\\s]+$", "");
    }

    /** The answer as it is typed: the parts separated by a space. */
    public String answer() {
        return String.join(" ", parts());
    }

    /** The text before the first part of the target. */
    public String before() {
        List<Segment> segments = segments();
        return segments == null || segments.getFirst().blank() ? (segments == null ? sentence : "")
                : segments.getFirst().text();
    }

    /** The text after the last part of the target. */
    public String after() {
        List<Segment> segments = segments();
        return segments == null || segments.getLast().blank() ? "" : segments.getLast().text();
    }

    /** The translation cut at its {@code **bold**} parts: the odd pieces are bold. */
    public List<String> translationPieces() {
        return boldPieces(translation);
    }

    /** A text cut at its {@code **bold**} parts: the odd pieces are bold. */
    public static List<String> boldPieces(String text) {
        List<String> pieces = new ArrayList<>(Arrays.asList(StringUtils.defaultString(text).split("\\*\\*", -1)));
        if (pieces.size() % 2 == 0) {
            // an unclosed ** is text
            String last = pieces.removeLast();
            pieces.set(pieces.size() - 1, pieces.getLast() + "**" + last);
        }
        return pieces;
    }

    /** The translation without the bold marks. */
    public String plainTranslation() {
        return String.join("", translationPieces());
    }
}
