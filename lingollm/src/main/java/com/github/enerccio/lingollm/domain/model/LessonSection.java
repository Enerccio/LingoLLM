package com.github.enerccio.lingollm.domain.model;

import java.util.List;

/**
 * One part of the explanation of a lesson of a topic: its title, its text (Markdown) and the items it teaches (indexes
 * in {@code Lesson.getItems()}); the questions about those items are the exercises of the part.
 */
public record LessonSection(String title, String text, List<Integer> items) {

    public LessonSection {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
