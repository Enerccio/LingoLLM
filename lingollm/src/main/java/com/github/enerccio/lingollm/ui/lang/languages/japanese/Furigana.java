package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.ui.components.LanguageStringComponent.AnnotationConcealer;
import com.github.enerccio.lingollm.ui.components.LanguageStringComponent.AnnotationFilter;
import com.github.enerccio.lingollm.ui.lang.languages.common.LanguageString;
import com.github.enerccio.lingollm.ui.lang.languages.common.LanguageStringBuilder;
import com.github.enerccio.lingollm.ui.lang.languages.common.LanguageStringMetadata;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Furigana, the reading of a part of a Japanese {@link LanguageString}: the metadata of the type {@link #TYPE} covers
 * the text (usually kanji) and its value is the reading, kana as a rule. The reading is not checked: a model may
 * answer with anything (latin letters, ...) and that is better kept than lost.
 */
public final class Furigana {

    public static final String TYPE = "furigana";

    private Furigana() {
    }

    /**
     * Adds furigana over {@code [start, end)} of the text of the builder.
     *
     * @throws IllegalArgumentException when the part is not inside the text or there is no reading
     */
    public static LanguageStringBuilder annotate(LanguageStringBuilder builder, int start, int end, String kana) {
        return builder.annotate(TYPE, start, end, kana);
    }

    /**
     * Appends text with its furigana.
     *
     * @throws IllegalArgumentException when the text is empty or there is no reading
     */
    public static LanguageStringBuilder append(LanguageStringBuilder builder, String text, String kana) {
        return builder.append(text, TYPE, kana);
    }

    /**
     * @return the furigana of the string ordered by their position
     */
    public static List<LanguageStringMetadata> of(LanguageString string) {
        return string.getMetadata(TYPE).stream()
                .sorted(Comparator.comparingInt(LanguageStringMetadata::getStart).thenComparingInt(LanguageStringMetadata::getEnd))
                .toList();
    }

    /**
     * A filter for {@code LanguageStringComponent} that hides the furigana over the text that contains the kanji (the kanji of the word, see {@link #kanjiCore}), so the
     * learner has to know its reading. A furigana entry covers a word (a run of kanji) as a whole, so the reading of
     * all of the word is hidden. Other annotations are shown.
     */
    public static AnnotationFilter hideOver(String kanji) {
        String core = kanjiCore(kanji);
        return (coveredText, metadata) -> !TYPE.equals(metadata.getType()) || core.isEmpty() || !coveredText.contains(core);
    }

    /**
     * A concealer for {@code LanguageStringComponent} that covers the furigana over text whose kanji are all burned
     * (the learner knows them): the furigana is shown only on a click. Text without kanji is not covered.
     *
     * @param burned the burned kanji
     */
    public static AnnotationConcealer concealBurned(Set<String> burned) {
        return (coveredText, metadata) -> TYPE.equals(metadata.getType()) && allKanjiIn(coveredText, burned);
    }

    private static boolean allKanjiIn(String text, Set<String> kanji) {
        boolean any = false;
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            if (Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.HAN) {
                if (!kanji.contains(Character.toString(codePoint))) {
                    return false;
                }
                any = true;
            }
            i += Character.charCount(codePoint);
        }
        return any;
    }

    /** How far back a word with kanji before a reading in brackets may reach (kanji and okurigana). */
    private static final int MAX_WORD = 10;

    /**
     * Turns the readings a model writes in brackets after a word, {@code 普段（ふだん）} or {@code 起（お）きる}, into
     * furigana: HTML {@code <ruby>} for a {@code Markdown} component, which keeps these tags. The reading covers the
     * word from a kanji up to the bracket, as long as it fits the word: its kana must be in the reading at their places
     * ({@code 食べ物（たべもの）} gets たべ... over 食 and もの over 物, the べ stays in the text). The longest such word
     * wins. Brackets with anything else than kana, brackets after no kanji and code ({@code `...`}) stay as they are.
     *
     * @return the text with ruby, null for null
     */
    public static String bracketsToRuby(String text) {
        if (text == null || text.indexOf('（') < 0 && text.indexOf('(') < 0) {
            return text;
        }
        StringBuilder out = new StringBuilder(text.length() + 64);
        String[] parts = text.split("`", -1);
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                out.append('`');
            }
            // the odd parts are between backticks: code
            out.append(i % 2 == 0 ? rubyOf(parts[i]) : parts[i]);
        }
        return out.toString();
    }

    private static String rubyOf(String text) {
        StringBuilder out = new StringBuilder(text.length() + 64);
        walk(text, new Sink() {
            @Override
            public void text(String plain) {
                out.append(plain);
            }

            @Override
            public void piece(String run, String reading) {
                if (reading == null) {
                    out.append(run);
                } else {
                    out.append("<ruby>").append(run).append("<rp>（</rp><rt>").append(reading)
                            .append("</rt><rp>）</rp></ruby>");
                }
            }
        });
        return out.toString();
    }

    /**
     * Takes the text apart: the plain text between the readings, and the words with a reading in brackets as pieces
     * (a run of kanji with its kana, or the kana between the runs with none).
     */
    private interface Sink {

        void text(String plain);

        /** @param reading the kana over {@code run}, null for a run of kana that has none */
        void piece(String run, String reading);
    }

    private static void walk(String text, Sink sink) {
        int copied = 0;
        int i = 0;
        while (i < text.length()) {
            char open = text.charAt(i);
            char close = open == '（' ? '）' : open == '(' ? ')' : 0;
            int end = close == 0 ? -1 : text.indexOf(close, i + 1);
            if (end < 0) {
                i++;
                continue;
            }
            String reading = text.substring(i + 1, end);
            Ruby ruby = isKana(reading) ? ruby(text, copied, i, reading) : null;
            if (ruby == null) {
                i++;
                continue;
            }
            sink.text(text.substring(copied, ruby.start()));
            ruby.pieces().forEach(piece -> sink.piece(piece.run(), piece.reading()));
            i = end + 1;
            copied = i;
        }
        sink.text(text.substring(copied));
    }

    /** A word with its furigana: where the word starts in the text and its pieces. */
    private record Ruby(int start, List<Piece> pieces) {
    }

    /** A run of the word: kanji with their reading, or kana (no reading). */
    private record Piece(String run, String reading) {
    }

    /**
     * The ruby of the word that ends at {@code bracket} and starts no earlier than {@code from}, null when no word
     * fits the reading.
     */
    private static Ruby ruby(String text, int from, int bracket, String reading) {
        int limit = Math.max(from, bracket - MAX_WORD);
        int start = bracket;
        while (start > limit && isWordChar(text.charAt(start - 1))) {
            start--;
        }
        String normalized = Kana.toHiragana(reading);
        // the longest word first: from the first kanji that starts a run of kanji
        for (int s = start; s < bracket; s++) {
            if (!isKanji(text.charAt(s)) || s > start && isKanji(text.charAt(s - 1))) {
                continue;
            }
            List<Piece> pieces = fit(text.substring(s, bracket), reading, normalized);
            if (pieces != null) {
                return new Ruby(s, pieces);
            }
        }
        return null;
    }

    /** The word as pieces with the reading split over its runs of kanji, null when the reading does not fit it. */
    private static List<Piece> fit(String word, String reading, String normalized) {
        List<String> runs = new ArrayList<>();
        StringBuilder regex = new StringBuilder();
        int i = 0;
        while (i < word.length()) {
            int j = i;
            boolean kanji = isKanji(word.charAt(i));
            while (j < word.length() && isKanji(word.charAt(j)) == kanji) {
                j++;
            }
            String run = word.substring(i, j);
            runs.add(run);
            regex.append(kanji ? "(.+?)" : "(" + Pattern.quote(Kana.toHiragana(run)) + ")");
            i = j;
        }
        Matcher matcher = Pattern.compile(regex.toString()).matcher(normalized);
        if (!matcher.matches()) {
            return null;
        }
        List<Piece> pieces = new ArrayList<>();
        for (int r = 0; r < runs.size(); r++) {
            String run = runs.get(r);
            pieces.add(new Piece(run, isKanji(run.charAt(0)) ? reading.substring(matcher.start(r + 1),
                    matcher.end(r + 1)) : null));
        }
        return pieces;
    }

    /**
     * The text a model wrote with the readings in brackets ({@code 食べ物（たべもの）}, see {@link #bracketsToRuby}) as a
     * {@link LanguageString}: the text without the brackets, with the furigana over each run of kanji. A
     * {@code LanguageStringComponent} then covers the furigana of the kanji the learner has burned (a click shows it).
     * Brackets that are not a reading stay in the text.
     *
     * @return the string, an empty one for null
     */
    public static LanguageString fromBrackets(String text) {
        LanguageStringBuilder builder = LanguageString.builder();
        if (text == null) {
            return builder.build();
        }
        walk(text, new Sink() {
            @Override
            public void text(String plain) {
                if (!plain.isEmpty()) {
                    builder.append(plain);
                }
            }

            @Override
            public void piece(String run, String reading) {
                if (reading == null) {
                    builder.append(run);
                } else {
                    append(builder, run, reading);
                }
            }
        });
        return builder.build();
    }

    /** The text of {@link #fromBrackets} without the readings: what a learner types, or a model compares. */
    public static String withoutReadings(String text) {
        return text == null ? null : fromBrackets(text).getRawString();
    }

    private static boolean isKana(String text) {
        if (text.isEmpty()) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!(c >= 'ぁ' && c <= 'ゖ' || c >= 'ァ' && c <= 'ヺ' || c == 'ー')) {
                return false;
            }
        }
        return true;
    }

    private static boolean isKanji(char c) {
        return Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN;
    }

    private static boolean isWordChar(char c) {
        return isKanji(c) || c >= 'ぁ' && c <= 'ゖ' || c >= 'ァ' && c <= 'ヺ' || c == 'ー';
    }

    /**
     * The word from its first to its last kanji (the furigana does not cover the kana around it, 食べる has it over 食).
     * The word itself when it has no kanji, empty for null.
     */
    public static String kanjiCore(String word) {
        if (word == null) {
            return "";
        }
        int first = -1;
        int last = -1;
        for (int i = 0; i < word.length(); i++) {
            if (Character.UnicodeScript.of(word.charAt(i)) == Character.UnicodeScript.HAN) {
                first = first < 0 ? i : first;
                last = i;
            }
        }
        return first < 0 ? word : word.substring(first, last + 1);
    }
}
