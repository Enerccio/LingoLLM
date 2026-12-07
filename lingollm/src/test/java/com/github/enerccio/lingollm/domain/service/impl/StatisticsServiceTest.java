package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.DailyStatistic;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JapaneseWord;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JlptWords;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Joyo;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Kana;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.KanjiGlyph;
import com.github.enerccio.lingollm.ui.workspace.LoginStatistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The daily statistics count logins, lessons and the SRS changes of words, glyphs and grammar points, whichever way
 * they were saved.
 */
class StatisticsServiceTest extends LingoLLMTestBase {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 2);

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private WordService wordService;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private LanguageService languageService;

    private Clock originalClock;
    private Language language;

    @BeforeEach
    void profile() throws Exception {
        login();
        Language l = new Language();
        l.setLanguage(Languages.JAPANESE);
        language = languageService.save(l);
        originalClock = ((StatisticsServiceImpl) statisticsService).getClock();
        setDay(DAY);
    }

    @AfterEach
    void restoreClock() {
        ((StatisticsServiceImpl) statisticsService).setClock(originalClock);
    }

    private void setDay(LocalDate day) {
        ((StatisticsServiceImpl) statisticsService)
                .setClock(Clock.fixed(day.atTime(12, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC));
    }

    private DailyStatistic today() throws Exception {
        return statisticsService.lastDays(language, 1).getFirst();
    }

    @Test
    void srsChangesAreCountedWhenTheLevelChanges() throws Exception {
        Glyph kanji = KanjiGlyph.of(Joyo.getInstance().all().getFirst());
        kanji.setLanguage(language);
        kanji.setSrsLevel(SrsLevel.APPRENTICE_1);
        kanji = glyphService.save(kanji);
        // saved again with the same level: no change
        kanji.setReading("x");
        kanji = glyphService.save(kanji);
        // loaded again and changed
        Glyph loaded = glyphService.find(kanji.getId());
        loaded.setSrsLevel(SrsLevel.APPRENTICE_2);
        glyphService.save(loaded);
        // a default stored without a level (only its reading changed) is no SRS change
        Glyph kana = Kana.glyph(GlyphScript.HIRAGANA, Kana.of(GlyphScript.HIRAGANA).getFirst());
        kana.setLanguage(language);
        kana.setReading("a!");
        glyphService.save(kana);
        // a mass change of three kana
        List<Glyph> three = Kana.of(GlyphScript.HIRAGANA).stream().skip(1).limit(3)
                .map(def -> Kana.glyph(GlyphScript.HIRAGANA, def)).toList();
        glyphService.setSrsLevel(language, three, SrsLevel.GURU_1);

        Word word = JapaneseWord.of(JlptWords.getInstance().all().getFirst());
        word.setLanguage(language);
        word.setSrsLevel(SrsLevel.BURNED);
        wordService.save(word);

        Grammar grammar = new Grammar();
        grammar.setName("だ");
        grammar.setLanguage(language);
        grammar = grammarService.save(grammar);
        grammar.setSrsLevel(SrsLevel.MASTER);
        grammarService.save(grammar);

        DailyStatistic day = today();
        assertThat(day.getDay()).isEqualTo(DAY);
        assertThat(day.getGlyphSrsChanges()).isEqualTo(5);
        assertThat(day.getGlyphSrsChanges(GlyphScript.KANJI)).isEqualTo(2);
        assertThat(day.getGlyphSrsChanges(GlyphScript.HIRAGANA)).isEqualTo(3);
        assertThat(day.getWordSrsChanges()).isEqualTo(1);
        assertThat(day.getGrammarSrsChanges()).isEqualTo(1);
        assertThat(day.getSrsChanges()).isEqualTo(7);
        assertThat(statisticsService.findAllForUser(language)).hasSize(1);
    }

    @Test
    void loginsLessonsAndTheDaysOfAPeriod() throws Exception {
        LoginStatistics.record(statisticsService, language);
        statisticsService.recordLogin(language);
        statisticsService.recordLesson(language);
        setDay(DAY.plusDays(2));
        statisticsService.recordLogin(language);

        List<DailyStatistic> week = statisticsService.lastDays(language, 7);
        assertThat(week).hasSize(7);
        assertThat(week.getFirst().getDay()).isEqualTo(DAY.minusDays(4));
        assertThat(week.getLast().getDay()).isEqualTo(DAY.plusDays(2));
        assertThat(week).extracting(DailyStatistic::getLogins).containsExactly(0, 0, 0, 0, 2, 0, 1);
        assertThat(week).extracting(DailyStatistic::getLessons).containsExactly(0, 0, 0, 0, 1, 0, 0);

        // another profile has its own
        Language other = languageService.save(new Language());
        assertThat(statisticsService.lastDays(other, 7)).allSatisfy(day -> assertThat(day.getLogins()).isZero());
    }

    @Test
    void theStreakCountsTheDaysInARow() throws Exception {
        for (int i = 0; i < 3; i++) {
            setDay(DAY.plusDays(i));
            statisticsService.recordLogin(language);
        }
        assertThat(statisticsService.streak(language)).isEqualTo(3);
        // the next day before logging in: the streak up to yesterday still counts
        setDay(DAY.plusDays(3));
        assertThat(statisticsService.streak(language)).isEqualTo(3);
        // a day missed: no streak; a login starts a new one
        setDay(DAY.plusDays(4));
        assertThat(statisticsService.streak(language)).isZero();
        statisticsService.recordLogin(language);
        assertThat(statisticsService.streak(language)).isEqualTo(1);
    }

    @Test
    void answersOnWaniKaniOrBunproKeepTheStreak() throws Exception {
        setDay(DAY);
        statisticsService.recordLogin(language);
        // not opened on the next two days, but practised on WaniKani or Bunpro (a synchronization recorded it)
        statisticsService.recordOutsideReviews(language, Map.of(DAY.plusDays(1), 3, DAY.plusDays(2), 1));
        setDay(DAY.plusDays(2));
        assertThat(statisticsService.streak(language)).isEqualTo(3);
        assertThat(statisticsService.lastDays(language, 3)).extracting(DailyStatistic::getOutsideReviews)
                .containsExactly(0, 3, 1);
        // answers recorded later for the same day are added
        statisticsService.recordOutsideReviews(language, Map.of(DAY.plusDays(2), 2));
        assertThat(statisticsService.lastDays(language, 1).getFirst().getOutsideReviews()).isEqualTo(3);
    }

    @Test
    void deletingTheProfileDeletesItsStatistics() throws Exception {
        statisticsService.recordLogin(language);
        DailyStatistic row = statisticsService.findAllForUser(language).getFirst();

        languageService.delete(languageService.find(language.getId()), false);

        assertThat(statisticsService.find(row.getId()).isDeleted()).isTrue();
    }
}
