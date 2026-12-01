package com.github.enerccio.lingollm.domain.collections;

import com.github.enerccio.lingollm.loc.LL_L;

/**
 * Which way a word or a glyph is practised, each with an SRS level of its own: {@link #FORWARD} from the writing to the
 * reading and meaning (what WaniKani reviews, so its levels are this way), {@link #REVERSE} from the reading and
 * meaning to the writing. A grammar point is practised only {@link #FORWARD}.
 */
public enum SrsDirection {
    FORWARD,
    REVERSE;

    /** The key of the name of the direction on the screen. */
    public LL_L getLabel() {
        return this == FORWARD ? LL_L.ENUM_SRS_DIRECTION_FORWARD : LL_L.ENUM_SRS_DIRECTION_REVERSE;
    }
}
