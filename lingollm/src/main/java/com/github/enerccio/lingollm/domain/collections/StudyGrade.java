package com.github.enerccio.lingollm.domain.collections;

import com.github.enerccio.lingollm.loc.LL_L;

/**
 * How well the learner says they knew a card in the Study tab (self report, as Anki asks it), and what it does to the
 * SRS level: {@link #FAIL} drops it as a wrong answer does ({@link SrsLevel#afterMiss()}), {@link #HARD} keeps it and
 * waits its interval again, {@link #NORMAL} raises it a stage as a right answer does, {@link #EASY} two stages. A card
 * not learned yet ({@link SrsLevel#NONE}) starts at {@link SrsLevel#APPRENTICE_1} with fail, hard or normal.
 */
public enum StudyGrade {
    FAIL,
    HARD,
    NORMAL,
    EASY;

    /** The level after this grade at the given one. */
    public SrsLevel apply(SrsLevel level) {
        return switch (this) {
            case FAIL -> level.afterMiss();
            case HARD -> level == SrsLevel.NONE ? SrsLevel.APPRENTICE_1 : level;
            case NORMAL -> level.next();
            case EASY -> level.next().next();
        };
    }

    public boolean isFail() {
        return this == FAIL;
    }

    /** The key of the name of the grade on the screen. */
    public LL_L getLabel() {
        return switch (this) {
            case FAIL -> LL_L.ENUM_STUDY_GRADE_FAIL;
            case HARD -> LL_L.ENUM_STUDY_GRADE_HARD;
            case NORMAL -> LL_L.ENUM_STUDY_GRADE_NORMAL;
            case EASY -> LL_L.ENUM_STUDY_GRADE_EASY;
        };
    }
}
