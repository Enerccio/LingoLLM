package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.model.LessonSection;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.ComplexTopicService;
import com.github.enerccio.lingollm.domain.service.dto.TopicStep;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** The pieces of {@link TopicGenerationServiceImpl} that need no model: the blocks, the split, the hour. */
class TopicSplitTest {

    @Test
    void blocksAreParagraphsAndHeadingsButNeverACodeBlock() {
        List<String> blocks = TopicGenerationServiceImpl.blocks(
                "Intro line\nstill intro\n\n## Heading\ntext\n### Next\n```\ncode\n\nmore code\n```\n\n\nEnd");
        assertThat(blocks).containsExactly("Intro line\nstill intro", "## Heading\ntext", "### Next\n```\ncode\n\nmore code\n```",
                "End");
    }

    @Test
    void sectionsTakeTheirBlocksAndItems() {
        List<String> blocks = List.of("a", "b", "c", "d");
        List<String> errors = new ArrayList<>();
        List<LessonSection> sections = TopicGenerationServiceImpl.sections(JsonParser.parseString(
                "{\"sections\": [{\"title\": \"One\", \"start\": 0, \"items\": [1]},"
                        + " {\"title\": \"Two\", \"start\": 3, \"items\": [0]}]}").getAsJsonObject(), blocks, 3, errors);
        assertThat(errors).isEmpty();
        assertThat(sections).containsExactly(new LessonSection("One", "a\n\nb\n\nc", List.of(1)),
                new LessonSection("Two", "d", List.of(0, 2)));
    }

    @Test
    void aWrongSplitIsExplained() {
        List<String> blocks = List.of("a", "b", "c", "d");
        List<String> errors = new ArrayList<>();
        TopicGenerationServiceImpl.sections(JsonParser.parseString(
                "{\"sections\": [{\"title\": \"\", \"start\": 1, \"items\": [0, 5]},"
                        + " {\"title\": \"Two\", \"start\": 4, \"items\": [0]}]}").getAsJsonObject(), blocks, 3, errors);
        assertThat(errors).containsExactly("/sections/0/title: must not be blank",
                "/sections/0/start: the first section starts with block 0",
                "/sections/0/items: there is no item 5",
                "/sections/1/start: must be after 1 and below 4",
                "/sections/1/items: item 0 is in two sections");

        errors.clear();
        TopicGenerationServiceImpl.sections(JsonParser.parseString(
                "{\"sections\": [{\"title\": \"One\", \"start\": 0, \"items\": []}]}").getAsJsonObject(), blocks, 3, errors);
        assertThat(errors).containsExactly("/sections: write 2 to 3 sections");
    }

    @Test
    void theOvernightHourHasAWindow() {
        Language profile = new Language();
        LocalDateTime day = LocalDateTime.of(2026, 12, 12, 0, 30);
        assertThat(TopicGenerationServiceImpl.isTime(profile, day.withHour(2))).isFalse();
        assertThat(TopicGenerationServiceImpl.isTime(profile, day.withHour(3))).isTrue();
        assertThat(TopicGenerationServiceImpl.isTime(profile, day.withHour(6))).isTrue();
        assertThat(TopicGenerationServiceImpl.isTime(profile, day.withHour(7))).isFalse();
        profile.setTopicHour(23);
        assertThat(TopicGenerationServiceImpl.isTime(profile, day.withHour(1))).isTrue();
        assertThat(TopicGenerationServiceImpl.isTime(profile, day.withHour(22))).isFalse();
        profile.setTopicsOvernight(false);
        assertThat(TopicGenerationServiceImpl.isTime(profile, day.withHour(23))).isFalse();
    }

    @Test
    void progressCountsTheLessonsNotWrittenYet() {
        List<TopicStep> steps = List.of(new TopicStep(TopicStep.Kind.PART, 0, 0),
                new TopicStep(TopicStep.Kind.EXERCISES, 0, 0), new TopicStep(TopicStep.Kind.PART, 0, 1),
                new TopicStep(TopicStep.Kind.EXERCISES, 0, 1), new TopicStep(TopicStep.Kind.WAITING, 1, 0));
        // 4 steps written, 2 more lessons of 4 steps each to come: 12 in all
        assertThat(ComplexTopicService.progress(steps, 3, 0)).isZero();
        assertThat(ComplexTopicService.progress(steps, 3, 2)).isCloseTo(2 / 12.0, within(1e-9));
        // waiting for the second lesson: a third of the way, not the end
        assertThat(ComplexTopicService.progress(steps, 3, 4)).isCloseTo(4 / 12.0, within(1e-9));
        assertThat(ComplexTopicService.progress(List.of(new TopicStep(TopicStep.Kind.PART, 0, 0),
                new TopicStep(TopicStep.Kind.DONE, 0, 0)), 1, 1)).isEqualTo(1);
    }
}
