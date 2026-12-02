package com.github.enerccio.lingollm.domain.collections;

import com.github.enerccio.lingollm.loc.LL_L;

/**
 * The order of the cards of the same SRS level when a session goes by {@link StudyOrder#MOST_NEEDED}.
 */
public enum StudyTieOrder {
    /** The order the cards were added to the deck. */
    INSERTION(LL_L.ENUM_STUDY_TIE_ORDER_INSERTION),
    /** Random (the default). */
    RANDOM(LL_L.ENUM_STUDY_TIE_ORDER_RANDOM),
    /** The items with the most wrong answers in the review history first (both ways and copies counted). */
    MOST_FAILED(LL_L.ENUM_STUDY_TIE_ORDER_MOST_FAILED);

    private final LL_L label;

    StudyTieOrder(LL_L label) {
        this.label = label;
    }

    public LL_L getLabel() {
        return label;
    }
}
