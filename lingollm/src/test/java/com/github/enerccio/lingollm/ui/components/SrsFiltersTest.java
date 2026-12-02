package com.github.enerccio.lingollm.ui.components;

import com.github.enerccio.lingollm.domain.collections.ReviewAccuracy;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.SrsStage;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.dto.ReviewCounts;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The SRS filters: the stage of either way of a word, the share of right reviews. */
class SrsFiltersTest {

    private static Word word(long id, SrsLevel forward, SrsLevel reverse) {
        Word word = new Word();
        word.setId(id);
        word.setSrsLevel(forward);
        word.setSrsLevel(SrsDirection.REVERSE, reverse);
        return word;
    }

    @Test
    void stagesGroupTheLevels() {
        assertThat(SrsStage.of(SrsLevel.APPRENTICE_3)).isEqualTo(SrsStage.APPRENTICE);
        assertThat(SrsStage.of(SrsLevel.GURU_2)).isEqualTo(SrsStage.GURU);
        assertThat(SrsStage.of(null)).isEqualTo(SrsStage.NOT_LEARNED);
        assertThat(SrsStage.BURNED.contains(SrsLevel.BURNED)).isTrue();
        assertThat(SrsStage.MASTER.contains(SrsLevel.ENLIGHTENED)).isFalse();
    }

    @Test
    void aWordMatchesAStageEitherWayAndNotLearnedOnlyWhenNeitherWayIs() {
        Word forwardOnly = word(1, SrsLevel.GURU_1, SrsLevel.NONE);
        Word reverseOnly = word(2, SrsLevel.NONE, SrsLevel.APPRENTICE_1);
        Word none = word(3, SrsLevel.NONE, SrsLevel.NONE);
        var guru = SrsFilters.matcher(SrsStage.GURU, null, Map.of());
        assertThat(guru.test(forwardOnly)).isTrue();
        assertThat(guru.test(reverseOnly)).isFalse();
        var apprentice = SrsFilters.matcher(SrsStage.APPRENTICE, null, Map.of());
        assertThat(apprentice.test(reverseOnly)).isTrue();
        var notLearned = SrsFilters.matcher(SrsStage.NOT_LEARNED, null, Map.of());
        assertThat(notLearned.test(none)).isTrue();
        assertThat(notLearned.test(reverseOnly)).isFalse();

        // a grammar point is practised one way only
        Grammar grammar = new Grammar();
        grammar.setSrsLevel(SrsLevel.MASTER);
        assertThat(SrsFilters.matcher(SrsStage.MASTER, null, Map.of()).test(grammar)).isTrue();
    }

    @Test
    void theShareOfRightReviewsFilters() {
        Word bad = word(1, SrsLevel.APPRENTICE_2, SrsLevel.NONE);
        Word middling = word(2, SrsLevel.APPRENTICE_2, SrsLevel.NONE);
        Word good = word(3, SrsLevel.GURU_1, SrsLevel.NONE);
        Word never = word(4, SrsLevel.APPRENTICE_1, SrsLevel.NONE);
        Word unstored = new Word();
        Map<Long, ReviewCounts> counts = Map.of(1L, new ReviewCounts(1, 3), 2L, new ReviewCounts(7, 3),
                3L, new ReviewCounts(19, 1));

        assertThat(SrsFilters.matcher(null, ReviewAccuracy.BELOW_50, counts).test(bad)).isTrue();
        assertThat(SrsFilters.matcher(null, ReviewAccuracy.BELOW_50, counts).test(middling)).isFalse();
        assertThat(SrsFilters.matcher(null, ReviewAccuracy.BELOW_75, counts).test(middling)).isTrue();
        assertThat(SrsFilters.matcher(null, ReviewAccuracy.BELOW_90, counts).test(good)).isFalse();
        assertThat(SrsFilters.matcher(null, ReviewAccuracy.AT_LEAST_90, counts).test(good)).isTrue();
        assertThat(SrsFilters.matcher(null, ReviewAccuracy.BELOW_90, counts).test(never)).as("no reviews").isFalse();
        assertThat(SrsFilters.matcher(null, ReviewAccuracy.NOT_REVIEWED, counts).test(never)).isTrue();
        assertThat(SrsFilters.matcher(null, ReviewAccuracy.NOT_REVIEWED, counts).test(unstored)).isTrue();

        // both filters together
        assertThat(SrsFilters.matcher(SrsStage.GURU, ReviewAccuracy.BELOW_50, counts).test(bad)).isFalse();
        assertThat(SrsFilters.matcher(SrsStage.APPRENTICE, ReviewAccuracy.BELOW_50, counts).test(bad)).isTrue();
    }
}
