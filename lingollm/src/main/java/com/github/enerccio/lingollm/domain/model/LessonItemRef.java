package com.github.enerccio.lingollm.domain.model;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Word;

import java.util.List;
import java.util.Objects;

/**
 * What a lesson is about: a loose link to a word, a glyph or a grammar point (as a deck card, by what it is and not by
 * its row, the learner's items need not be stored), with what the lesson shows of it.
 *
 * @param type    what it is
 * @param role    taught for the first time or reviewed
 * @param script  the script of a glyph, null otherwise
 * @param name    how it is written (the pattern of a grammar point)
 * @param reading how it is read, may be empty
 * @param meaning   what it means, short, may be empty
 * @param direction which way a word or glyph is practised (and its SRS level moved), {@link SrsDirection#FORWARD} when
 *                  not given
 */
public record LessonItemRef(Type type, Role role, GlyphScript script, String name, String reading, String meaning,
                            SrsDirection direction) {

    public LessonItemRef {
        direction = direction == null || type == Type.GRAMMAR ? SrsDirection.FORWARD : direction;
    }

    /** An item practised {@link SrsDirection#FORWARD}. */
    public LessonItemRef(Type type, Role role, GlyphScript script, String name, String reading, String meaning) {
        this(type, role, script, name, reading, meaning, SrsDirection.FORWARD);
    }

    public enum Type {
        WORD, GLYPH, GRAMMAR
    }

    public enum Role {
        NEW, REVIEW
    }

    public static LessonItemRef of(SrsEntity item, Role role) {
        return of(item, role, SrsDirection.FORWARD);
    }

    /** The item practised the given way (a grammar point always forward). */
    public static LessonItemRef of(SrsEntity item, Role role, SrsDirection direction) {
        return switch (item) {
            case Word word -> new LessonItemRef(Type.WORD, role, null, word.getName(), word.getReading(),
                    joined(word.getMeanings()), direction);
            case Glyph glyph -> new LessonItemRef(Type.GLYPH, role, glyph.getScript(), glyph.getName(),
                    glyph.getReading(), joined(glyph.getMeanings()), direction);
            case Grammar grammar -> new LessonItemRef(Type.GRAMMAR, role, null, grammar.getName(), grammar.getReading(),
                    grammar.getMeaning());
            default -> throw new IllegalArgumentException("Not a lesson item: " + item.getClass().getName());
        };
    }

    private static String joined(List<String> values) {
        return String.join(", ", values.stream().limit(3).toList());
    }

    /** Whether the item is practised from its reading and meaning to its writing. */
    public boolean isReverse() {
        return direction == SrsDirection.REVERSE;
    }

    /** The item as the model reads it: {@code word 猫 (ねこ): cat}. */
    public String describe() {
        StringBuilder text = new StringBuilder();
        text.append(switch (type) {
            case WORD -> "the word ";
            case GLYPH -> "the " + (script == null ? "character" : script.name().toLowerCase()) + " ";
            case GRAMMAR -> "the grammar point ";
        });
        text.append(name);
        if (reading != null && !reading.isBlank() && !Objects.equals(reading, name)) {
            text.append(" (").append(reading).append(")");
        }
        if (meaning != null && !meaning.isBlank()) {
            text.append(": ").append(meaning);
        }
        if (isReverse()) {
            text.append(" (practised the reverse way: from its reading and meaning the learner gives how it is written)");
        }
        return text.toString();
    }
}
