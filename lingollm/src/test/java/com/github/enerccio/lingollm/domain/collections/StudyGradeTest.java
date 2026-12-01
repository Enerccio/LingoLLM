package com.github.enerccio.lingollm.domain.collections;

import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.dto.StudySession;
import com.github.enerccio.lingollm.domain.service.dto.StudySession.Answer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/** The self-reported grades of the Study tab and the queue of a session, with and without repeating failed cards. */
class StudyGradeTest {

    @Test
    void theGradesMoveTheLevel() {
        assertThat(StudyGrade.FAIL.apply(SrsLevel.MASTER)).isEqualTo(SrsLevel.GURU_1);
        assertThat(StudyGrade.FAIL.apply(SrsLevel.NONE)).isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(StudyGrade.HARD.apply(SrsLevel.GURU_2)).isEqualTo(SrsLevel.GURU_2);
        assertThat(StudyGrade.HARD.apply(SrsLevel.NONE)).isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(StudyGrade.NORMAL.apply(SrsLevel.APPRENTICE_4)).isEqualTo(SrsLevel.GURU_1);
        assertThat(StudyGrade.EASY.apply(SrsLevel.NONE)).isEqualTo(SrsLevel.APPRENTICE_2);
        assertThat(StudyGrade.EASY.apply(SrsLevel.ENLIGHTENED)).isEqualTo(SrsLevel.BURNED);
    }

    private static SrsReview card(String name) {
        Word word = new Word();
        word.setName(name);
        return new SrsReview(word, SrsDirection.FORWARD);
    }

    @Test
    void aFailedCardComesAgainUntilItPassesAndIsGradedOnce() {
        SrsReview a = card("a");
        SrsReview b = card("b");
        SrsReview c = card("c");
        StudySession session = new StudySession(List.of(a, b, c), true, new Random(1));
        assertThat(session.isRepeatFailed()).isTrue();

        Answer first = session.answer(StudyGrade.FAIL);
        assertThat(first.graded()).isTrue();
        assertThat(first.again()).isTrue();
        // two cards left, so it comes after both
        assertThat(session.queue()).containsExactly(b, c, a);

        assertThat(session.answer(StudyGrade.NORMAL).graded()).isTrue();
        assertThat(session.answer(StudyGrade.EASY).graded()).isTrue();
        assertThat(session.current()).isSameAs(a);
        assertThat(session.isRepeat()).isTrue();

        // failed again: again, still not graded
        Answer again = session.answer(StudyGrade.FAIL);
        assertThat(again.graded()).isFalse();
        assertThat(again.again()).isTrue();
        Answer passed = session.answer(StudyGrade.HARD);
        assertThat(passed.graded()).isFalse();
        assertThat(passed.again()).isFalse();

        assertThat(session.isFinished()).isTrue();
        assertThat(session.getStudied()).isEqualTo(3);
        assertThat(session.getFailed()).isEqualTo(1);
    }

    @Test
    void aFailedCardComesBackAtARandomGap() {
        List<SrsReview> cards = new java.util.ArrayList<>();
        for (int i = 0; i < 20; i++) {
            cards.add(card("c" + i));
        }
        for (int seed = 0; seed < 30; seed++) {
            StudySession session = new StudySession(cards, true, new Random(seed));
            SrsReview failed = session.current();
            session.answer(StudyGrade.FAIL);
            int position = session.queue().indexOf(failed);
            assertThat(position).isBetween(StudySession.MIN_GAP, StudySession.MAX_GAP);
        }
    }

    @Test
    void withoutRepeatingAFailedCardIsDone() {
        SrsReview a = card("a");
        StudySession session = new StudySession(List.of(a), false, new Random());
        Answer answer = session.answer(StudyGrade.FAIL);
        assertThat(answer.graded()).isTrue();
        assertThat(answer.again()).isFalse();
        assertThat(session.isFinished()).isTrue();
        assertThat(session.getFailed()).isEqualTo(1);
    }

    @Test
    void aSavedItemReplacesItsCardsBothWays() {
        Word word = new Word();
        word.setName("猫");
        SrsReview forward = new SrsReview(word, SrsDirection.FORWARD);
        SrsReview reverse = new SrsReview(word, SrsDirection.REVERSE);
        StudySession session = new StudySession(List.of(forward, reverse), true, new Random(0));
        session.answer(StudyGrade.FAIL);
        Word saved = new Word();
        saved.setName("猫");
        session.replace(word, saved);
        assertThat(session.queue()).extracting(SrsReview::item).allSatisfy(item -> assertThat(item).isSameAs(saved));
        assertThat(session.queue()).extracting(SrsReview::direction)
                .containsExactly(SrsDirection.REVERSE, SrsDirection.FORWARD);
        // the replaced card is still the failed one coming again
        session.answer(StudyGrade.NORMAL);
        assertThat(session.isRepeat()).isTrue();
    }

    @Test
    void answersAreTakenBackNewestFirst() {
        SrsReview a = card("a");
        SrsReview b = card("b");
        StudySession session = new StudySession(List.of(a, b), true, new Random(0));
        assertThat(session.canUndo()).isFalse();
        a.item().setSrsLevel(SrsLevel.GURU_1);

        Answer failed = session.answer(StudyGrade.FAIL);
        assertThat(failed.before().level()).isEqualTo(SrsLevel.GURU_1);
        session.answer(StudyGrade.NORMAL);
        assertThat(session.current()).isSameAs(a);
        assertThat(session.isRepeat()).isTrue();
        session.answer(StudyGrade.HARD);
        assertThat(session.isFinished()).isTrue();

        // the repeat of a: nothing to put back
        StudySession.Undone undone = session.undo();
        assertThat(undone.card()).isSameAs(a);
        assertThat(undone.graded()).isFalse();
        assertThat(undone.grade()).isEqualTo(StudyGrade.HARD);
        assertThat(session.current()).isSameAs(a);
        assertThat(session.isRepeat()).isTrue();

        undone = session.undo();
        assertThat(undone.card()).isSameAs(b);
        assertThat(undone.graded()).isTrue();
        assertThat(session.queue()).containsExactly(b, a);

        undone = session.undo();
        assertThat(undone.card()).isSameAs(a);
        assertThat(undone.before().level()).isEqualTo(SrsLevel.GURU_1);
        assertThat(session.queue()).containsExactly(a, b);
        assertThat(session.isRepeat()).isFalse();
        assertThat(session.getStudied()).isZero();
        assertThat(session.getFailed()).isZero();
        assertThat(session.canUndo()).isFalse();

        // answered differently now
        assertThat(session.answer(StudyGrade.EASY).again()).isFalse();
        assertThat(session.queue()).containsExactly(b);
    }
}
