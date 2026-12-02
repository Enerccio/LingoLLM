package com.github.enerccio.lingollm.domain.service.dto;

import com.github.enerccio.lingollm.domain.collections.StudyOrder;
import com.github.enerccio.lingollm.domain.collections.StudyTieOrder;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.Language;

/**
 * How a study session orders its cards: the {@link StudyOrder} and, for {@link StudyOrder#MOST_NEEDED}, the order of
 * the cards of the same level. A setting not made is the default, most needed and random within a level.
 */
public record StudyCardOrder(StudyOrder order, StudyTieOrder tie) {

    public static final StudyCardOrder DEFAULT = new StudyCardOrder(StudyOrder.MOST_NEEDED, StudyTieOrder.RANDOM);

    public StudyCardOrder {
        order = order == null ? DEFAULT.order() : order;
        tie = tie == null ? DEFAULT.tie() : tie;
    }

    /** The order of the deck's sessions. */
    public static StudyCardOrder of(Deck deck) {
        return deck == null ? DEFAULT : new StudyCardOrder(deck.getStudyOrder(), deck.getStudyTieOrder());
    }

    /** The order of the profile's <i>All due cards</i>. */
    public static StudyCardOrder of(Language language) {
        return language == null ? DEFAULT : new StudyCardOrder(language.getStudyOrder(), language.getStudyTieOrder());
    }

    /** Whether the wrong answers of the review history are needed ({@link StudyTieOrder#MOST_FAILED}). */
    public boolean needsFailures() {
        return order == StudyOrder.MOST_NEEDED && tie == StudyTieOrder.MOST_FAILED;
    }
}
