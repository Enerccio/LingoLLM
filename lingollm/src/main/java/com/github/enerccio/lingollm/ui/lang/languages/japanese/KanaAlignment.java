package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/**
 * Lines a Japanese text up with its reading, the text again with every kanji replaced by kana, and gives the furigana of
 * every run of kanji. Everything that is not a kanji is an anchor that must be in the reading too: 私は学校へ行きます /
 * わたしはがっこうへいきます is 私 = わたし, 学校 = がっこう, 行 = い. So the model only writes the text in kana, it does
 * not pick words or count characters.
 * <p>
 * An anchor matches the same character in hiragana or katakana, in full or half width, and the particles は, へ and を
 * match わ, え and お. White space does not count on either side. A run of kanji reads as kana only. When the reading
 * fits in more than one way (a kana after a run that its reading has too), the one whose runs read closest to two kana
 * a kanji, with the fewest particles matched by their sound, wins.
 */
public final class KanaAlignment {

    /** The furigana of a run of kanji: {@code [start, end)} of the text and its reading. */
    public record Reading(int start, int end, String kana) {
    }

    /** The reading does not fit the text; the message says where, for the model. */
    public static final class MismatchException extends Exception {
        public MismatchException(String message) {
            super(message);
        }
    }

    private static final int NONE = Integer.MAX_VALUE;
    /** What a particle written as it sounds costs, more than a run of kanji read a few kana off. */
    private static final int SOUNDS_LIKE = 4;

    private KanaAlignment() {
    }

    /**
     * @param text       the text with kanji
     * @param reading    the text in kana
     * @param wholeWords words that get one furigana over all of them (from their first to their last kanji, see
     *                   {@link Furigana#kanjiCore}), even with kana between their kanji (食べ物)
     * @return the furigana of the runs of kanji, in the order of the text
     */
    public static List<Reading> align(String text, String reading, Collection<String> wholeWords) throws MismatchException {
        List<int[]> segments = segments(text, wholeWords);
        StringBuilder kana = new StringBuilder();
        reading.codePoints().filter(c -> !Character.isWhitespace(c)).forEach(kana::appendCodePoint);
        String r = kana.toString();
        int n = segments.size();
        int m = r.length();

        // cost[i][j]: the least cost of reading the segments from i on with the reading from j on, NONE when it does not fit
        int[][] cost = new int[n + 1][m + 1];
        for (int[] row : cost) {
            Arrays.fill(row, NONE);
        }
        cost[n][m] = 0;
        for (int i = n - 1; i >= 0; i--) {
            int[] segment = segments.get(i);
            for (int j = m; j >= 0; j--) {
                if (segment[2] == 0) {
                    int match = j < m ? match(text.charAt(segment[0]), r.charAt(j)) : NONE;
                    if (match != NONE && cost[i + 1][j + 1] != NONE) {
                        cost[i][j] = cost[i + 1][j + 1] + match;
                    }
                    continue;
                }
                int kanji = segment[1] - segment[0];
                int best = NONE;
                for (int k = j + 1; k <= m && isKana(r.charAt(k - 1)); k++) {
                    if (cost[i + 1][k] != NONE) {
                        best = Math.min(best, cost[i + 1][k] + Math.abs(k - j - 2 * kanji));
                    }
                }
                cost[i][j] = best;
            }
        }
        if (cost[0][0] == NONE) {
            throw new MismatchException(mismatch(text, r, segments));
        }

        List<Reading> readings = new ArrayList<>();
        int j = 0;
        for (int i = 0; i < n; i++) {
            int[] segment = segments.get(i);
            if (segment[2] == 0) {
                j++;
                continue;
            }
            int kanji = segment[1] - segment[0];
            int k = j + 1;
            while (cost[i + 1][k] == NONE || cost[i + 1][k] + Math.abs(k - j - 2 * kanji) != cost[i][j]) {
                k++;
            }
            readings.add(new Reading(segment[0], segment[1], r.substring(j, k)));
            j = k;
        }
        return readings;
    }

