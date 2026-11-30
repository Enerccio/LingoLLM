package com.github.enerccio.lingollm.domain.collections;

import com.github.enerccio.lingollm.loc.LL_L;

/**
 * How well a learner knows a glyph, as a spaced repetition system (SRS) counts it: the stages of WaniKani, so its levels
 * can be taken over as they are. {@link #NONE} is not learned yet (WaniKani: locked or waiting in the lessons), then
 * four apprentice stages, two guru stages, master, enlightened and {@link #BURNED}: known for good, no longer reviewed.
 */
public enum SrsLevel {
    NONE(0),
    APPRENTICE_1(1),
    APPRENTICE_2(2),
    APPRENTICE_3(3),
    APPRENTICE_4(4),
    GURU_1(5),
    GURU_2(6),
    MASTER(7),
    ENLIGHTENED(8),
    BURNED(9);

    private final int stage;

    SrsLevel(int stage) {
        this.stage = stage;
    }

    /** The number of the stage, 0 to 9, as WaniKani's {@code srs_stage}. */
    public int getStage() {
        return stage;
    }

    /** The level of a WaniKani {@code srs_stage}; a stage outside 0-9 is {@link #NONE}. */
    public static SrsLevel ofStage(int stage) {
        for (SrsLevel level : values()) {
            if (level.stage == stage) {
                return level;
            }
        }
        return NONE;
    }

    public boolean isBurned() {
        return this == BURNED;
    }

    /** The key of the name of the level on the screen. */
    public LL_L getLabel() {
        return switch (this) {
            case NONE -> LL_L.ENUM_SRS_NONE;
            case APPRENTICE_1 -> LL_L.ENUM_SRS_APPRENTICE_1;
            case APPRENTICE_2 -> LL_L.ENUM_SRS_APPRENTICE_2;
            case APPRENTICE_3 -> LL_L.ENUM_SRS_APPRENTICE_3;
            case APPRENTICE_4 -> LL_L.ENUM_SRS_APPRENTICE_4;
            case GURU_1 -> LL_L.ENUM_SRS_GURU_1;
            case GURU_2 -> LL_L.ENUM_SRS_GURU_2;
            case MASTER -> LL_L.ENUM_SRS_MASTER;
            case ENLIGHTENED -> LL_L.ENUM_SRS_ENLIGHTENED;
            case BURNED -> LL_L.ENUM_SRS_BURNED;
        };
    }
}
