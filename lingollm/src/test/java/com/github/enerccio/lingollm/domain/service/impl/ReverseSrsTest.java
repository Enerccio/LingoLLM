package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.model.LessonItemOutcome;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.LessonItemRef.Role;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.DeckCardService;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonItemService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgedQuestion;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.dto.LessonItemRequest;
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
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Words and glyphs are practised both ways: reading → writing has its own SRS level and schedule, started by a reverse
 * card of a deck, due in the lessons as reviews of their own and moved by them; the forward level (WaniKani's) stays.
 */
class ReverseSrsTest extends LingoLLMTestBase {

    private static final Instant NOON = Instant.parse("2026-11-02T12:00:00Z");

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private WordService wordService;

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private DeckService deckService;

    @Autowired
    private DeckCardService deckCardService;

    @Autowired
    private LessonItemService lessonItemService;

    @Autowired
    private LessonService lessonService;

    private Clock originalClock;
    private Language language;

    @BeforeEach
    void profile() throws Exception {
        login();
        Language l = new Language();
        l.setLanguage(Languages.JAPANESE);
        language = languageService.save(l);
        originalClock = statisticsService.getClock();
        ((StatisticsServiceImpl) statisticsService).setClock(Clock.fixed(NOON, ZoneOffset.UTC));
    }

    @AfterEach
    void restoreClock() {
        ((StatisticsServiceImpl) statisticsService).setClock(originalClock);
    }

    private static Word word(String name, String reading) {
        Word word = new Word();
        word.setName(name);
        word.setReading(reading);
        word.setLevel(CEFR.A1);
        word.setMeanings(List.of("meaning of " + name));
        return word;
    }

    private Word stored(String name, SrsLevel forward) throws Exception {
        Word word = word(name, name);
        word.setLanguage(language);
        word.setSrsLevel(forward);
        return wordService.save(word);
    }

    private Deck deck(String name) throws Exception {
        Deck deck = new Deck();
        deck.setName(name);
        deck.setLanguage(language);
        return deckService.save(deck);
    }

    @Test
    void aReverseReviewMovesOnlyTheReverseLevel() throws Exception {
        Word word = stored("猫", SrsLevel.MASTER);
        word = wordService.review(language, word, true, SrsDirection.REVERSE);
        assertThat(word.getSrsLevel()).isEqualTo(SrsLevel.MASTER);
        assertThat(word.getNextReview()).isNull();
        assertThat(word.getReverseSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(word.getReverseLastReviewed()).isEqualTo(Date.from(NOON));
        assertThat(word.getReverseNextReview()).isEqualTo(Date.from(NOON.plus(Duration.ofHours(4))));

        Word loaded = wordService.find(word.getId());
        assertThat(loaded.getReverseSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(loaded.getSrsLevel(SrsDirection.REVERSE)).isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(loaded.getSrsLevel(SrsDirection.FORWARD)).isEqualTo(SrsLevel.MASTER);

        // the forward review leaves the reverse level
        loaded = wordService.review(language, loaded, false);
        assertThat(loaded.getSrsLevel()).isEqualTo(SrsLevel.GURU_1);
        assertThat(loaded.getReverseSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_1);

        // a level that changed only reverse counts in the statistics
        int before = statisticsService.lastDays(language, 1).getLast().getWordSrsChanges();
        loaded.setReverseSrsLevel(SrsLevel.GURU_2);
        wordService.save(loaded);
        assertThat(statisticsService.lastDays(language, 1).getLast().getWordSrsChanges()).isEqualTo(before + 1);
    }

    @Test
    void startingTheReverseReviewsMakesTheItemDueOnce() throws Exception {
        // a default word: stored by the start
        Word started = wordService.startReviews(language, word("犬", "いぬ"), SrsDirection.REVERSE);
        assertThat(started.isStored()).isTrue();
        assertThat(started.getReverseSrsLevel()).isEqualTo(SrsLevel.NONE);
        assertThat(started.getReverseNextReview()).hasSameTimeAs(Date.from(NOON));
        assertThat(started.getNextReview()).isNull();

        // started already, or learned that way: left as it is
        Word reviewed = wordService.review(language, started, true, SrsDirection.REVERSE);
        Word again = wordService.startReviews(language, reviewed, SrsDirection.REVERSE);
        assertThat(again.getReverseNextReview()).hasSameTimeAs(reviewed.getReverseNextReview());

        // grammar has no reverse way
        Grammar point = new Grammar();
        point.setName("て");
        point.setLanguage(language);
        point = grammarService.save(point);
        assertThat(grammarService.startReviews(language, point, SrsDirection.REVERSE).getNextReview()).isNull();
        assertThat(point.isReversible()).isFalse();
        assertThat(point.getSrsLevel(SrsDirection.REVERSE)).isEqualTo(SrsLevel.NONE);
    }

    @Test
    void aLessonReviewsAnItemDueBothWaysTwice() throws Exception {
        Word word = stored("鳥", SrsLevel.GURU_1);
        word.setNextReview(Date.from(NOON.minus(Duration.ofHours(2))));
        word.setReverseSrsLevel(SrsLevel.APPRENTICE_2);
        word.setReverseNextReview(Date.from(NOON.minus(Duration.ofDays(1))));
        word = wordService.save(word);
        Glyph kana = Kana.glyph(GlyphScript.HIRAGANA, Kana.of(GlyphScript.HIRAGANA).getFirst());
        kana.setLanguage(language);
        kana.setReverseNextReview(Date.from(NOON.minus(Duration.ofHours(1))));
        kana = glyphService.save(kana);

        List<SrsReview> reviews = lessonItemService.pick(language, List.of(), new LessonItemRequest(0, 0, 10, 0))
                .reviews();
        // reverse a day overdue, forward two hours, the kana reverse an hour
        assertThat(reviews).extracting(SrsReview::item).containsExactly(word, word, kana);
        assertThat(reviews).extracting(SrsReview::direction)
                .containsExactly(SrsDirection.REVERSE, SrsDirection.FORWARD, SrsDirection.REVERSE);
    }

    @Test
    void aDeckGetsTheItemsOneWayOrBoth() throws Exception {
        Deck deck = deck("Both");
        Word cat = word("猫", "ねこ");
        Word known = stored("犬", SrsLevel.BURNED);
        Grammar point = new Grammar();
        point.setName("ている");
        point.setLanguage(language);
        point = grammarService.save(point);

        int added = deckCardService.addItems(deck, List.of(cat, known, point),
                List.of(SrsDirection.FORWARD, SrsDirection.REVERSE));
        assertThat(added).isEqualTo(5);
        List<DeckCard> cards = deckCardService.findByDeck(deck);
        assertThat(cards).extracting(DeckCard::getName).containsExactly("猫", "猫", "犬", "犬", "ている");
        assertThat(cards).extracting(DeckCard::getDirection).containsExactly(SrsDirection.FORWARD,
                SrsDirection.REVERSE, SrsDirection.FORWARD, SrsDirection.REVERSE, SrsDirection.FORWARD);
        assertThat(cards.getLast().getType()).isEqualTo(DeckCardType.GRAMMAR);
        assertThat(cards.get(1).getItemKey()).isEqualTo(cards.get(0).getKey());

        // the reverse cards started the reverse reviews; the burned word keeps its forward level
        Word storedCat = wordService.findByNames(language, List.of("猫")).getFirst();
        assertThat(storedCat.getReverseNextReview()).hasSameTimeAs(Date.from(NOON));
        Word storedDog = wordService.find(known.getId());
        assertThat(storedDog.getSrsLevel()).isEqualTo(SrsLevel.BURNED);
        assertThat(storedDog.getReverseNextReview()).hasSameTimeAs(Date.from(NOON));

        // nothing twice; one way more is a card more
        assertThat(deckCardService.addItems(deck, List.of(storedCat, point), List.of(SrsDirection.REVERSE)))
                .isZero();
        Deck forward = deck("Forward");
        assertThat(deckCardService.addItems(forward, List.of(word("鳥", "とり")), List.of(SrsDirection.FORWARD)))
                .isEqualTo(1);
        assertThat(wordService.findByNames(language, List.of("鳥"))).as("a forward card stores nothing").isEmpty();
        assertThat(deckCardService.addItems(forward, List.of(word("鳥", "とり")), List.of(SrsDirection.REVERSE)))
                .isEqualTo(1);
    }

    @Test
    void aLessonKeepsTheDirectionAndMovesTheLevelOfIt() throws Exception {
        Word word = stored("魚", SrsLevel.GURU_1);
        word.setReverseSrsLevel(SrsLevel.APPRENTICE_1);
        word = wordService.save(word);

        LessonItemRef reverse = LessonItemRef.of(word, Role.REVIEW, SrsDirection.REVERSE);
        LessonItemRef forward = LessonItemRef.of(word, Role.REVIEW);
        assertThat(reverse.describe()).contains("reverse way");
        assertThat(forward.describe()).doesNotContain("reverse");
        List<LessonGenerationServiceImpl.Exercise> exercises = LessonGenerationServiceImpl.exercises(
                Languages.JAPANESE, CEFR.A1, List.of(reverse, forward), List.<SrsEntity>of(word, word));
        assertThat(exercises.getFirst().notes()).contains("never the writing");

        Lesson lesson = new Lesson();
        lesson.setLanguage(language);
        lesson.setKind(LessonKind.DAILY);
        lesson.setDay(LocalDate.of(2026, 11, 2));
        lesson.setItems(List.of(reverse, forward));
        lesson.setQuestionItems(List.of(0, 1));
        lesson = lessonService.save(lesson);
        assertThat(lessonService.find(lesson.getId()).getItems()).containsExactly(reverse, forward);

        TestQuestion first = new TestQuestion();
        first.setOrdinal(0);
        TestQuestion second = new TestQuestion();
        second.setOrdinal(1);
        Lesson done = lessonService.complete(lesson, List.of(new JudgedQuestion(first, null, TestVerdict.CORRECT),
                new JudgedQuestion(second, null, TestVerdict.WRONG)), List.of());
        assertThat(done.getOutcomes()).containsExactly(
                new LessonItemOutcome(true, SrsLevel.APPRENTICE_1, SrsLevel.APPRENTICE_2),
                new LessonItemOutcome(false, SrsLevel.GURU_1, SrsLevel.APPRENTICE_3));
        Word loaded = wordService.find(word.getId());
        assertThat(loaded.getReverseSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_2);
        assertThat(loaded.getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_3);

        // a mistake is remembered with its way
        assertThat(lessonService.findMistakes(language, 10)).extracting(LessonItemRef::direction)
                .containsExactly(SrsDirection.FORWARD);
    }
}
