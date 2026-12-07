package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.StudyGrade;
import com.github.enerccio.lingollm.domain.collections.StudySet;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.model.impl.settings.UserSetting;
import com.github.enerccio.lingollm.domain.service.DeckCardService;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.collections.StudyOrder;
import com.github.enerccio.lingollm.domain.collections.StudyTieOrder;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.domain.service.dto.StudyCardOrder;
import com.github.enerccio.lingollm.domain.service.impl.StudyServiceImpl;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.impl.StatisticsServiceImpl;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.dialogs.StudyDialog;
import com.github.enerccio.lingollm.ui.lang.languages.Japanese;
import com.github.enerccio.lingollm.ui.workspace.StudyComponent.Batch;
import com.github.enerccio.lingollm.ui.workspace.StudyComponent.RepeatChoice;
import com.github.enerccio.llm.commons.domain.service.SettingService;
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
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Study tab lists the decks with what can be studied now; a session grades every card once by the learner's report
 * and shows a failed card again until it passes, as the deck, the profile or the user says.
 */
class StudyComponentTest extends LingoLLMTestBase {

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
    private StudyService studyService;

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private SettingService settingService;

    private Clock originalClock;
    private Language language;
    private Japanese japanese;
    private UI ui;

    @BeforeEach
    void profile() throws Exception {
        login();
        ui = new UI();
        UI.setCurrent(ui);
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
        ((StudyServiceImpl) studyService).setRandom(new Random());
        ((StatisticsServiceImpl) statisticsService).setClock(originalClock);
        UI.setCurrent(null);
    }

    /** The cards of a level (and the new ones) of a session in the order they come, not shuffled. */
    private void inOrder() {
        ((StudyServiceImpl) studyService).setRandom(new Random() {
            @Override
            public int nextInt(int bound) {
                return bound - 1;
            }
        });
    }

