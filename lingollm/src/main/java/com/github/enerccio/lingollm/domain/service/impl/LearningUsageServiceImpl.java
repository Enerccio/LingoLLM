package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.model.impl.DailyStatistic;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.LearningUsageRepository;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.LearningUsageService;
import com.github.enerccio.lingollm.domain.service.dto.DailyUsage;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class LearningUsageServiceImpl implements LearningUsageService {

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private User currentUser;

    private LearningUsageRepository repository;

    public void setRepository(LearningUsageRepository repository) {
        this.repository = repository;
    }

    @Override
    @CommonTxReadOnly
    public List<DailyUsage> lastDays(Language language, int days) throws Exception {
        if (days < 1 || days > MAX_DAYS) {
            throw new IllegalArgumentException("days must be 1 to " + MAX_DAYS);
        }
        LocalDate to = statisticsService.today();
        LocalDate from = to.minusDays(days - 1L);
        Map<LocalDate, DailyUsage> byDay = new LinkedHashMap<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            byDay.put(day, new DailyUsage(day));
        }
        if (language == null || language.getId() == null) {
            return new ArrayList<>(byDay.values());
        }

        for (DailyStatistic statistic : statisticsService.lastDays(language, days)) {
            DailyUsage usage = byDay.get(statistic.getDay());
            if (usage == null) {
                continue;
            }
            usage.setLogins(statistic.getLogins());
            usage.setLessons(statistic.getLessons());
            usage.setWordSrsChanges(statistic.getWordSrsChanges());
            usage.setGrammarSrsChanges(statistic.getGrammarSrsChanges());
            for (GlyphScript script : GlyphScript.values()) {
                usage.setGlyphSrsChanges(script, statistic.getGlyphSrsChanges(script));
            }
        }

        ZoneId zone = statisticsService.getClock().getZone();
        Date start = Date.from(from.atStartOfDay(zone).toInstant());
        Date end = Date.from(to.plusDays(1).atStartOfDay(zone).toInstant());
        for (LearningUsageRepository.Review review : repository.reviews(currentUser, language, start, end)) {
            DailyUsage usage = byDay.get(day(review.reviewed(), zone));
            if (usage != null) {
                usage.addReview(review.source(), review.type(), review.correct(), review.before(), review.after());
            }
        }
        count(repository.testsStarted(currentUser, language, start, end), byDay, zone, DailyUsage::addTest);
        count(repository.stories(currentUser, language, start, end), byDay, zone, DailyUsage::addStory);
        count(repository.learnerMessages(currentUser, language, start, end), byDay, zone, DailyUsage::addChatMessage);
        return new ArrayList<>(byDay.values());
    }

    private static void count(List<Date> dates, Map<LocalDate, DailyUsage> byDay, ZoneId zone,
                              Consumer<DailyUsage> add) {
        for (Date date : dates) {
            DailyUsage usage = byDay.get(day(date, zone));
            if (usage != null) {
                add.accept(usage);
            }
        }
    }

    private static LocalDate day(Date date, ZoneId zone) {
        return date == null ? null : date.toInstant().atZone(zone).toLocalDate();
    }
}
