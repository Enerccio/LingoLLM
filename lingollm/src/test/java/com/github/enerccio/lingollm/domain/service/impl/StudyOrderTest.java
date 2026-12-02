package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The order of the cards of a study session: the due ones from the lowest level up, random within a level, then the
 * new ones the deck takes first, shuffled.
 */
class StudyOrderTest {

    private static final Instant NOW = Instant.parse("2026-12-02T12:00:00Z");

    private static SrsReview card(String name, SrsLevel level, Instant due) {
        Word word = new Word();
        word.setName(name);
        word.setSrsLevel(level);
        word.setNextReview(due == null ? null : Date.from(due));
        return new SrsReview(word, SrsDirection.FORWARD);
    }

    private static List<String> names(List<SrsReview> cards) {
        return cards.stream().map(card -> ((Word) card.item()).getName()).toList();
    }

    @Test
    void dueCardsGoByLevelAndTheSameLevelIsShuffled() {
        List<SrsReview> cards = new ArrayList<>();
        // reviewed together, so due seconds apart in the order they were added
        for (int i = 0; i < 20; i++) {
            cards.add(card("a" + i, SrsLevel.APPRENTICE_2, NOW.minus(Duration.ofSeconds(100 - i))));
        }
        cards.add(card("guru", SrsLevel.GURU_1, NOW.minus(Duration.ofDays(3))));
        cards.add(card("first", SrsLevel.APPRENTICE_1, NOW.minus(Duration.ofMinutes(1))));
        cards.add(card("later", SrsLevel.APPRENTICE_1, NOW.plus(Duration.ofHours(1))));

        StudyServiceImpl service = new StudyServiceImpl();
        Set<List<String>> orders = new HashSet<>();
        for (int seed = 0; seed < 5; seed++) {
            service.setRandom(new Random(seed));
            List<String> order = names(service.studyCards(cards, Date.from(NOW)));
            assertThat(order).hasSize(22).doesNotContain("later");
            assertThat(order.getFirst()).as("the lowest level first").isEqualTo("first");
            assertThat(order.getLast()).as("the highest level last, though the longest overdue").isEqualTo("guru");
            assertThat(order.subList(1, 21)).allMatch(name -> name.startsWith("a"));
            orders.add(order);
        }
        assertThat(orders).as("not the order the cards came in, and not always the same").hasSizeGreaterThan(1)
                .doesNotContain(names(cards.subList(0, 20)));
    }

    @Test
    void theFirstNewCardsAreTakenAndShuffled() {
        List<SrsReview> cards = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            cards.add(card("n" + i, SrsLevel.NONE, null));
        }
        cards.add(card("due", SrsLevel.APPRENTICE_3, NOW.minus(Duration.ofHours(1))));

        StudyServiceImpl service = new StudyServiceImpl();
        Set<List<String>> orders = new HashSet<>();
        for (int seed = 0; seed < 5; seed++) {
            service.setRandom(new Random(seed));
            List<String> session = names(service.sessionCards(cards, Date.from(NOW), 5));
            assertThat(session.getFirst()).isEqualTo("due");
            assertThat(session.subList(1, 6)).containsExactlyInAnyOrder("n0", "n1", "n2", "n3", "n4");
            orders.add(session);
        }
        assertThat(orders).hasSizeGreaterThan(1);
    }
}
