package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.DashboardService;
import com.github.enerccio.lingollm.domain.service.DashboardService.ReviewForecast;
import com.github.enerccio.lingollm.domain.service.DeckCardService;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.impl.StatisticsServiceImpl;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.languages.Japanese;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Today tab comes first (the level tab, next to the tests, while the profile has no level), leads to what to do
 * next and forecasts the reviews of the next hours.
 */
class TodayComponentTest extends LingoLLMTestBase {

    private static final Instant NOON = Instant.parse("2026-11-02T12:00:00Z");

    @Autowired
    private LanguageService languageService;

    @Autowired
    private DeckService deckService;

    @Autowired
    private DeckCardService deckCardService;

    @Autowired
    private WordService wordService;

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private StatisticsService statisticsService;

    private Clock originalClock;
    private Language language;
    private Japanese japanese;

    @BeforeEach
    void profile() throws Exception {
        login();
        UI.setCurrent(new UI());
        Language l = new Language();
        l.setLanguage(Languages.JAPANESE);
        language = languageService.save(l);
        japanese = new Japanese(Languages.JAPANESE, null);
        japanese.setLanguage(language);
        originalClock = statisticsService.getClock();
        ((StatisticsServiceImpl) statisticsService).setClock(Clock.fixed(NOON, ZoneOffset.UTC));
    }

    @AfterEach
    void restore() {
        ((StatisticsServiceImpl) statisticsService).setClock(originalClock);
        UI.setCurrent(null);
    }

    private void graded() throws Exception {
        Language profile = languageService.find(language.getId());
        profile.setUserGrade(CEFR.A1);
        language = languageService.save(profile);
        japanese.setLanguage(language);
    }

    private Word stored(String name, SrsLevel level, Instant next) throws Exception {
        Word word = new Word();
        word.setName(name);
        word.setReading(name);
        word.setMeanings(List.of(name));
        word.setLanguage(language);
        word.setSrsLevel(level);
        word.setNextReview(next == null ? null : Date.from(next));
        return wordService.save(word);
    }

    @Test
    void todayComesFirstAndTheLevelTabNextToTheTestsLeadsUntilThereIsALevel() throws Exception {
        japanese.create();
        LanguageUIBase ui = japanese;
        List<LanguageUIComponent> tabs = ui.components();
        assertThat(tabs.subList(0, 6)).extracting(tab -> (Object) tab.getClass()).containsExactly(TodayComponent.class,
                LessonsComponent.class, StudyComponent.class, GradeUIComponent.class, TestsComponent.class,
                ExercisesComponent.class);
        assertThat(ui.selected()).isInstanceOf(GradeUIComponent.class);
        TodayComponent today = japanese.component(TodayComponent.class);
        assertThat(ui.isEnabled(today)).isFalse();
        assertThat(japanese.show(TodayComponent.class)).isSameAs(today);
        assertThat(ui.selected()).as("a frozen tab is not shown").isInstanceOf(GradeUIComponent.class);

        graded();
        japanese.profileSaved(language);
        assertThat(ui.isEnabled(today)).isTrue();
        japanese.show(TodayComponent.class);
        assertThat(ui.selected()).isSameAs(today);

        // a profile with its level starts on Today
        Japanese again = new Japanese(Languages.JAPANESE, null);
        again.setLanguage(language);
        again.create();
        assertThat(((LanguageUIBase) again).selected()).isInstanceOf(TodayComponent.class);
    }

    @Test
    void theProfileOpensOnTheTabItWasLeftOn() throws Exception {
        graded();
        japanese.setLanguage(language);
        japanese.create();
        japanese.show(WordsComponent.class);

        Japanese again = new Japanese(Languages.JAPANESE, null);
        again.setLanguage(languageService.find(language.getId()));
        again.create();
        assertThat(((LanguageUIBase) again).selected()).isInstanceOf(WordsComponent.class);

        // without a level the grade tab leads, whatever was left
        Language ungraded = new Language();
        ungraded.setLanguage(Languages.JAPANESE);
        ungraded.setViewSettings(languageService.find(language.getId()).getViewSettings());
        Japanese third = new Japanese(Languages.JAPANESE, null);
        third.setLanguage(ungraded);
        third.create();
        assertThat(((LanguageUIBase) third).selected()).isInstanceOf(GradeUIComponent.class);
    }

