package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonItemService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.dto.LessonItemRequest;
import com.github.enerccio.lingollm.domain.service.dto.LessonItems;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Kana;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Reviews schedule the next one, and a lesson gets new, due and known items chosen by their SRS levels. */
class LessonItemServiceTest extends LingoLLMTestBase {

    private static final Instant NOON = Instant.parse("2026-11-02T12:00:00Z");

    @Autowired
    private LessonItemService lessonItemService;

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private WordService wordService;

    @Autowired
    private GlyphService glyphService;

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
        originalClock = statisticsService.getClock();
        setNow(NOON);
    }

    @AfterEach
    void restoreClock() {
        ((StatisticsServiceImpl) statisticsService).setClock(originalClock);
    }

    private void setNow(Instant now) {
        ((StatisticsServiceImpl) statisticsService).setClock(Clock.fixed(now, ZoneOffset.UTC));
    }

    private static Word word(String name, CEFR level) {
        Word word = new Word();
        word.setName(name);
        word.setReading(name);
        word.setLevel(level);
        return word;
    }

    private Word stored(String name, SrsLevel srs, Instant nextReview) throws Exception {
        Word word = word(name, CEFR.A1);
        word.setLanguage(language);
        word.setSrsLevel(srs);
        word.setNextReview(nextReview == null ? null : Date.from(nextReview));
        return wordService.save(word);
    }

    private Grammar grammar(String name, CEFR level, SrsLevel srs) throws Exception {
        Grammar point = new Grammar();
        point.setName(name);
        point.setLevel(level);
        point.setSrsLevel(srs);
        point.setLanguage(language);
        return grammarService.save(point);
    }

    @Test
    void aReviewMovesTheLevelAndSchedulesTheNextOne() throws Exception {
        Word word = wordService.review(language, word("猫", CEFR.A1), true);
        assertThat(word.isStored()).isTrue();
        assertThat(word.getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(word.getLastReviewed()).isEqualTo(Date.from(NOON));
        assertThat(word.getNextReview()).isEqualTo(Date.from(NOON.plus(Duration.ofHours(4))));

        Word loaded = wordService.find(word.getId());
        assertThat(loaded.getNextReview().toInstant()).isEqualTo(NOON.plus(Duration.ofHours(4)));

        word.setSrsLevel(SrsLevel.MASTER);
        word = wordService.save(word);
        word = wordService.review(language, word, false);
        assertThat(word.getSrsLevel()).isEqualTo(SrsLevel.GURU_1);
        assertThat(word.getNextReview()).isEqualTo(Date.from(NOON.plus(Duration.ofDays(7))));

        word.setSrsLevel(SrsLevel.ENLIGHTENED);
        word = wordService.save(word);
        word = wordService.review(language, word, true);
        assertThat(word.getSrsLevel()).isEqualTo(SrsLevel.BURNED);
        assertThat(word.getNextReview()).isNull();
    }

    @Test
    void reviewsAreTheItemsDueByTheEndOfTodayLongestOverdueFirst() throws Exception {
        Word late = stored("遅い", SrsLevel.APPRENTICE_2, NOON.minus(Duration.ofDays(3)));
        Word tonight = stored("夜", SrsLevel.GURU_1, NOON.plus(Duration.ofHours(10)));
        stored("明日", SrsLevel.GURU_1, NOON.plus(Duration.ofDays(1)));
        stored("未定", SrsLevel.GURU_1, null);
        Grammar point = grammar("ば", CEFR.A2, SrsLevel.APPRENTICE_1);
        point.setNextReview(Date.from(NOON.minus(Duration.ofDays(1))));
        point = grammarService.save(point);
        Glyph kana = Kana.glyph(GlyphScript.HIRAGANA, Kana.of(GlyphScript.HIRAGANA).getFirst());
        kana.setLanguage(language);
        kana.setSrsLevel(SrsLevel.APPRENTICE_3);
        kana.setNextReview(Date.from(NOON.minus(Duration.ofHours(1))));
        kana = glyphService.save(kana);

        LessonItems items = lessonItemService.pick(language, List.of(), new LessonItemRequest(0, 0, 10, 0));
        assertThat(items.reviews()).extracting(SrsReview::item).containsExactly(late, point, kana, tonight);

        items = lessonItemService.pick(language, List.of(), new LessonItemRequest(0, 0, 2, 0));
        assertThat(items.reviews()).extracting(SrsReview::item).containsExactly(late, point);
    }

    @Test
    void newItemsAreTheNotLearnedOnesTheEasiestFirst() throws Exception {
        grammar("ので", CEFR.B1, SrsLevel.NONE);
        Grammar te = grammar("て", CEFR.A1, SrsLevel.NONE);
        grammar("だ", CEFR.A1, SrsLevel.GURU_1);
        Grammar kara = grammar("から", CEFR.A2, SrsLevel.NONE);

        List<Word> defaults = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            defaults.add(word("b" + i, CEFR.B1));
            defaults.add(word("a" + i, CEFR.A1));
        }
        Word known = word("a0", CEFR.A1);
        known.setLanguage(language);
        known.setSrsLevel(SrsLevel.APPRENTICE_1);
        wordService.save(known);

        LessonItems items = lessonItemService.pick(language, defaults, new LessonItemRequest(2, 5, 0, 0));
        assertThat(items.newGrammar()).containsExactly(te, kara);
        assertThat(items.newWords()).hasSize(5)
                .allSatisfy(word -> {
                    assertThat(word.getLevel()).isEqualTo(CEFR.A1);
                    assertThat(word.getSrsLevel()).isEqualTo(SrsLevel.NONE);
                })
                .extracting(Word::getName).doesNotContain("a0");
        // the same choice again
        assertThat(lessonItemService.pick(language, defaults, new LessonItemRequest(2, 5, 0, 0)).newWords())
                .isEqualTo(items.newWords());
    }

    @Test
    void knownWordsAreGuruOrAboveAndNotReviewed() throws Exception {
        Word due = stored("犬", SrsLevel.MASTER, NOON.minus(Duration.ofDays(1)));
        Word guru = stored("猫", SrsLevel.GURU_2, NOON.plus(Duration.ofDays(5)));
        Word burned = stored("水", SrsLevel.BURNED, null);
        stored("鳥", SrsLevel.APPRENTICE_4, null);

        LessonItems items = lessonItemService.pick(language, List.of(), new LessonItemRequest(0, 0, 10, 10));
        assertThat(items.reviews()).extracting(SrsReview::item).containsExactly((SrsEntity) due);
        assertThat(items.knownWords()).containsExactlyInAnyOrder(guru, burned);
        assertThat(items.isEmpty()).isFalse();

        LessonItems none = lessonItemService.pick(language, List.of(), new LessonItemRequest(0, 0, 0, 10));
        assertThat(none.knownWords()).containsExactlyInAnyOrder(due, guru, burned);
        assertThat(none.isEmpty()).isTrue();
    }
}
