package com.github.enerccio.lingollm.domain.service.dto;

import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Word;

import java.util.List;

/**
 * What a lesson is about, as {@code LessonItemService.pick} chose it.
 *
 * @param newGrammar grammar points to learn, the easiest first
 * @param newWords   words to learn (defaults of the language are not stored yet), the easiest first
 * @param reviews    words, glyphs and grammar points due for a review, the longest overdue first (a word or a glyph
 *                   may be due both ways, as two reviews)
 * @param knownWords words the learner knows well (guru and above), not among the reviews
 */
public record LessonItems(List<Grammar> newGrammar, List<Word> newWords, List<SrsReview> reviews,
                          List<Word> knownWords) {

    /** Whether there is nothing to learn or review. */
    public boolean isEmpty() {
        return newGrammar.isEmpty() && newWords.isEmpty() && reviews.isEmpty();
    }
}
