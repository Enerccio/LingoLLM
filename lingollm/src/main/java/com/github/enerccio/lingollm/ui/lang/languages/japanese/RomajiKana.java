package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Romaji to kana as WaniKani and Bunpro do it while the learner types: lower case to hiragana, while a word from a
 * capital on ({@code Tokyo}, {@code TV}, {@code OK}) stays Latin; a doubled consonant to a small っ, {@code nn} or {@code n'} (or {@code n} before a consonant) to ん, {@code -} to ー
 * and {@code .} {@code ,} to 。 、. The table is the same in the browser ({@code kana-input.js} gets it from
 * {@link #tableJson()}), so the server checks typed answers the same way.
 */
public final class RomajiKana {

    private static final int MAX_KEY = 4;
    private static final Map<String, String> TABLE = table();

    private RomajiKana() {
    }

    private static Map<String, String> table() {
        Map<String, String> table = new LinkedHashMap<>();
        String[] pairs = {
                "a", "あ", "i", "い", "u", "う", "e", "え", "o", "お",
                "ka", "か", "ki", "き", "ku", "く", "ke", "け", "ko", "こ",
                "sa", "さ", "si", "し", "shi", "し", "su", "す", "se", "せ", "so", "そ",
                "ta", "た", "ti", "ち", "chi", "ち", "tu", "つ", "tsu", "つ", "te", "て", "to", "と",
                "na", "な", "ni", "に", "nu", "ぬ", "ne", "ね", "no", "の",
                "ha", "は", "hi", "ひ", "hu", "ふ", "fu", "ふ", "he", "へ", "ho", "ほ",
                "ma", "ま", "mi", "み", "mu", "む", "me", "め", "mo", "も",
                "ya", "や", "yu", "ゆ", "yo", "よ",
                "ra", "ら", "ri", "り", "ru", "る", "re", "れ", "ro", "ろ",
                "la", "ら", "li", "り", "lu", "る", "le", "れ", "lo", "ろ",
                "wa", "わ", "wi", "うぃ", "we", "うぇ", "wo", "を",
                "ga", "が", "gi", "ぎ", "gu", "ぐ", "ge", "げ", "go", "ご",
                "za", "ざ", "zi", "じ", "ji", "じ", "zu", "ず", "ze", "ぜ", "zo", "ぞ",
                "da", "だ", "di", "ぢ", "du", "づ", "de", "で", "do", "ど",
                "ba", "ば", "bi", "び", "bu", "ぶ", "be", "べ", "bo", "ぼ",
                "pa", "ぱ", "pi", "ぴ", "pu", "ぷ", "pe", "ぺ", "po", "ぽ",
                "va", "ゔぁ", "vi", "ゔぃ", "vu", "ゔ", "ve", "ゔぇ", "vo", "ゔぉ",
                "fa", "ふぁ", "fi", "ふぃ", "fe", "ふぇ", "fo", "ふぉ",
                "ja", "じゃ", "ju", "じゅ", "je", "じぇ", "jo", "じょ",
                "sha", "しゃ", "shu", "しゅ", "she", "しぇ", "sho", "しょ",
                "cha", "ちゃ", "chu", "ちゅ", "che", "ちぇ", "cho", "ちょ",
                "tsa", "つぁ", "thi", "てぃ", "dhi", "でぃ",
                "xa", "ぁ", "xi", "ぃ", "xu", "ぅ", "xe", "ぇ", "xo", "ぉ",
                "xya", "ゃ", "xyu", "ゅ", "xyo", "ょ", "lya", "ゃ", "lyu", "ゅ", "lyo", "ょ",
                "xtu", "っ", "ltu", "っ", "xtsu", "っ", "ltsu", "っ", "xwa", "ゎ",
                "-", "ー", ".", "。", ",", "、", "?", "？", "!", "！",
        };
        for (int i = 0; i < pairs.length; i += 2) {
            table.put(pairs[i], pairs[i + 1]);
        }
        // the y-combinations: ki + ya = きゃ and so on
        String[][] rows = {{"k", "き"}, {"s", "し"}, {"t", "ち"}, {"c", "ち"}, {"n", "に"}, {"h", "ひ"}, {"m", "み"},
                {"r", "り"}, {"g", "ぎ"}, {"z", "じ"}, {"j", "じ"}, {"d", "ぢ"}, {"b", "び"}, {"p", "ぴ"}};
        String[][] smalls = {{"a", "ゃ"}, {"u", "ゅ"}, {"o", "ょ"}};
        for (String[] row : rows) {
            for (String[] small : smalls) {
                table.putIfAbsent(row[0] + "y" + small[0], row[1] + small[1]);
            }
        }
        return table;
    }

    /** The table for the browser: romaji (lower case) to hiragana. */
    public static JsonObject tableJson() {
        JsonObject json = new JsonObject();
        TABLE.forEach(json::addProperty);
        return json;
    }

    private static boolean isVowel(char c) {
        return "aiueo".indexOf(c) >= 0;
    }

    private static boolean isLetter(char c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z';
    }

    /**
     * The end of the Latin text that starts with a capital at {@code i} (the capital and the letters and {@code '} after
     * it), {@code -1} when the character at {@code i} is not a capital.
     */
    private static int capitalWordEnd(String text, int i) {
        char c = text.charAt(i);
        if (c < 'A' || c > 'Z') {
            return -1;
        }
        int end = i + 1;
        while (end < text.length() && (isLetter(text.charAt(end)) || text.charAt(end) == '\'')) {
            end++;
        }
        return end;
    }

    /**
     * Converts the romaji of the text to kana; what is not romaji stays, and so does the rest of a word from a capital
     * on ({@code Tokyo}, {@code TV}, {@code deVTES} is で and {@code VTES}), with the {@code -}, {@code .} or {@code ,}
     * right after it.
     *
     * @param typing while typing: a romaji at the end that may still grow (a lone {@code n}, {@code nn}, a consonant)
     *               stays as it is
     */
    public static String toKana(String text, boolean typing) {
        if (text == null) {
            return null;
        }
        StringBuilder out = new StringBuilder(text.length());
        int i = 0;
        int length = text.length();
        while (i < length) {
            char c = text.charAt(i);
            int capitalEnd = capitalWordEnd(text, i);
            if (capitalEnd >= 0) {
                out.append(text, i, capitalEnd);
                i = capitalEnd;
                continue;
            }
            if (!isLetter(c) && out.length() > 0 && isLetter(out.charAt(out.length() - 1))) {
                // punctuation after a word that stayed Latin stays too
                out.append(c);
                i++;
                continue;
            }
            char next = i + 1 < length ? text.charAt(i + 1) : 0;
            if (c == 'n' && !isVowel(next) && next != 'y') {
                if (next == '\'') {
                    out.append('ん');
                    i += 2;
                } else if (next == 'n') {
                    char after = i + 2 < length ? text.charAt(i + 2) : 0;
                    if (after == 0 && typing) {
                        out.append(text, i, length);
                        break;
                    }
                    out.append('ん');
                    // before a vowel or y the second n starts the next syllable (konnichiha)
                    i += isVowel(after) || after == 'y' ? 1 : 2;
                } else if (next == 0) {
                    out.append(typing ? "n" : "ん");
                    i++;
                } else {
                    out.append('ん');
                    i++;
                }
                continue;
            }
            char third = i + 2 < length ? text.charAt(i + 2) : 0;
            boolean tch = c == 't' && next == 'c' && third == 'h';
            if (tch || c >= 'a' && c <= 'z' && !isVowel(c) && c == next) {
                out.append('っ');
                i++;
                continue;
            }
            String match = null;
            int matched = 0;
            for (int size = Math.min(MAX_KEY, length - i); size > 0; size--) {
                String kana = TABLE.get(text.substring(i, i + size));
                if (kana != null) {
                    match = kana;
                    matched = size;
                    break;
                }
            }
            if (match != null) {
                out.append(match);
                i += matched;
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }
}
