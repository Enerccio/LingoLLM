package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.DailyStatistic;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.repository.DailyStatisticRepository;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class StatisticsServiceImpl extends LanguageBoundServiceImpl<DailyStatistic, DailyStatisticRepository>
        implements StatisticsService {

    @Autowired
    private LanguageService languageService;

    private Clock clock = Clock.systemDefaultZone();

    @Override
    public LocalDate today() {
        return LocalDate.now(clock);
    }

    @Override
    @CommonTx
    public void recordLogin(Language language) throws Exception {
        record(language, day -> day.setLogins(day.getLogins() + 1));
    }

    @Override
    @CommonTx
    public void recordLesson(Language language) throws Exception {
        record(language, day -> day.setLessons(day.getLessons() + 1));
    }

    @Override
    @CommonTx
    public void recordSrsChange(SrsEntity entity) throws Exception {
        Consumer<DailyStatistic> change = switch (entity) {
            case Word _ -> day -> day.setWordSrsChanges(day.getWordSrsChanges() + 1);
            case Grammar _ -> day -> day.setGrammarSrsChanges(day.getGrammarSrsChanges() + 1);
            case Glyph glyph -> day -> {
                day.setGlyphSrsChanges(day.getGlyphSrsChanges() + 1);
                if (glyph.getScript() != null) {
                    day.setGlyphSrsChanges(glyph.getScript(), day.getGlyphSrsChanges(glyph.getScript()) + 1);
                }
            };
            default -> null;
        };
        if (change != null) {
            record(entity.getLanguage(), change);
        }
    }

    @Override
    @CommonTx
    public void recordOutsideReviews(Language language, Map<LocalDate, Integer> days) throws Exception {
        for (Map.Entry<LocalDate, Integer> entry : days.entrySet()) {
            int reviews = entry.getValue() == null ? 0 : entry.getValue();
            if (entry.getKey() != null && reviews > 0) {
                record(language, entry.getKey(), day -> day.setOutsideReviews(day.getOutsideReviews() + reviews));
            }
        }
    }

    /** Changes the row of today of the profile (made when there is none). */
    private void record(Language language, Consumer<DailyStatistic> change) throws Exception {
        record(language, today(), change);
    }

    /** Changes the row of the day of the profile (made when there is none). */
    private void record(Language language, LocalDate date, Consumer<DailyStatistic> change) throws Exception {
        if (language == null || language.getId() == null) {
            return;
        }
        List<DailyStatistic> rows = getRepository().findDays(currentUser, language, date, date);
        DailyStatistic day;
        if (rows.isEmpty()) {
            day = new DailyStatistic();
            day.setDay(date);
            day.setLanguage(languageService.find(language.getId()));
        } else {
            day = rows.getFirst();
        }
        change.accept(day);
        save(day);
    }

    @Override
    @CommonTxReadOnly
    public List<DailyStatistic> lastDays(Language language, int days) throws Exception {
        LocalDate to = today();
        LocalDate from = to.minusDays(Math.max(1, days) - 1L);
        Map<LocalDate, DailyStatistic> byDay = new LinkedHashMap<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            DailyStatistic empty = new DailyStatistic();
            empty.setDay(day);
            byDay.put(day, empty);
        }
        if (language != null && language.getId() != null) {
            for (DailyStatistic row : getRepository().findDays(currentUser, language, from, to)) {
                byDay.get(row.getDay()).add(row);
            }
        }
        return new ArrayList<>(byDay.values());
    }

    @Override
    @CommonTxReadOnly
    public int streak(Language language) throws Exception {
        if (language == null || language.getId() == null) {
            return 0;
        }
        LocalDate expected = today();
        int streak = 0;
        for (LocalDate day : getRepository().findActiveDays(currentUser, language)) {
            if (day.isAfter(expected)) {
                continue;
            }
            if (streak == 0 && day.equals(expected.minusDays(1))) {
                // nothing done yet today: the streak up to yesterday still counts
                expected = day;
            }
            if (!day.equals(expected)) {
                break;
            }
            streak++;
            expected = expected.minusDays(1);
        }
        return streak;
    }

    /** The clock of the days (tests set a fixed one). */
    public void setClock(Clock clock) {
        this.clock = clock;
    }

    public Clock getClock() {
        return clock;
    }
}
