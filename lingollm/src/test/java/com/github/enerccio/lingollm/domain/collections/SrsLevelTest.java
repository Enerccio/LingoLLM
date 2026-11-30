package com.github.enerccio.lingollm.domain.collections;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** The steps of the SRS levels after a review, as WaniKani takes them. */
class SrsLevelTest {

    @Test
    void aRightAnswerRaisesTheLevelByOneStage() {
        assertThat(SrsLevel.NONE.next()).isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(SrsLevel.APPRENTICE_4.next()).isEqualTo(SrsLevel.GURU_1);
        assertThat(SrsLevel.ENLIGHTENED.next()).isEqualTo(SrsLevel.BURNED);
        assertThat(SrsLevel.BURNED.next()).isEqualTo(SrsLevel.BURNED);
    }

    @Test
    void aWrongAnswerDropsApprenticeOneStageAndGuruAndAboveTwo() {
        assertThat(SrsLevel.NONE.afterMiss()).isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(SrsLevel.APPRENTICE_1.afterMiss()).isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(SrsLevel.APPRENTICE_3.afterMiss()).isEqualTo(SrsLevel.APPRENTICE_2);
        assertThat(SrsLevel.GURU_1.afterMiss()).isEqualTo(SrsLevel.APPRENTICE_3);
        assertThat(SrsLevel.MASTER.afterMiss()).isEqualTo(SrsLevel.GURU_1);
        assertThat(SrsLevel.BURNED.afterMiss()).isEqualTo(SrsLevel.MASTER);
    }

    @Test
    void onlyLearnedLevelsBelowBurnedHaveAnInterval() {
        assertThat(SrsLevel.NONE.getInterval()).isNull();
        assertThat(SrsLevel.BURNED.getInterval()).isNull();
        assertThat(SrsLevel.APPRENTICE_1.getInterval()).isEqualTo(Duration.ofHours(4));
        assertThat(SrsLevel.ENLIGHTENED.getInterval()).isEqualTo(Duration.ofDays(120));
    }
}
