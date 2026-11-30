package com.github.enerccio.lingollm.domain.collections;

import com.github.enerccio.lingollm.loc.LL_L;

/**
 * How well an answer to a test question was judged.
 */
public enum TestVerdict {
    CORRECT,
    PARTIAL,
    WRONG;

    /** The key of the name of the verdict on the screen. */
    public LL_L getLabel() {
        return switch (this) {
            case CORRECT -> LL_L.ENUM_VERDICT_CORRECT;
            case PARTIAL -> LL_L.ENUM_VERDICT_PARTIAL;
            case WRONG -> LL_L.ENUM_VERDICT_WRONG;
        };
    }
}
