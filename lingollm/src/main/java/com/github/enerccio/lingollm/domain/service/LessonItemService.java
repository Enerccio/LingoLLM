package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.dto.LessonItemRequest;
import com.github.enerccio.lingollm.domain.service.dto.LessonItems;

import java.util.List;

/**
 * Chooses what a lesson is about from the SRS levels of the profile, so the model that writes the lesson only gets
 * the items it is to teach or review (and never the whole vocabulary).
 */
public interface LessonItemService {

    /**
     * Chooses the items of a lesson:
     * <ul>
     *     <li>new grammar points: those not learned yet ({@code NONE}), the easiest CEFR level first, then in the
     *     order they were added;</li>
     *     <li>new words: the default words of the language and the stored words not learned yet, the easiest CEFR level
     *     first, within a level in an order of their own for each profile (the lists are alphabetical);</li>
     *     <li>reviews: the words, glyphs and grammar points due by the end of today, the longest overdue first;</li>
     *     <li>known words: a sample, different each day, of the words at guru level or above that are not reviewed.</li>
     * </ul>
     *
     * @param defaultWords the words of the static data of the language ({@code LanguageUI.getDefaultWords()})
     */
    LessonItems pick(Language language, List<Word> defaultWords, LessonItemRequest request) throws Exception;


    /**
     * Finds the items the references of a lesson stand for, in their order: a stored word (by its writing and reading),
     * else the default word, else a new word made from the reference (not saved); a glyph of its script; a grammar point
     * by its pattern. An item that can't be found (a deleted grammar point, a glyph the language lacks) is null.
     *
     * @param defaultWords the words of the static data of the language
     */
    List<SrsEntity> resolve(Language language, List<LessonItemRef> refs, List<Word> defaultWords) throws Exception;

}
