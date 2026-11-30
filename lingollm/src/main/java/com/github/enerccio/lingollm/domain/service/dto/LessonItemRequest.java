package com.github.enerccio.lingollm.domain.service.dto;

/**
 * How many items of each kind a lesson asks for ({@code LessonItemService.pick}).
 *
 * @param newGrammar grammar points not learned yet
 * @param newWords   words not learned yet
 * @param reviews    words, glyphs and grammar points due for a review
 * @param knownWords words the learner knows well, for the model to build its sentences from
 */
public record LessonItemRequest(int newGrammar, int newWords, int reviews, int knownWords) {

    /** The daily lesson: two new grammar points, five new words, ten reviews and thirty known words. */
    public static final LessonItemRequest DAILY = new LessonItemRequest(2, 5, 10, 30);

}
