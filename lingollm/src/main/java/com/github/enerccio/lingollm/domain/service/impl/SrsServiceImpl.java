package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.StudyGrade;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.SrsRepository;
import com.github.enerccio.lingollm.domain.service.dto.SrsState;
import com.github.enerccio.lingollm.domain.service.ReviewRecordService;
import com.github.enerccio.lingollm.domain.service.SrsService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

/**
 * Base of the services of what the learner practises with SRS levels (glyphs, words, grammar points): a save whose
 * level changed is counted in the statistics of the day ({@link StatisticsService#recordSrsChange}), whichever way it
 * was saved (the dialog, a mass change, a synchronization, a review). The reviews use the clock of the statistics,
 * and every graded answer is recorded in the review history ({@link ReviewRecordService}).
 */
public abstract class SrsServiceImpl<T extends SrsEntity, R extends SrsRepository<T>>
        extends LanguageBoundServiceImpl<T, R> implements SrsService<T, R> {

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private ReviewRecordService reviewRecordService;

    @Override
    @CommonTx
    public T save(T t) throws Exception {
        boolean changed = t.isSrsLevelChanged();
        T saved = super.save(t);
        t.srsLevelSaved();
        saved.srsLevelSaved();
        if (changed) {
            statisticsService.recordSrsChange(saved);
        }
        return saved;
    }

    @Override
    @CommonTxReadOnly
    public List<T> findDue(Language language, Date by, int limit) throws Exception {
        return findDue(language, by, limit, SrsDirection.FORWARD);
    }

    @Override
    @CommonTxReadOnly
    public List<T> findDue(Language language, Date by, int limit, SrsDirection direction) throws Exception {
        if (language == null || language.getId() == null) {
            return List.of();
        }
        return getRepository().findDue(currentUser, language, by, limit, direction);
    }

    @Override
    @CommonTx
    public T review(Language language, T item, boolean correct) throws Exception {
        return review(language, item, correct, SrsDirection.FORWARD);
    }

    @Override
    @CommonTx
    public T review(Language language, T item, boolean correct, SrsDirection direction) throws Exception {
        return grade(language, item, correct ? StudyGrade.NORMAL : StudyGrade.FAIL, direction, ReviewSource.LESSON);
    }

    @Override
    @CommonTx
    public T grade(Language language, T item, StudyGrade grade, SrsDirection direction) throws Exception {
        return grade(language, item, grade, direction, ReviewSource.STUDY);
    }

    @Override
    @CommonTx
    public T grade(Language language, T item, StudyGrade grade, SrsDirection direction, ReviewSource source)
            throws Exception {
        T target = target(language, item);
        Instant now = now();
        SrsLevel before = target.getSrsLevel(direction);
        SrsLevel level = grade.apply(before);
        Duration interval = level.getInterval();
        target.setSrsLevel(direction, level);
        target.setLastReviewed(direction, Date.from(now));
        target.setNextReview(direction, interval == null ? null : Date.from(now.plus(interval)));
        T saved = save(target);
        reviewRecordService.record(language, saved, null, direction, grade, before, level, source);
        return saved;
    }

    @Override
    @CommonTxReadOnly
    public List<Date> findReviewTimes(Language language, Date until, SrsDirection direction) throws Exception {
        if (language == null || language.getId() == null) {
            return List.of();
        }
        return getRepository().findReviewTimes(currentUser, language, until, direction);
    }

    @Override
    @CommonTxReadOnly
    public Date findNextReview(Language language, Date after, SrsDirection direction) throws Exception {
        if (language == null || language.getId() == null) {
            return null;
        }
        return getRepository().findNextReview(currentUser, language, after, direction);
    }

    @Override
    @CommonTx
    public T restore(Language language, T item, SrsDirection direction, SrsState state) throws Exception {
        T target = target(language, item);
        target.setSrsLevel(direction, state.level());
        target.setNextReview(direction, state.nextReview());
        target.setLastReviewed(direction, state.lastReviewed());
        return save(target);
    }

    @Override
    @CommonTx
    public T startReviews(Language language, T item, SrsDirection direction) throws Exception {
        if (direction == SrsDirection.REVERSE && !item.isReversible()) {
            return item;
        }
        T target = target(language, item);
        if (target.getSrsLevel(direction) != SrsLevel.NONE || target.getNextReview(direction) != null) {
            return target;
        }
        target.setNextReview(direction, Date.from(now()));
        return save(target);
    }

    /** The stored item loaded again, or the default one in the profile. */
    private T target(Language language, T item) throws Exception {
        T target = item.getId() != null ? find(item.getId()) : item;
        if (target == null) {
            throw new IllegalArgumentException("The item no longer exists");
        }
        if (target.getLanguage() == null) {
            target.setLanguage(language);
        }
        return target;
    }

    private Instant now() {
        return statisticsService.getClock().instant();
    }

}
