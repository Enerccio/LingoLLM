package com.github.enerccio.lingollm.domain.collections;

import com.github.enerccio.lingollm.loc.LL_L;

/**
 * The order of the cards of a study session, a setting of a deck ({@code Deck.studyOrder}) and of the profile for
 * <i>All due cards</i> ({@code Language.studyOrder}). The due cards come before the new ones in every order.
 */
public enum StudyOrder {
    /** The order the cards were added to the deck. */
    INSERTION(LL_L.ENUM_STUDY_ORDER_INSERTION),
    /** The lowest SRS level first; cards of the same level as the {@link StudyTieOrder} says (the default). */
    MOST_NEEDED(LL_L.ENUM_STUDY_ORDER_MOST_NEEDED),
    /** Random. */
    RANDOM(LL_L.ENUM_STUDY_ORDER_RANDOM);

    private final LL_L label;

    StudyOrder(LL_L label) {
        this.label = label;
    }

    public LL_L getLabel() {
        return label;
    }
}
