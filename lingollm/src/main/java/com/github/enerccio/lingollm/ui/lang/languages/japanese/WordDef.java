package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import java.util.List;

/**
 * One word of the JLPT word lists ({@code japanese/jlpt-words.csv}).
 *
 * @param index    position in the file
 * @param forms    the ways the word is written, the usual one first (the file separates them with {@code ;}, as
 *                 {@code 足; 脚}); a word usually written in kana has its kana here
 * @param readings the readings in kana, the usual one first
 * @param meanings English meanings
 * @param jlpt     the easiest JLPT level whose list has the word
 */
public record WordDef(int index, List<String> forms, List<String> readings, List<String> meanings, JlptLevel jlpt) {

    public WordDef {
        forms = List.copyOf(forms);
        readings = List.copyOf(readings);
        meanings = List.copyOf(meanings);
    }

    /** How the word is usually written. */
    public String expression() {
        return forms.getFirst();
    }

    /** The usual reading. */
    public String reading() {
        return readings.isEmpty() ? expression() : readings.getFirst();
    }
}
