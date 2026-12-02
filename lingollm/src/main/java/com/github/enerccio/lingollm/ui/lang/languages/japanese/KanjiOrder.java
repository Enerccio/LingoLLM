package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.llm.commons.loc.LocalizationKey;

import java.util.Comparator;
import java.util.Map;
import java.util.function.Function;

/**
 * The orders of the kanji list in the Writing tab, each ascending or descending. A kanji without the value of the order
 * (no frequency rank, no grade, no JLPT level, not in WaniKani's order) comes last either way; kanji with the same value
 * keep the order of the more common first, then of the Jōyō list.
 */
public enum KanjiOrder {
    /** The order of the Jōyō list (the default). */
    JOYO(LL_L.ENUM_KANJI_ORDER_JOYO, KanjiDef::index),
    /** The most frequent in newspapers first. */
    FREQUENCY(LL_L.ENUM_KANJI_ORDER_FREQUENCY, def -> def.hasFrequency() ? def.frequency() : null),
    /** The order of teaching at school: grade 1 first, secondary school last. */
    GRADE(LL_L.ENUM_KANJI_ORDER_GRADE, KanjiDef::grade),
    /** The easiest JLPT level (N5) first. */
    JLPT(LL_L.ENUM_KANJI_ORDER_JLPT, KanjiDef::jlpt),
    /** The fewest strokes first. */
    STROKES(LL_L.ENUM_KANJI_ORDER_STROKES, KanjiDef::strokes),
    /**
     * WaniKani's order (level, then lesson position), as the last synchronization of the profile read it
     * ({@link JapaneseSettings#getWaniKaniKanjiOrder}).
     */
    WANIKANI(LL_L.ENUM_KANJI_ORDER_WANIKANI, null);

    private final LL_L label;
    private final Function<KanjiDef, ? extends Comparable<?>> key;

    KanjiOrder(LL_L label, Function<KanjiDef, ? extends Comparable<?>> key) {
        this.label = label;
        this.key = key;
    }

    public LocalizationKey getLabel() {
        return label;
    }

    /** The order ascending, without WaniKani's order (every kanji is missing from it). */
    public Comparator<KanjiDef> comparator() {
        return comparator(false, Map.of());
    }

    /**
     * @param descending whether the order is reversed (the kanji without a value stay last, the tie-break stays)
     * @param wanikani   the position of a kanji in WaniKani's order, for {@link #WANIKANI}
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public Comparator<KanjiDef> comparator(boolean descending, Map<String, Integer> wanikani) {
        Function<KanjiDef, Comparable> value = this == WANIKANI ? def -> wanikani.get(def.kanji())
                : (Function) key;
        Comparator<Comparable> direction = descending ? Comparator.reverseOrder() : Comparator.naturalOrder();
        Comparator<KanjiDef> order = Comparator.comparing(value, Comparator.nullsLast(direction));
        return this == JOYO ? order : order.thenComparing(Joyo.BY_FREQUENCY);
    }
}
