package com.github.enerccio.lingollm.domain.collections;

/**
 * What a {@code Test} is for.
 */
public enum TestType {
    /** The test that gauges the level of the learner, taken once to set the level of the language profile. */
    GRADE,
    /** Any other test. */
    REGULAR,
    /** The exercises of a lesson ({@code Lesson.getTest()}). */
    LESSON
}
