package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;

import java.util.ArrayList;
import java.util.List;

/**
 * The kana a learner practises: the 46 basic hiragana and katakana (gojūon order) and the 25 with dakuten and
 * handakuten, each with its Hepburn romanization. The combined kana (きゃ) are written with these and are not listed.
 */
public final class Kana {

    /** One kana and its romanization. */
    public record KanaDef(String kana, String romaji) {
    }

    // hiragana and romaji in pairs; katakana are the same code points shifted by KATAKANA_OFFSET
    private static final String[] HIRAGANA = {
            "あ", "a", "い", "i", "う", "u", "え", "e", "お", "o",
            "か", "ka", "き", "ki", "く", "ku", "け", "ke", "こ", "ko",
            "さ", "sa", "し", "shi", "す", "su", "せ", "se", "そ", "so",
            "た", "ta", "ち", "chi", "つ", "tsu", "て", "te", "と", "to",
            "な", "na", "に", "ni", "ぬ", "nu", "ね", "ne", "の", "no",
            "は", "ha", "ひ", "hi", "ふ", "fu", "へ", "he", "ほ", "ho",
            "ま", "ma", "み", "mi", "む", "mu", "め", "me", "も", "mo",
            "や", "ya", "ゆ", "yu", "よ", "yo",
            "ら", "ra", "り", "ri", "る", "ru", "れ", "re", "ろ", "ro",
            "わ", "wa", "を", "wo",
            "ん", "n",
            "が", "ga", "ぎ", "gi", "ぐ", "gu", "げ", "ge", "ご", "go",
            "ざ", "za", "じ", "ji", "ず", "zu", "ぜ", "ze", "ぞ", "zo",
            "だ", "da", "ぢ", "ji", "づ", "zu", "で", "de", "ど", "do",
            "ば", "ba", "び", "bi", "ぶ", "bu", "べ", "be", "ぼ", "bo",
            "ぱ", "pa", "ぴ", "pi", "ぷ", "pu", "ぺ", "pe", "ぽ", "po",
    };

    private static final int KATAKANA_OFFSET = 'ア' - 'あ';

    private static final List<KanaDef> HIRAGANA_DEFS = defs(0);
    private static final List<KanaDef> KATAKANA_DEFS = defs(KATAKANA_OFFSET);

    private Kana() {
    }

    private static List<KanaDef> defs(int offset) {
        List<KanaDef> defs = new ArrayList<>();
        for (int i = 0; i < HIRAGANA.length; i += 2) {
            defs.add(new KanaDef(String.valueOf((char) (HIRAGANA[i].charAt(0) + offset)), HIRAGANA[i + 1]));
        }
        return List.copyOf(defs);
    }

    /** The kana of the script, {@link GlyphScript#HIRAGANA} or {@link GlyphScript#KATAKANA}. */
    public static List<KanaDef> of(GlyphScript script) {
        return switch (script) {
            case HIRAGANA -> HIRAGANA_DEFS;
            case KATAKANA -> KATAKANA_DEFS;
            default -> throw new IllegalArgumentException("Not a kana script: " + script);
        };
    }

    /** The glyph of the kana as the static data has it (not stored), its reading is the romanization. */
    public static Glyph glyph(GlyphScript script, KanaDef def) {
        Glyph glyph = new Glyph();
        glyph.setScript(script);
        glyph.setName(def.kana());
        glyph.setReading(def.romaji());
        return glyph;
    }

    /** The text with its katakana turned into hiragana (ー and other characters stay), null for null. */
    public static String toHiragana(String text) {
        if (text == null) {
            return null;
        }
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            out.append(c >= 'ァ' && c <= 'ヶ' ? (char) (c - 0x60) : c);
        }
        return out.toString();
    }

    /** The text with its hiragana turned into katakana (other characters stay), null for null. */
    public static String toKatakana(String text) {
        if (text == null) {
            return null;
        }
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            out.append(c >= 'ぁ' && c <= 'ゖ' ? (char) (c + 0x60) : c);
        }
        return out.toString();
    }
}
