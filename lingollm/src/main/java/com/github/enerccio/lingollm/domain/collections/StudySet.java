package com.github.enerccio.lingollm.domain.collections;

import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.LocalizationKey;

/**
 * Which cards of a deck (or of <i>All due cards</i>) a study session takes: the items never reviewed, or those reviewed
 * before that are due. An item counts as reviewed from its first graded answer (in a lesson or a study session) on: it
 * has a time it was last reviewed ({@code SrsReview.reviewed()}).
 */
public enum StudySet {
    /** The items never reviewed: those a lesson scheduled, those with a level set by hand or a synchronization, new ones. */
    LEARN(LL_L.LABEL_LEARN_NEW_ITEMS),
    /** The items reviewed before whose review is due. */
    REVIEW(L.LABEL_REVIEW);

    private final LocalizationKey label;

    StudySet(LocalizationKey label) {
        this.label = label;
    }

    public LocalizationKey getLabel() {
        return label;
    }

    /** Whether the card belongs to the set. */
    public boolean contains(boolean reviewed) {
        return this == REVIEW == reviewed;
    }
}
