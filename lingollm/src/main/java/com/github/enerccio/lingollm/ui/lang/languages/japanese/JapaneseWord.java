package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.google.gson.JsonElement;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * A Japanese {@link Word}: the default from the JLPT word lists ({@link #of(WordDef)}) and what Japanese adds in
 * {@link Word#getDetails()}: the other ways to write the word ({@value #FORMS}), its other readings
 * ({@value #READINGS}) and its JLPT level ({@value #JLPT}). The {@link Word#getLevel() CEFR level} of a word from the
 * lists is the one of its JLPT level ({@link JlptLevel#toCefr()}).
 */
public final class JapaneseWord {

    public static final String FORMS = "forms";
    public static final String READINGS = "readings";
    public static final String JLPT = "jlpt";

    private JapaneseWord() {
    }

    /** The word as the JLPT lists have it (not stored). */
    public static Word of(WordDef def) {
        Word word = new Word();
        word.setName(def.expression());
        word.setReading(def.reading());
        word.setMeanings(def.meanings());
        word.setLevel(def.jlpt().toCefr());
        setForms(word, def.forms().subList(1, def.forms().size()));
        setReadings(word, def.readings().size() > 1 ? def.readings().subList(1, def.readings().size()) : List.of());
        setJlpt(word, def.jlpt());
        return word;
    }

    /** The defaults of all the words of the lists, N5 first. */
    public static List<Word> all() {
        return JlptWords.getInstance().all().stream().map(JapaneseWord::of).toList();
    }

    /** The other ways to write the word. */
    public static List<String> getForms(Word word) {
        return word.getDetailList(FORMS);
    }

    public static void setForms(Word word, Collection<String> forms) {
        word.setDetailList(FORMS, forms);
    }

    /** The other readings of the word. */
    public static List<String> getReadings(Word word) {
        return word.getDetailList(READINGS);
    }

    public static void setReadings(Word word, Collection<String> readings) {
        word.setDetailList(READINGS, readings);
    }

    /** The JLPT level of the word, empty when the lists do not have it. */
    public static Optional<JlptLevel> getJlpt(Word word) {
        JsonElement element = word.getDetails().get(JLPT);
        if (element == null || !element.isJsonPrimitive()) {
            return Optional.empty();
        }
        return JlptLevel.fromNumber(element.getAsInt());
    }

    public static void setJlpt(Word word, JlptLevel level) {
        if (level == null) {
            word.getDetails().remove(JLPT);
        } else {
            word.getDetails().addProperty(JLPT, level.number());
        }
    }
}
