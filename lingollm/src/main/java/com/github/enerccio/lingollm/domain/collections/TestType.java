package com.github.enerccio.lingollm.domain.collections;

import com.github.enerccio.lingollm.loc.LL_L;

/**
 * What a {@code Test} is for.
 */
public enum TestType {
    /** The test that gauges the level of the learner, taken once to set the level of the language profile. */
    GRADE,
    /** Any other test. */
    REGULAR,
    /** The exercises of a lesson ({@code Lesson.getTest()}). */
    LESSON,
    /** The questions about a story of the Fiction tab ({@code Story.getTest()}). */
    STORY;

    /** The key of the name of the type on the screen. */
    public LL_L getLabel() {
        return switch (this) {
            case GRADE -> LL_L.ENUM_TEST_TYPE_GRADE;
            case REGULAR -> LL_L.ENUM_TEST_TYPE_REGULAR;
            case LESSON -> LL_L.ENUM_TEST_TYPE_LESSON;
            case STORY -> LL_L.ENUM_TEST_TYPE_STORY;
        };
    }
}
