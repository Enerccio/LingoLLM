package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.StudyGrade;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.ReviewRecord;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.DeckCardService;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.ReviewRecordService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.dto.ReviewCounts;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.dto.SrsState;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The review history: every graded answer (Study tab, lessons, random test, deck copies) is a {@link ReviewRecord};
 * taking an answer back deletes it; the history counts right and wrong answers per item and per period.
 */
class ReviewHistoryTest extends LingoLLMTestBase {

    @Autowired
    private ReviewRecordService reviewRecordService;

    @Autowired
    private StudyService studyService;

    @Autowired
    private WordService wordService;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private DeckService deckService;

    @Autowired
    private DeckCardService deckCardService;

    @Autowired
    private StatisticsService statisticsService;

    private Language language;
    private Clock originalClock;

    @BeforeEach
    void profile() throws Exception {
        login();
        originalClock = ((StatisticsServiceImpl) statisticsService).getClock();
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        l.setUserGrade(CEFR.A1);
        language = languageService.save(l);
    }

    @AfterEach
    void restoreClock() {
        ((StatisticsServiceImpl) statisticsService).setClock(originalClock);
    }

    private void day(String date) {
        ((StatisticsServiceImpl) statisticsService).setClock(Clock.fixed(Instant.parse(date + "T10:00:00Z"),
                ZoneId.of("UTC")));
    }

    private Word word(String name) throws Exception {
        Word word = new Word();
        word.setName(name);
        word.setReading("");
        word.setLanguage(language);
        return wordService.save(word);
    }

    @Test
    void everyGradedAnswerIsRecordedAndUndoDeletesIt() throws Exception {
        day("2026-12-01");
        Word katze = word("Katze");

        SrsReview first = studyService.grade(language, new SrsReview(katze, SrsDirection.FORWARD), StudyGrade.NORMAL);
        SrsState before = SrsState.of(first.item(), SrsDirection.FORWARD);
        SrsReview second = studyService.grade(language, first, StudyGrade.FAIL);

        List<ReviewRecord> records = reviewRecordService.findForItem(language, katze);
        assertThat(records).hasSize(2);
        ReviewRecord fail = records.getFirst();
        assertThat(fail.getItemType()).isEqualTo(DeckCardType.WORD);
        assertThat(fail.getItemId()).isEqualTo(katze.getId());
        assertThat(fail.getCopyId()).isNull();
        assertThat(fail.getDirection()).isEqualTo(SrsDirection.FORWARD);
        assertThat(fail.getGrade()).isEqualTo(StudyGrade.FAIL);
        assertThat(fail.isCorrect()).isFalse();
        assertThat(fail.getLevelBefore()).isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(fail.getLevelAfter()).isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(fail.getSource()).isEqualTo(ReviewSource.STUDY);
        assertThat(fail.getReviewed().getTime()).isEqualTo(Instant.parse("2026-12-01T10:00:00Z").toEpochMilli());
        ReviewRecord right = records.getLast();
        assertThat(right.isCorrect()).isTrue();
        assertThat(right.getLevelBefore()).isEqualTo(SrsLevel.NONE);
        assertThat(right.getLevelAfter()).isEqualTo(SrsLevel.APPRENTICE_1);

        // the failed answer taken back: its record goes, the other stays
        studyService.undo(language, second, before);
        assertThat(reviewRecordService.findForItem(language, katze)).extracting(ReviewRecord::getGrade)
                .containsExactly(StudyGrade.NORMAL);
    }

    @Test
    void lessonsAndTheRandomTestRecordWhereTheAnswerWasGiven() throws Exception {
        Word hund = word("Hund");
        Grammar weil = new Grammar();
        weil.setName("weil");
        weil.setLanguage(language);
        weil = grammarService.save(weil);

        wordService.review(language, hund, true, SrsDirection.REVERSE);
        grammarService.review(language, weil, false);
        studyService.grade(language, new SrsReview(hund, SrsDirection.FORWARD), StudyGrade.FAIL,
                ReviewSource.RANDOM_TEST);

        assertThat(reviewRecordService.findForItem(language, hund))
                .extracting(ReviewRecord::getSource, ReviewRecord::getDirection, ReviewRecord::isCorrect)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(ReviewSource.RANDOM_TEST, SrsDirection.FORWARD, false),
                        org.assertj.core.groups.Tuple.tuple(ReviewSource.LESSON, SrsDirection.REVERSE, true));
        ReviewRecord grammar = reviewRecordService.findForItem(language, weil).getFirst();
        assertThat(grammar.getItemType()).isEqualTo(DeckCardType.GRAMMAR);
        assertThat(grammar.getSource()).isEqualTo(ReviewSource.LESSON);
        assertThat(grammar.isCorrect()).isFalse();
    }

    @Test
    void aCopyIsRecordedOnItsCard() throws Exception {
        Word maus = word("Maus");
        Deck deck = new Deck();
        deck.setName("Failed");
        deck.setLanguage(language);
        deck = deckService.save(deck);
        deckCardService.addItems(deck, List.of(maus), List.of(SrsDirection.FORWARD), true);
        DeckCard card = deckCardService.findByDeck(deck).getFirst();

        SrsReview review = SrsReview.of(maus, card);
        SrsState before = new SrsState(SrsLevel.NONE, null, null);
        SrsReview graded = studyService.grade(language, review, StudyGrade.EASY);

        ReviewRecord record = reviewRecordService.findForItem(language, maus).getFirst();
        assertThat(record.getCopyId()).isEqualTo(card.getId());
        assertThat(record.getLevelBefore()).isEqualTo(SrsLevel.NONE);
        assertThat(record.getLevelAfter()).isEqualTo(SrsLevel.APPRENTICE_2);
        // the word itself was not reviewed
        assertThat(wordService.find(maus.getId()).getSrsLevel()).isEqualTo(SrsLevel.NONE);

        studyService.undo(language, graded, before);
        assertThat(reviewRecordService.findForItem(language, maus)).isEmpty();
    }

    @Test
    void rightAndWrongAnswersAreCountedPerItemAndPeriod() throws Exception {
        Word a = word("Apfel");
        Word b = word("Birne");
        day("2026-11-20");
        wordService.review(language, a, true);
        day("2026-11-30");
        wordService.review(language, a, false);
        wordService.review(language, a, true);
        day("2026-12-01");
        wordService.review(language, b, false);

        assertThat(reviewRecordService.countByItem(language, DeckCardType.WORD))
                .containsEntry(a.getId(), new ReviewCounts(2, 1))
                .containsEntry(b.getId(), new ReviewCounts(0, 1));
        assertThat(reviewRecordService.countByItem(language, DeckCardType.GRAMMAR)).isEmpty();
        ReviewCounts lastDays = reviewRecordService.count(language, LocalDate.parse("2026-11-30"),
                LocalDate.parse("2026-12-01"));
        assertThat(lastDays).isEqualTo(new ReviewCounts(1, 2));
        assertThat(lastDays.percentRight()).isEqualTo(33);
        assertThat(reviewRecordService.count(language, LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-31")))
                .isEqualTo(ReviewCounts.NONE);
        assertThat(ReviewCounts.NONE.percentRight()).isEqualTo(-1);
    }

    @Test
    void deletingTheProfileDeletesItsHistory() throws Exception {
        Word a = word("Apfel");
        wordService.review(language, a, true);

        languageService.delete(language, false);

        assertThat(reviewRecordService.findForItem(language, a)).isEmpty();
    }
}
