package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * A kanji as a {@link Glyph}: the default from the Jōyō list ({@link #of(KanjiDef)}) and the parts of the kanji kept in
 * {@link Glyph#getDetails()}: on readings ({@value #ON}, katakana), kun readings ({@value #KUN}, hiragana, {@code -}
 * before the okurigana), meanings ({@value #MEANINGS}) and words written with it ({@value #WORDS}). The
 * {@link Glyph#getReading() reading} of a kanji is its first on reading, or its first kun reading when it has none.
 */
public final class KanjiGlyph {

    public static final String ON = "on";
    public static final String KUN = "kun";
    public static final String MEANINGS = "meanings";
    public static final String WORDS = "words";

    private KanjiGlyph() {
    }

    /** The glyph of the kanji as the Jōyō list has it (not stored). */
    public static Glyph of(KanjiDef def) {
        Glyph glyph = new Glyph();
        glyph.setScript(GlyphScript.KANJI);
        glyph.setName(def.kanji());
        setOn(glyph, def.onReadings());
        setKun(glyph, def.kunReadings());
        setMeanings(glyph, def.meanings());
        setWords(glyph, List.of());
        glyph.setReading(defaultReading(def.onReadings(), def.kunReadings()));
        return glyph;
    }

    /** The reading a kanji gets from its readings: the first on reading, else the first kun reading, else null. */
    public static String defaultReading(List<String> on, List<String> kun) {
        if (!on.isEmpty()) {
            return on.getFirst();
        }
        return kun.isEmpty() ? null : kun.getFirst();
    }

    public static List<String> getOn(Glyph glyph) {
        return list(glyph, ON);
    }

    /** The on readings as the profile shows them: in hiragana when {@code hiragana}, else as stored (katakana). */
    public static List<String> getOn(Glyph glyph, boolean hiragana) {
        List<String> on = getOn(glyph);
        return hiragana ? on.stream().map(Kana::toHiragana).toList() : on;
    }

    /**
     * The reading of a kanji as the profile shows it: an on reading in hiragana when {@code hiragana} (the kun readings
     * are hiragana already), else as stored; other glyphs as stored (katakana stays katakana).
     */
    public static String shownReading(Glyph glyph, boolean hiragana) {
        return hiragana && glyph.getScript() == GlyphScript.KANJI ? Kana.toHiragana(glyph.getReading())
                : glyph.getReading();
    }

    /**
     * The reading typed into the editor of a kanji as it is stored: one that is an on reading written in hiragana goes
     * back to the katakana of that reading, any other stays as typed.
     */
    public static String storedReading(String typed, Collection<String> on) {
        if (typed == null) {
            return null;
        }
        for (String reading : on) {
            if (!reading.equals(typed) && Kana.toHiragana(reading).equals(typed)) {
                return reading;
            }
        }
        return typed;
    }

    public static void setOn(Glyph glyph, Collection<String> readings) {
        put(glyph, ON, readings);
    }

    public static List<String> getKun(Glyph glyph) {
        return list(glyph, KUN);
    }

    public static void setKun(Glyph glyph, Collection<String> readings) {
        put(glyph, KUN, readings);
    }

    public static List<String> getMeanings(Glyph glyph) {
        return list(glyph, MEANINGS);
    }

    public static void setMeanings(Glyph glyph, Collection<String> meanings) {
        put(glyph, MEANINGS, meanings);
    }

    public static List<String> getWords(Glyph glyph) {
        return list(glyph, WORDS);
    }

    public static void setWords(Glyph glyph, Collection<String> words) {
        put(glyph, WORDS, words);
    }

    private static List<String> list(Glyph glyph, String key) {
        List<String> values = new ArrayList<>();
        JsonElement element = glyph.getDetails().get(key);
        if (element != null && element.isJsonArray()) {
            for (JsonElement value : element.getAsJsonArray()) {
                if (value.isJsonPrimitive()) {
                    values.add(value.getAsString());
                }
            }
        }
        return values;
    }

    private static void put(Glyph glyph, String key, Collection<String> values) {
        JsonArray array = new JsonArray();
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                array.add(value.trim());
            }
        }
        JsonObject details = glyph.getDetails();
        details.add(key, array);
        glyph.setDetails(details);
    }
}
