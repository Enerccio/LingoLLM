package com.github.enerccio.lingollm.domain.service.impl;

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
import com.github.enerccio.lingollm.domain.service.dto.ReviewCounts;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Map;

public class ReviewRecordServiceImpl extends LanguageBoundServiceImpl<ReviewRecord, ReviewRecordRepository>
        implements ReviewRecordService {

    @Autowired
    private StatisticsService statisticsService;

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
        return save(record);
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
    public ReviewCounts count(Language language, LocalDate from, LocalDate to) throws Exception {
        if (language == null || language.getId() == null) {
            return ReviewCounts.NONE;
        }
        ZoneId zone = statisticsService.getClock().getZone();
        return getRepository().count(currentUser, language, Date.from(from.atStartOfDay(zone).toInstant()),
                Date.from(to.plusDays(1).atStartOfDay(zone).toInstant()));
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
