package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.llm.commons.loc.LocalizationKey;

import java.util.Comparator;

/**
 * The orders of the kanji list in the Writing tab. A kanji without the value of the order (no frequency rank, no
 * grade, no JLPT level) comes last; kanji with the same value keep the order of the more common first, then of the
 * Jōyō list.
 */
public enum KanjiOrder {
    /** The order of the Jōyō list (the default). */
    JOYO(LL_L.ENUM_KANJI_ORDER_JOYO, Joyo.BY_INDEX),
    /** The most frequent in newspapers first. */
    FREQUENCY(LL_L.ENUM_KANJI_ORDER_FREQUENCY, Joyo.BY_FREQUENCY),
    /** The order of teaching at school: grade 1 first, secondary school last. */
    GRADE(LL_L.ENUM_KANJI_ORDER_GRADE, Comparator.comparing(KanjiDef::grade,
            Comparator.nullsLast(Comparator.<SchoolGrade>naturalOrder())).thenComparing(Joyo.BY_FREQUENCY)),
    /** The easiest JLPT level (N5) first. */
    JLPT(LL_L.ENUM_KANJI_ORDER_JLPT, Comparator.comparing(KanjiDef::jlpt,
            Comparator.nullsLast(Comparator.<JlptLevel>naturalOrder())).thenComparing(Joyo.BY_FREQUENCY)),
    /** The fewest strokes first. */
    STROKES(LL_L.ENUM_KANJI_ORDER_STROKES, Comparator.comparingInt(KanjiDef::strokes).thenComparing(Joyo.BY_FREQUENCY));

    private final LL_L label;
    private final Comparator<KanjiDef> comparator;

    KanjiOrder(LL_L label, Comparator<KanjiDef> comparator) {
        this.label = label;
        this.comparator = comparator;
    }

    public LocalizationKey getLabel() {
        return label;
    }

    public Comparator<KanjiDef> comparator() {
        return comparator;
    }
}