    @Test
    void theForecastCountsEachWayByTheHour() throws Exception {
        stored("今", SrsLevel.APPRENTICE_2, NOON.minus(Duration.ofHours(1)));
        stored("前", SrsLevel.APPRENTICE_3, NOON.plus(Duration.ofMinutes(90)));
        stored("後", SrsLevel.GURU_1, NOON.plus(Duration.ofDays(2)));
        stored("燃", SrsLevel.BURNED, null);
        Word both = stored("会", SrsLevel.APPRENTICE_4, NOON.plus(Duration.ofHours(1)));
        both.setReverseSrsLevel(SrsLevel.APPRENTICE_1);
        both.setReverseNextReview(Date.from(NOON));
        wordService.save(both);

        ReviewForecast forecast = dashboardService.forecast(language, Date.from(NOON), 24);
        assertThat(forecast.dueNow()).isEqualTo(1);
        assertThat(forecast.dueNowReverse()).as("due at the very moment").isEqualTo(1);
        assertThat(forecast.totalDueNow()).isEqualTo(2);
        assertThat(forecast.perHour()).hasSize(24);
        assertThat(forecast.perHour()[0]).as("(noon, 13:00]").isEqualTo(1);
        assertThat(forecast.perHour()[1]).isEqualTo(1);
        assertThat(java.util.Arrays.stream(forecast.perHour()).sum()).as("the guru one is in two days").isEqualTo(2);
        assertThat(forecast.nextReview()).hasSameTimeAs(Date.from(NOON.plus(Duration.ofHours(1))));

        assertThat(dashboardService.forecast(null, Date.from(NOON), 24).totalDueNow()).isZero();
    }

    @Test
    void theNextStepIsTheDeckThenTheLessonAndTheProgressCountsEachWay() throws Exception {
        graded();
        stored("今", SrsLevel.APPRENTICE_2, NOON.minus(Duration.ofHours(1)));
        stored("後", SrsLevel.GURU_1, NOON.plus(Duration.ofDays(2)));
        stored("燃", SrsLevel.BURNED, null);
        japanese.create();
        TodayComponent today = japanese.component(TodayComponent.class);
        today.refresh();
        assertThat(today.getBatches()).isEmpty();
        assertThat(today.getNextStep()).as("no lesson written today").isEqualTo("lesson");
        assertThat(today.getForecast().dueNow()).isEqualTo(1);

        TodayComponent.Progress words = today.getProgress().stream()
                .filter(row -> row.kind().equals("Words") && row.direction() == SrsDirection.FORWARD)
                .findFirst().orElseThrow();
        assertThat(words.groups().get(SrsLevel.APPRENTICE_1)).isGreaterThanOrEqualTo(1);
        assertThat(words.groups().get(SrsLevel.GURU_1)).isGreaterThanOrEqualTo(1);
        assertThat(words.groups().get(SrsLevel.BURNED)).isGreaterThanOrEqualTo(1);
        assertThat(words.learned()).isEqualTo(words.total() - words.groups().get(SrsLevel.NONE));
        assertThat(today.getProgress()).anySatisfy(row -> {
            assertThat(row.kind()).isEqualTo("Words");
            assertThat(row.direction()).isEqualTo(SrsDirection.REVERSE);
        });

        Deck deck = new Deck();
        deck.setName("Mine");
        deck.setLanguage(language);
        deck = deckService.save(deck);
        deckCardService.addItems(deck, wordService.findByNames(language, List.of("今")),
                List.of(SrsDirection.FORWARD));
        today.refresh();
        assertThat(today.getBatches()).hasSize(1);
        assertThat(today.getNextStep()).isEqualTo("study");
    }

    @Test
    void groupsJoinTheStages() {
        assertThat(TodayComponent.group(SrsLevel.APPRENTICE_3)).isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(TodayComponent.group(SrsLevel.GURU_2)).isEqualTo(SrsLevel.GURU_1);
        assertThat(TodayComponent.group(SrsLevel.MASTER)).isEqualTo(SrsLevel.MASTER);
        assertThat(TodayComponent.group(SrsLevel.NONE)).isEqualTo(SrsLevel.NONE);
    }
}
