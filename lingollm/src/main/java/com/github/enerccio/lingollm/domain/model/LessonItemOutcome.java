package com.github.enerccio.lingollm.domain.model;

import com.github.enerccio.lingollm.domain.collections.SrsLevel;

/**
 * What the exercises of a lesson did to one of its items: whether the learner knew it (no answer about it was wrong) and
 * its SRS level before and after.
 */
public record LessonItemOutcome(boolean correct, SrsLevel before, SrsLevel after) {
}
