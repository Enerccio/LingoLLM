package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.StudyGrade;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.ReviewRecord;
import com.github.enerccio.lingollm.domain.repository.ReviewRecordRepository;
import com.github.enerccio.lingollm.domain.service.dto.ReviewCounts;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * The history of the reviews ({@link ReviewRecord}): every graded answer of the Study tab, the lessons and the random
 * test is recorded by the services that grade it ({@code SrsService.grade}, {@code StudyService.grade}); taking an
 * answer back ({@code StudyService.undo}) deletes its record.
 */
public interface ReviewRecordService extends LanguageBoundService<ReviewRecord, ReviewRecordRepository> {

    /**
     * Records an answer.
     *
     * @param item the item after the grade (stored, unless the copy is graded: then it may be a default)
     * @param copy the deck card with its own progress that was graded, null when the item itself was
     */
    ReviewRecord record(Language language, SrsEntity item, DeckCard copy, SrsDirection direction, StudyGrade grade,
                        SrsLevel before, SrsLevel after, ReviewSource source) throws Exception;

    /**
     * Deletes the newest record of the item (or of the copy) the given way for good, as an answer taken back.
     *
     * @return whether there was one
     */
    boolean removeLast(Language language, SrsEntity item, DeckCard copy, SrsDirection direction) throws Exception;

    /** @return the records of the item (its copies too), newest first */
    List<ReviewRecord> findForItem(Language language, SrsEntity item) throws Exception;

    /** @return the right and wrong answers per id of the items of the type (copies and both ways counted) */
    Map<Long, ReviewCounts> countByItem(Language language, DeckCardType type) throws Exception;

    /** @return the right and wrong answers of the days {@code from} to {@code to} (both included), as the server counts days */
    ReviewCounts count(Language language, LocalDate from, LocalDate to) throws Exception;

    /**
     * @return at most {@code limit} wrong answers of the last {@code days} days (today included), newest first
     */
    List<ReviewRecord> findWrong(Language language, int days, int limit) throws Exception;
}
