package com.github.enerccio.lingollm.domain.collections;

import com.github.enerccio.lingollm.loc.LL_L;

/** What a {@code Lesson} is. */
public enum LessonKind {
    /** The lesson of the day: one per profile and day. */
    DAILY,
    /** A lesson on top of the daily one. */
    EXTRA,
    /** New exercises for the items of an earlier lesson. */
    PRACTICE,
    /** The items the learner got wrong in recent lessons. */
    MISTAKES,
    /** A lesson of a {@code ComplexTopic}: one of the lessons the topic is made of. */
    TOPIC;

    /** The key of the name of the kind on the screen. */
    public LL_L getLabel() {
        return switch (this) {
            case DAILY -> LL_L.ENUM_LESSON_KIND_DAILY;
            case EXTRA -> LL_L.ENUM_LESSON_KIND_EXTRA;
            case PRACTICE -> LL_L.ENUM_LESSON_KIND_PRACTICE;
            case MISTAKES -> LL_L.ENUM_LESSON_KIND_MISTAKES;
            case TOPIC -> LL_L.LABEL_TOPIC;
        };
    }

    /**
     * @return finishing a lesson of the kind moves the SRS levels of its items; practice (of an earlier lesson or of
     * mistakes) does not, so the items can't be pushed up by practising them out of their schedule
     */
    public boolean movesSrs() {
        return this == DAILY || this == EXTRA || this == TOPIC;
    }
}
