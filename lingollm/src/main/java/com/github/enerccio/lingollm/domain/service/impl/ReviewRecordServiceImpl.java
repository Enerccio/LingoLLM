package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.webhook.LingoLLMWebhookEvents;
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
import com.github.enerccio.lingollm.domain.service.ReviewRecordService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.dto.OutsideReview;
import com.github.enerccio.lingollm.domain.service.dto.ReviewCounts;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class ReviewRecordServiceImpl extends LanguageBoundServiceImpl<ReviewRecord, ReviewRecordRepository>
        implements ReviewRecordService {

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private LingoLLMWebhookEvents webhookEvents;

    @Override
    @CommonTx
    public ReviewRecord record(Language language, SrsEntity item, DeckCard copy, SrsDirection direction,
                               StudyGrade grade, SrsLevel before, SrsLevel after, ReviewSource source) throws Exception {
        if (item == null || (item.getId() == null && (copy == null || copy.getId() == null))) {
            throw new IllegalArgumentException("Only a stored item or a stored copy has reviews");
        }
        ReviewRecord record = new ReviewRecord();
        record.setLanguage(item.getLanguage() != null ? item.getLanguage() : language);
        record.setItemType(ReviewRecord.typeOf(item));
        record.setItemId(item.getId());
        record.setCopyId(copy == null ? null : copy.getId());
        record.setDirection(direction);
        record.setGrade(grade);
        record.setCorrect(!grade.isFail());
        record.setLevelBefore(before);
        record.setLevelAfter(after);
        record.setReviewed(Date.from(statisticsService.getClock().instant()));
        record.setSource(source);
        ReviewRecord saved = save(record);
        webhookEvents.answered(language, item, copy, direction, grade, before, after, source);
        return saved;
    }

    @Override
    @CommonTx
    public int recordOutside(Language language, ReviewSource source, List<OutsideReview> reviews) throws Exception {
        if (source == null || !source.isOutside()) {
            throw new IllegalArgumentException("Not a source outside the app: " + source);
        }
        Date now = Date.from(statisticsService.getClock().instant());
        ZoneId zone = statisticsService.getClock().getZone();
        // the answers per day, for the daily statistics (a day with answers counts for the streak)
        Map<LocalDate, Integer> days = new TreeMap<>();
        int recorded = 0;
        for (OutsideReview review : reviews) {
            SrsEntity item = review.item();
            if (item == null || item.getId() == null || review.total() <= 0) {
                continue;
            }
            SrsLevel before = review.before() == null ? SrsLevel.NONE : review.before();
            SrsLevel after = review.after() == null ? before : review.after();
            // the answer that moved the level comes last: a right one when the level went up, else a wrong one
            boolean rightLast = after.ordinal() > before.ordinal() ? review.right() > 0 : review.wrong() == 0;
            long first = rightLast ? review.wrong() : review.right();
            long total = review.total();
            for (long i = 0; i < total; i++) {
                boolean last = i == total - 1;
                boolean correct = i < first ? !rightLast : rightLast;
                ReviewRecord record = new ReviewRecord();
                record.setLanguage(item.getLanguage() != null ? item.getLanguage() : language);
                record.setItemType(ReviewRecord.typeOf(item));
                record.setItemId(item.getId());
                record.setDirection(SrsDirection.FORWARD);
                record.setGrade(correct ? StudyGrade.NORMAL : StudyGrade.FAIL);
                record.setCorrect(correct);
                record.setLevelBefore(before);
                record.setLevelAfter(last ? after : before);
                record.setReviewed(review.reviewed() != null ? review.reviewed() : now);
                record.setSource(source);
                save(record);
                recorded++;
                days.merge(LocalDate.ofInstant(record.getReviewed().toInstant(), zone), 1, Integer::sum);
            }
        }
        statisticsService.recordOutsideReviews(language, days);
        return recorded;
    }

    @Override
    @CommonTx
    public boolean removeLast(Language language, SrsEntity item, DeckCard copy, SrsDirection direction)
            throws Exception {
        if (language == null || language.getId() == null || item == null
                || (copy == null ? item.getId() == null : copy.getId() == null)) {
            return false;
        }
        ReviewRecord last = getRepository().findLast(currentUser, language, ReviewRecord.typeOf(item), item.getId(),
                copy == null ? null : copy.getId(), direction);
        if (last == null) {
            return false;
        }
        delete(last, true);
        return true;
    }

    @Override
    @CommonTxReadOnly
    public List<ReviewRecord> findForItem(Language language, SrsEntity item) throws Exception {
        if (language == null || language.getId() == null || item == null || item.getId() == null) {
            return List.of();
        }
        return getRepository().findForItem(currentUser, language, ReviewRecord.typeOf(item), item.getId());
    }

    @Override
    @CommonTxReadOnly
    public Map<Long, ReviewCounts> countByItem(Language language, DeckCardType type) throws Exception {
        if (language == null || language.getId() == null) {
            return Map.of();
        }
        return getRepository().countByItem(currentUser, language, type);
    }

    @Override
    @CommonTxReadOnly
    public ReviewCounts count(Language language, LocalDate from, LocalDate to, boolean outside) throws Exception {
        if (language == null || language.getId() == null) {
            return ReviewCounts.NONE;
        }
        ZoneId zone = statisticsService.getClock().getZone();
        return getRepository().count(currentUser, language, Date.from(from.atStartOfDay(zone).toInstant()),
                Date.from(to.plusDays(1).atStartOfDay(zone).toInstant()), outside);
    }

    @Override
    @CommonTxReadOnly
    public List<ReviewRecord> findWrong(Language language, int days, int limit) throws Exception {
        if (language == null || language.getId() == null || limit <= 0) {
            return List.of();
        }
        ZoneId zone = statisticsService.getClock().getZone();
        LocalDate from = statisticsService.today().minusDays(Math.max(0, days - 1));
        return getRepository().findWrong(currentUser, language, Date.from(from.atStartOfDay(zone).toInstant()), limit);
    }
}