    /** {@code [start, end, 1 for a run of kanji / 0 for one other character]}, white space left out. */
    private static List<int[]> segments(String text, Collection<String> wholeWords) {
        boolean[] whole = new boolean[text.length() + 1];
        for (String word : wholeWords) {
            String core = Furigana.kanjiCore(word);
            if (core.length() < 2 || !isKanji(core.charAt(0))) {
                continue;
            }
            for (int at = text.indexOf(core); at >= 0; at = text.indexOf(core, at + 1)) {
                Arrays.fill(whole, at + 1, at + core.length(), true);
            }
        }
        List<int[]> segments = new ArrayList<>();
        for (int i = 0; i < text.length(); ) {
            char c = text.charAt(i);
            if (isKanji(c)) {
                int end = i + 1;
                while (end < text.length() && (isKanji(text.charAt(end)) || whole[end] || isRepeat(text.charAt(end)))) {
                    end++;
                }
                segments.add(new int[]{i, end, 1});
                i = end;
            } else {
                if (!Character.isWhitespace(c)) {
                    segments.add(new int[]{i, i + 1, 0});
                }
                i++;
            }
        }
        return segments;
    }

    /** Where the reading stops fitting: after the longest start of the text that it reads. */
    private static String mismatch(String text, String reading, List<int[]> segments) {
        int n = segments.size();
        int m = reading.length();
        boolean[][] reached = new boolean[n + 1][m + 1];
        reached[0][0] = true;
        int furthest = 0;
        for (int i = 0; i < n; i++) {
            int[] segment = segments.get(i);
            for (int j = 0; j <= m; j++) {
                if (!reached[i][j]) {
                    continue;
                }
                furthest = i;
                if (segment[2] == 0) {
                    if (j < m && match(text.charAt(segment[0]), reading.charAt(j)) != NONE) {
                        reached[i + 1][j + 1] = true;
                    }
                } else {
                    for (int k = j + 1; k <= m && isKana(reading.charAt(k - 1)); k++) {
                        reached[i + 1][k] = true;
                    }
                }
            }
        }
        for (int j = 0; j <= m; j++) {
            furthest = reached[n][j] ? n : furthest;
        }
        if (furthest == n) {
            return "the reading is longer than the text, it must be the text with only its kanji replaced by hiragana";
        }
        int stuck = 0;
        for (int j = 0; j <= m; j++) {
            stuck = reached[furthest][j] ? j : stuck;
        }
        int at = segments.get(furthest)[0];
        String before = text.substring(Math.max(0, at - 8), at);
        String after = text.substring(at, Math.min(text.length(), at + 8));
        String written = reading.substring(Math.max(0, stuck - 6), Math.min(m, stuck + 8));
        return "the reading does not fit the text " + (before.isEmpty() ? "at its start" : "after \"" + before + "\"")
                + " (at \"" + after + "\", the reading has \"" + written + "\" there): write the text again character for"
                + " character and replace only the kanji with hiragana";
    }

    /**
     * The cost of a character of the text read as a character of the reading: 0 for the same character, more for a
     * particle written as it sounds (so 審査を行う / しんさをおこなう is not 審査 = しんさを, を = お), NONE for another one.
     */
    private static int match(char text, char reading) {
        char a = fold(text);
        char b = fold(reading);
        if (a == b) {
            return 0;
        }
        return a == 'は' && b == 'わ' || a == 'へ' && b == 'え' || a == 'を' && b == 'お' ? SOUNDS_LIKE : NONE;
    }

    /** Hiragana for katakana, the full width form of a character. */
    private static char fold(char c) {
        String normalized = Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFKC);
        char folded = normalized.length() == 1 ? normalized.charAt(0) : c;
        if (folded >= 'ァ' && folded <= 'ヶ') {
            folded = (char) (folded - 0x60);
        }
        return folded;
    }

    private static boolean isKanji(char c) {
        return Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN && c != '々' && c != '〆' || c == '〆';
    }

    /** 々 repeats the kanji before it (時々), ヶ in 三ヶ月: part of the run. */
    private static boolean isRepeat(char c) {
        return c == '々' || c == 'ヶ' || c == 'ヵ';
    }

    private static boolean isKana(char c) {
        Character.UnicodeScript script = Character.UnicodeScript.of(c);
        return script == Character.UnicodeScript.HIRAGANA || script == Character.UnicodeScript.KATAKANA || c == 'ー';
    }
}
