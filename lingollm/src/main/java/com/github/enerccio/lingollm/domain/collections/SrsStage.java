package com.github.enerccio.lingollm.domain.collections;

import com.github.enerccio.lingollm.loc.LL_L;

/**
 * A group of {@link SrsLevel}s as WaniKani names them, for filtering: not learned, apprentice (I-IV), guru (I-II),
 * master, enlightened, burned.
 */
public enum SrsStage {
    NOT_LEARNED,
    APPRENTICE,
    GURU,
    MASTER,
    ENLIGHTENED,
    BURNED;

    /** Whether the level is in the group. */
    public boolean contains(SrsLevel level) {
        return of(level) == this;
    }

    /** The group of a level. */
    public static SrsStage of(SrsLevel level) {
        return switch (level == null ? SrsLevel.NONE : level) {
            case NONE -> NOT_LEARNED;
            case APPRENTICE_1, APPRENTICE_2, APPRENTICE_3, APPRENTICE_4 -> APPRENTICE;
            case GURU_1, GURU_2 -> GURU;
            case MASTER -> MASTER;
            case ENLIGHTENED -> ENLIGHTENED;
            case BURNED -> BURNED;
        };
    }

    /** The key of the name of the group on the screen. */
    public LL_L getLabel() {
        return switch (this) {
            case NOT_LEARNED -> LL_L.ENUM_SRS_NONE;
            case APPRENTICE -> LL_L.ENUM_SRS_GROUP_APPRENTICE;
            case GURU -> LL_L.ENUM_SRS_GROUP_GURU;
            case MASTER -> LL_L.ENUM_SRS_MASTER;
            case ENLIGHTENED -> LL_L.ENUM_SRS_ENLIGHTENED;
            case BURNED -> LL_L.ENUM_SRS_BURNED;
        };
    }
}