    private Word defaultWord(String name) {
        return japanese.getDefaultWords().stream().filter(word -> word.getName().equals(name)).findFirst()
                .orElseThrow();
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

    /** A word reviewed before (yesterday) whose next review is {@code next}. */
    private Word reviewed(String name, SrsLevel level, Instant next) throws Exception {
        Word word = stored(name, level, next);
        word.setLastReviewed(Date.from(NOON.minus(Duration.ofDays(1))));
        return wordService.save(word);
    }

    private Deck deck() throws Exception {
        Deck deck = new Deck();
        deck.setName("Words");
        deck.setLanguage(language);
        deck = deckService.save(deck);
        // 会う both ways (the reverse way is due at once), 青 forward (new); burned, later and unscheduled ones
        deckCardService.addItems(deck, List.of(defaultWord("会う")),
                List.of(SrsDirection.FORWARD, SrsDirection.REVERSE));
        deckCardService.addItems(deck, List.of(defaultWord("青"),
                stored("燃", SrsLevel.BURNED, null),
                stored("後", SrsLevel.GURU_1, NOON.plus(Duration.ofDays(2))),
                stored("知", SrsLevel.MASTER, null)), List.of(SrsDirection.FORWARD));
        return deck;
    }

    /** The batch of the deck (the first row is <i>All due cards</i>). */
    private static Batch deckBatch(StudyComponent study) {
        return study.shown().stream().filter(batch -> !batch.isAll()).findFirst().orElseThrow();
    }

    @Test
    void allDueCardsTakeTheProfilesDueItemsAndTheDecksAndNewCardsAreLimited() throws Exception {
        deck();
        // reviewed before and due again, on no deck
        reviewed("海", SrsLevel.APPRENTICE_2, NOON.minus(Duration.ofHours(1)));
        StudyComponent study = new StudyComponent(japanese);
        study.create();
        Batch all = study.shown().getFirst();
        assertThat(all.isAll()).isTrue();
        assertThat(all.deck().getName()).isEqualTo("All due cards");
        // review: 海; learn (never reviewed): 会う reverse (due at once), the unscheduled 知, new 会う and 青 forward
        assertThat(all.counts().review()).isEqualTo(1);
        assertThat(all.counts().learn()).isEqualTo(4);
        assertThat(deckBatch(study).counts().review()).isZero();
        assertThat(deckBatch(study).counts().learn()).isEqualTo(4);
        assertThat(studyService.newCardLimit(language)).isEqualTo(StudyService.DEFAULT_NEW_CARDS);

        study.setNewCards(1);
        assertThat(languageService.find(language.getId()).getStudyNewCards()).isEqualTo(1);
        assertThat(study.shown().getFirst().counts().learn()).isEqualTo(3);
        assertThat(deckBatch(study).counts().learn()).isEqualTo(3);
        StudyDialog dialog = study.studyDialog(study.shown().getFirst(), StudySet.LEARN);
        dialog.create();
        assertThat(dialog.getSession().remaining()).isEqualTo(3);
        assertThat(dialog.getSession().queue()).noneMatch(SrsReview::reviewed);
        dialog = study.studyDialog(study.shown().getFirst(), StudySet.REVIEW);
        dialog.create();
        assertThat(dialog.getSession().queue()).extracting(card -> ((Word) card.item()).getName())
                .containsExactly("海");

        study.setNewCards(0);
        assertThat(study.shown().getFirst().counts().learn()).isEqualTo(2);
        study.setNewCards(null);
        assertThat(studyService.newCardLimit(language)).isEqualTo(StudyService.DEFAULT_NEW_CARDS);
        assertThat(study.shown().getFirst().counts().learn()).isEqualTo(4);
    }

    @Test
    void aSessionGradesEveryCardOnceAndRepeatsTheFailedOnes() throws Exception {
        Deck deck = deck();
        StudyComponent study = new StudyComponent(japanese);
        study.create();
        study.setRandom(new Random(3));
        Batch batch = deckBatch(study);
        assertThat(batch.cards()).hasSize(6);
        // all never reviewed: 会う reverse, the unscheduled 知, new 会う and 青 forward
        assertThat(batch.counts().review()).isZero();
        assertThat(batch.counts().learn()).isEqualTo(4);
        assertThat(study.studyDialog(batch, StudySet.REVIEW)).isNull();

        StudyDialog dialog = study.studyDialog(batch, StudySet.LEARN);
        dialog.create();
        assertThat(dialog.getSession().isRepeatFailed()).isTrue();
        List<SrsReview> queue = dialog.getSession().queue();
        // the due ones first (lowest level first), then the new ones in random order
        assertThat(queue.subList(0, 2)).extracting(card -> ((Word) card.item()).getName()).containsExactly("会う", "知");
        assertThat(queue.subList(2, 4)).extracting(card -> ((Word) card.item()).getName())
                .containsExactlyInAnyOrder("会う", "青");
        assertThat(queue).extracting(SrsReview::direction).containsExactly(SrsDirection.REVERSE,
                SrsDirection.FORWARD, SrsDirection.FORWARD, SrsDirection.FORWARD);

        // the grades wait for the answer
        dialog.answer(StudyGrade.EASY);
        assertThat(dialog.getSession().remaining()).isEqualTo(4);

        dialog.showAnswer();
        dialog.answer(StudyGrade.FAIL);
        assertThat(dialog.getSession().remaining()).as("the failed card comes again").isEqualTo(4);
        // 知 hard, 会う normal, 青 easy; the failed 会う comes again among them and passes (normal)
        java.util.Map<String, StudyGrade> grades = new java.util.HashMap<>(java.util.Map.of(
                "知", StudyGrade.HARD, "会う", StudyGrade.NORMAL, "青", StudyGrade.EASY));
        int repeats = 0;
        while (!dialog.getSession().isFinished()) {
            dialog.showAnswer();
            if (dialog.getSession().isRepeat()) {
                repeats++;
                dialog.answer(StudyGrade.NORMAL);
            } else {
                dialog.answer(grades.remove(((Word) dialog.getSession().current().item()).getName()));
            }
        }
        assertThat(repeats).isEqualTo(1);
        assertThat(grades).isEmpty();
        assertThat(dialog.getSession().getStudied()).isEqualTo(4);
        assertThat(dialog.getSession().getFailed()).isEqualTo(1);

        Word meet = wordService.findByNames(language, List.of("会う")).getFirst();
        assertThat(meet.getReverseSrsLevel()).as("failed, passing it later keeps it").isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(meet.getReverseNextReview()).hasSameTimeAs(Date.from(NOON.plus(Duration.ofHours(4))));
        assertThat(meet.getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(wordService.findByNames(language, List.of("知")).getFirst().getSrsLevel())
                .isEqualTo(SrsLevel.MASTER);
        assertThat(wordService.findByNames(language, List.of("青")).getFirst().getSrsLevel())
                .isEqualTo(SrsLevel.APPRENTICE_2);
        assertThat(wordService.findByNames(language, List.of("会う"))).as("stored once").hasSize(1);

        // everything is scheduled later now
        study.refresh();
        assertThat(deckBatch(study).counts().total()).isZero();
        assertThat(study.studyDialog(deckBatch(study), StudySet.LEARN)).isNull();
    }

    @Test
    void repeatingFailedCardsIsTheDecksTheProfilesOrTheUsersChoice() throws Exception {
        Deck deck = deck();
        StudyComponent study = new StudyComponent(japanese);
        study.create();
        assertThat(studyService.isRepeatFailed(deck)).as("yes when nobody says").isTrue();

        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setStudyRepeatFailed(false);
        settingService.save(setting);
        assertThat(studyService.isRepeatFailed(deck)).isFalse();

        Language profile = languageService.find(language.getId());
        profile.setStudyRepeatFailed(true);
        languageService.save(profile);
        assertThat(studyService.isRepeatFailed(deck)).isTrue();
        assertThat(studyService.isRepeatFailedByDefault(language)).isTrue();
        assertThat(studyService.isRepeatFailedByDefault(null)).isFalse();

        study.setRepeat(deck, RepeatChoice.NO);
        assertThat(deckService.find(deck.getId()).getRepeatFailed()).isFalse();
        assertThat(studyService.isRepeatFailed(deck)).isFalse();
        study.refresh();
        StudyDialog dialog = study.studyDialog(deckBatch(study), StudySet.LEARN);
        dialog.create();
        assertThat(dialog.getSession().isRepeatFailed()).isFalse();

        study.setRepeat(deck, RepeatChoice.DEFAULT);
        assertThat(deckService.find(deck.getId()).getRepeatFailed()).isNull();
        assertThat(studyService.isRepeatFailed(deck)).isTrue();
    }

    @Test
    void theOrderIsKeptOnTheDeckAndForAllDueCardsOnTheProfile() throws Exception {
        Deck deck = deck();
        StudyComponent study = new StudyComponent(japanese);
        study.create();
        study.setOrder(deckBatch(study), new StudyCardOrder(StudyOrder.MOST_NEEDED, StudyTieOrder.MOST_FAILED));
        Deck stored = deckService.find(deck.getId());
        assertThat(StudyCardOrder.of(stored)).isEqualTo(new StudyCardOrder(StudyOrder.MOST_NEEDED,
                StudyTieOrder.MOST_FAILED));

        study.setOrder(study.allBatch(), new StudyCardOrder(StudyOrder.INSERTION, StudyTieOrder.RANDOM));
        assertThat(StudyCardOrder.of(languageService.find(language.getId())).order()).isEqualTo(StudyOrder.INSERTION);
        assertThat(StudyCardOrder.of(deckService.find(deck.getId())).order()).as("the deck keeps its own")
                .isEqualTo(StudyOrder.MOST_NEEDED);

        // the order added: the due cards as the deck has them, then the new ones
        StudyDialog dialog = study.studyDialog(deckBatch(study), StudySet.LEARN);
        assertThat(dialog).isNotNull();
        study.setOrder(deckBatch(study), new StudyCardOrder(StudyOrder.INSERTION, null));
        dialog = study.studyDialog(deckBatch(study), StudySet.LEARN);
        dialog.create();
        assertThat(dialog.getSession().queue()).extracting(card -> ((Word) card.item()).getName())
                .containsExactly("会う", "知", "会う", "青");
    }

    @Test
    void undoPutsTheLevelBack() throws Exception {
        // so 青 is the last
        inOrder();
        Deck deck = deck();
        StudyComponent study = new StudyComponent(japanese);
        study.create();
        StudyDialog dialog = study.studyDialog(deckBatch(study), StudySet.LEARN);
        dialog.create();

        // 会う reverse failed, then taken back: started (due now) and not learned again
        dialog.showAnswer();
        dialog.answer(StudyGrade.FAIL);
        Word meet = wordService.findByNames(language, List.of("会う")).getFirst();
        assertThat(meet.getReverseSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_1);
        dialog.undo();
        meet = wordService.findByNames(language, List.of("会う")).getFirst();
        assertThat(meet.getReverseSrsLevel()).isEqualTo(SrsLevel.NONE);
        assertThat(meet.getReverseNextReview()).hasSameTimeAs(Date.from(NOON));
        assertThat(meet.getReverseLastReviewed()).isNull();
        assertThat(dialog.getSession().remaining()).isEqualTo(4);
        assertThat(dialog.getSession().isRepeat()).isFalse();
        assertThat(dialog.isAnswerShown()).isFalse();

        // 知 keeps its unscheduled master level after an undo
        dialog.showAnswer();
        dialog.answer(StudyGrade.EASY);
        dialog.showAnswer();
        dialog.answer(StudyGrade.EASY);
        assertThat(wordService.findByNames(language, List.of("知")).getFirst().getSrsLevel())
                .isEqualTo(SrsLevel.BURNED);
        dialog.undo();
        Word know = wordService.findByNames(language, List.of("知")).getFirst();
        assertThat(know.getSrsLevel()).isEqualTo(SrsLevel.MASTER);
        assertThat(know.getNextReview()).isNull();

        // 知, 会う forward, then 青, a default stored by its grade: taken back and graded again, it is stored once
        for (int i = 0; i < 3; i++) {
            dialog.showAnswer();
            dialog.answer(StudyGrade.NORMAL);
        }
        assertThat(dialog.getSession().isFinished()).isTrue();
        dialog.undo();
        assertThat(wordService.findByNames(language, List.of("青")).getFirst().getSrsLevel()).isEqualTo(SrsLevel.NONE);
        dialog.showAnswer();
        dialog.answer(StudyGrade.HARD);
        assertThat(wordService.findByNames(language, List.of("青"))).hasSize(1)
                .first().satisfies(word -> assertThat(word.getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_1));
    }

    @Test
    void aCopyHasItsOwnProgressAndLeavesItsItemAlone() throws Exception {
        inOrder();
        Word burned = stored("燃", SrsLevel.BURNED, null);
        Word due = stored("海", SrsLevel.APPRENTICE_2, NOON.minus(Duration.ofHours(1)));
        Deck deck = new Deck();
        deck.setName("Copies");
        deck.setLanguage(language);
        deck = deckService.save(deck);
        assertThat(deckCardService.addItems(deck, List.of(burned, due), List.of(SrsDirection.FORWARD), true))
                .isEqualTo(2);
        assertThat(deckCardService.findByDeck(deck)).allMatch(card -> card.isOwnProgress()
                && card.getOwnLevel() == SrsLevel.NONE && card.getOwnNextReview() == null);

        StudyComponent study = new StudyComponent(japanese);
        study.create();
        Batch batch = deckBatch(study);
        // both copies are new: the burned item is studied again, the due one is not due on the deck
        assertThat(batch.counts().learn()).isEqualTo(2);
        assertThat(batch.counts().review()).isZero();
        // all due cards: the due item itself and the two copies
        assertThat(study.shown().getFirst().counts().total()).isEqualTo(3);

        StudyDialog dialog = study.studyDialog(batch, StudySet.LEARN);
        dialog.create();
        assertThat(dialog.getSession().queue()).extracting(card -> ((Word) card.item()).getName())
                .containsExactly("燃", "海");
        dialog.showAnswer();
        dialog.answer(StudyGrade.EASY);
        dialog.showAnswer();
        dialog.answer(StudyGrade.FAIL);

        List<com.github.enerccio.lingollm.domain.model.impl.DeckCard> cards = deckCardService.findByDeck(deck);
        assertThat(cards.get(0).getOwnLevel()).isEqualTo(SrsLevel.APPRENTICE_2);
        assertThat(cards.get(0).getOwnNextReview()).isNotNull();
        assertThat(cards.get(1).getOwnLevel()).isEqualTo(SrsLevel.APPRENTICE_1);
        // the items keep their own levels and schedules
        Word burnedAgain = wordService.find(burned.getId());
        assertThat(burnedAgain.getSrsLevel()).isEqualTo(SrsLevel.BURNED);
        assertThat(burnedAgain.getNextReview()).isNull();
        Word dueAgain = wordService.find(due.getId());
        assertThat(dueAgain.getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_2);
        assertThat(dueAgain.getNextReview()).hasSameTimeAs(Date.from(NOON.minus(Duration.ofHours(1))));

        // the failed copy comes again; an undo puts the copy back
        dialog.showAnswer();
        dialog.answer(StudyGrade.NORMAL);
        dialog.undo();
        dialog.undo();
        assertThat(deckCardService.findByDeck(deck).get(1).getOwnLevel()).isEqualTo(SrsLevel.NONE);
        assertThat(deckCardService.findByDeck(deck).get(1).getOwnNextReview()).isNull();
        assertThat(wordService.find(due.getId()).getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_2);
    }

    @Test
    void aGradedItemMovesFromLearningToReviewsAndAnUndoMovesItBack() throws Exception {
        Deck deck = new Deck();
        deck.setName("Split");
        deck.setLanguage(language);
        deck = deckService.save(deck);
        Word sea = reviewed("海", SrsLevel.APPRENTICE_2, NOON.minus(Duration.ofHours(1)));
        // started by a lesson (due now) but never answered
        Word now = stored("今", SrsLevel.NONE, NOON);
        deckCardService.addItems(deck, List.of(sea, now, defaultWord("青")), List.of(SrsDirection.FORWARD));
        StudyComponent study = new StudyComponent(japanese);
        study.create();
        assertThat(deckBatch(study).counts()).isEqualTo(new StudyService.StudyCounts(1, 2));

        StudyDialog learn = study.studyDialog(deckBatch(study), StudySet.LEARN);
        learn.create();
        assertThat(learn.getHeaderTitle()).isEqualTo("Split · Learn new items");
        assertThat(learn.getSession().queue()).extracting(card -> ((Word) card.item()).getName())
                .containsExactly("今", "青");
        learn.showAnswer();
        learn.answer(StudyGrade.NORMAL);
        Word answered = wordService.find(now.getId());
        assertThat(answered.getLastReviewed()).hasSameTimeAs(Date.from(NOON));
        // reviewed now, due later: in neither set
        study.refresh();
        assertThat(deckBatch(study).counts()).isEqualTo(new StudyService.StudyCounts(1, 1));

        // due again: a review
        ((StatisticsServiceImpl) statisticsService).setClock(Clock.fixed(NOON.plus(Duration.ofDays(1)), ZoneOffset.UTC));
        study.refresh();
        assertThat(deckBatch(study).counts()).isEqualTo(new StudyService.StudyCounts(2, 1));
        StudyDialog review = study.studyDialog(deckBatch(study), StudySet.REVIEW);
        review.create();
        assertThat(review.getSession().queue()).extracting(card -> ((Word) card.item()).getName())
                .containsExactlyInAnyOrder("海", "今");
        ((StatisticsServiceImpl) statisticsService).setClock(Clock.fixed(NOON, ZoneOffset.UTC));

        // taken back: never reviewed again
        learn.undo();
        assertThat(wordService.find(now.getId()).getLastReviewed()).isNull();
        study.refresh();
        assertThat(deckBatch(study).counts()).isEqualTo(new StudyService.StudyCounts(1, 2));
    }
}
