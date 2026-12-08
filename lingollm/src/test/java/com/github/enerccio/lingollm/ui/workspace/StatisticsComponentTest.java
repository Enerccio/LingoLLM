package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.DailyStatistic;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.languages.Japanese;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Joyo;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.KanjiGlyph;
import org.junit.jupiter.api.BeforeEach;
import com.github.enerccio.lingollm.domain.service.impl.StatisticsServiceImpl;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Statistics tab sums the period in tiles and lists the active days.
 */
class StatisticsComponentTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private GlyphService glyphService;

    private Language language;

    @BeforeEach
    void profile() throws Exception {
        login();
        Language l = new Language();
        l.setLanguage(Languages.JAPANESE);
        language = languageService.save(l);
    }

    @Test
    void showsTheActivityOfThePeriod() throws Exception {
        Japanese japanese = new Japanese(Languages.JAPANESE, null);
        japanese.setLanguage(language);
        StatisticsComponent tab = new StatisticsComponent(japanese);
        tab.create();
        assertThat(tab.shownDays()).isEmpty();
        assertThat(tab.tileValues()).containsExactly("0", "0", "0", "0", "0", "0", "-");

        statisticsService.recordLogin(language);
        statisticsService.recordLogin(language);
        Glyph kanji = KanjiGlyph.of(Joyo.getInstance().all().getFirst());
        kanji.setLanguage(language);
        kanji.setSrsLevel(SrsLevel.GURU_1);
        glyphService.save(kanji);

        tab.setPeriod(7);
        assertThat(tab.shownDays()).hasSize(1);
        DailyStatistic today = tab.shownDays().getFirst();
        assertThat(today.getLogins()).isEqualTo(2);
        assertThat(today.getGlyphSrsChanges(GlyphScript.KANJI)).isEqualTo(1);
        // days active, login streak, logins, lessons, SRS changes, reviews, right answers
        assertThat(tab.tileValues()).containsExactly("1", "1", "2", "0", "1", "0", "-");

        // several active days are several rows, each with a key of its own
        StatisticsServiceImpl impl = (StatisticsServiceImpl) statisticsService;
        Clock original = impl.getClock();
        try {
            for (int i = 1; i <= 2; i++) {
                impl.setClock(Clock.offset(original, Duration.ofDays(-i)));
                statisticsService.recordLogin(language);
            }
        } finally {
            impl.setClock(original);
        }
        tab.setPeriod(30);
        assertThat(tab.shownDays()).extracting(DailyStatistic::getDay).doesNotHaveDuplicates().hasSize(3);
        assertThat(tab.shownKeys()).doesNotHaveDuplicates().hasSize(3);
    }
}
