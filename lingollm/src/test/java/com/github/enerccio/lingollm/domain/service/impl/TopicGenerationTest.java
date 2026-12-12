package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.model.LessonSection;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.ComplexTopicService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.dto.TopicStep;
import com.github.enerccio.lingollm.domain.service.dto.TopicStep.Kind;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDateTime;
import java.util.List;

import static com.github.enerccio.lingollm.domain.service.impl.TopicFixture.EXPLANATION;
import static com.github.enerccio.lingollm.domain.service.impl.TopicFixture.enqueueLesson;
import static com.github.enerccio.lingollm.domain.service.impl.TopicFixture.enqueuePlan;
import static com.github.enerccio.lingollm.domain.service.impl.TopicFixture.enqueueSplit;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link TopicGenerationService}: the plan, then a lesson of the kind TOPIC split into sections; the next lessons on
 * request or overnight.
 */
class TopicGenerationTest extends LingoLLMTestBase {

    @Autowired
    private TopicGenerationService generationService;

    @Autowired
    private ComplexTopicService topicService;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private WordService wordService;

    @Autowired
    private GrammarService grammarService;

    private Language language;
    private List<Word> defaults;
    private AI ai;

    @BeforeEach
    void profile() throws Exception {
        login();
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        l.setUserGrade(CEFR.A2);
        language = languageService.save(l);
        defaults = TopicFixture.items(language, grammarService, wordService);
        ai = createAI();
    }

    private ComplexTopic createTopic() throws Exception {
        enqueuePlan(llm, "Rainy days", "Why it rains", "At home", "Going out");
        enqueueLesson(llm, "Weil and the house", EXPLANATION);
        enqueueSplit(llm, new Object[]{"Weil", 0, 0}, new Object[]{"The house", 2, 1});
        TopicFixture.Collect collect = new TopicFixture.Collect();
        generationService.create(language, ai, "  talking about   rainy days ", 3, defaults, collect);
        ComplexTopic topic = collect.await();
        assertThat(collect.events).containsExactly("planned Rainy days");
        return topic;
    }

    @Test
    void theTopicIsPlannedAndItsFirstLessonWrittenAndSplit() throws Exception {
        ComplexTopic topic = createTopic();

        assertThat(llm.getCompletionRequests()).hasSize(4);
        String plan = llm.getCompletionRequests().get(0).getPromptText();
        assertThat(plan).contains("learner of German at the CEFR level A2")
                .contains("talking about rainy days")
                .contains("exactly 3 lesson(s)")
                .contains("weil")
                .doesNotContain("{{").doesNotContain("rejected");
        String explanation = llm.getCompletionRequests().get(1).getPromptText();
        assertThat(explanation).contains("This is lesson 1 of 3 of the course \"Rainy days\"")
                .contains("Teaches Why it rains.");
        String split = llm.getCompletionRequests().get(3).getPromptText();
        assertThat(split).contains("lesson titled \"Weil and the house\"")
                .contains("[0]\n## weil")
                .contains("[3]\nReview: Katze")
                .contains("0. the grammar point weil: because")
                .contains("2. the word Katze")
                .doesNotContain("{{");

        ComplexTopic loaded = topicService.find(topic.getId());
        assertThat(loaded.getTitle()).isEqualTo("Rainy days");
        assertThat(loaded.getFocus()).isEqualTo("talking about rainy days");
        assertThat(loaded.getParts()).extracting(ComplexTopic.Part::title)
                .containsExactly("Why it rains", "At home", "Going out");
        assertThat(loaded.getError()).isNull();
        assertThat(loaded.getStep()).isZero();

        List<Lesson> lessons = topicService.findLessons(loaded);
        assertThat(lessons).hasSize(3);
        assertThat(lessons.get(1)).isNull();
        Lesson lesson = lessons.getFirst();
        assertThat(lesson.getKind()).isEqualTo(LessonKind.TOPIC);
        assertThat(lesson.getTopicPart()).isZero();
        assertThat(lesson.getQuestionItems()).containsExactly(0, 0, 1, 2);
        List<LessonSection> sections = lesson.getSections();
        assertThat(sections).extracting(LessonSection::title).containsExactly("Weil", "The house");
        assertThat(sections.get(0).text()).isEqualTo("## weil\nIch bleibe, weil es regnet.\n\nMore about weil.");
        assertThat(sections.get(1).text()).isEqualTo("## Haus\nDas Haus ist groß.\n\nReview: Katze");
        // the review nobody named goes to the last section
        assertThat(sections.get(1).items()).containsExactly(1, 2);
        // a topic lesson is not today's lesson
        assertThat(lessonService.findToday(language)).isNull();

        List<TopicStep> steps = ComplexTopicService.steps(loaded, lessons);
        assertThat(steps).containsExactly(new TopicStep(Kind.PART, 0, 0), new TopicStep(Kind.EXERCISES, 0, 0),
                new TopicStep(Kind.PART, 0, 1), new TopicStep(Kind.EXERCISES, 0, 1), new TopicStep(Kind.WAITING, 1, 0));
        assertThat(ComplexTopicService.questionsOf(lesson, 0)).containsExactly(0, 1);
        assertThat(ComplexTopicService.questionsOf(lesson, 1)).containsExactly(2, 3);
        assertThat(ComplexTopicService.finishesLesson(steps, 1)).isFalse();
        assertThat(ComplexTopicService.finishesLesson(steps, 3)).isTrue();
        assertThat(TopicGenerationService.needsLesson(loaded, lessons)).isFalse();
    }

    @Test
    void aPlanWithTheWrongNumberOfLessonsIsAskedForAgain() throws Exception {
        enqueuePlan(llm, "Rainy days", "Only one");
        enqueuePlan(llm, "Rainy days", "Why it rains", "At home");
        enqueueLesson(llm, "Weil", "## weil\nShort.");
        TopicFixture.Collect collect = new TopicFixture.Collect();
        generationService.create(language, ai, "rain", 2, defaults, collect);
        ComplexTopic topic = collect.await();

        assertThat(llm.getCompletionRequests().get(1).getPromptText()).contains("rejected")
                .contains("at least 2 items");
        assertThat(topic.getParts()).hasSize(2);
        // a short lesson is one section: no request to split it
        assertThat(llm.getCompletionRequests()).hasSize(4);
        Lesson lesson = topicService.findLessons(topic).getFirst();
        assertThat(lesson.getSections()).hasSize(1);
        assertThat(lesson.getSections().getFirst().items()).containsExactly(0, 1, 2);
    }

    @Test
    void aSplitRejectedThreeTimesLeavesTheLessonWhole() throws Exception {
        enqueuePlan(llm, "Rainy days", "Why it rains");
        enqueueLesson(llm, "Weil and the house", EXPLANATION);
        for (int i = 0; i < TopicGenerationService.MAX_ATTEMPTS; i++) {
            // the second section starts before the first
            enqueueSplit(llm, new Object[]{"Weil", 0, 0}, new Object[]{"The house", 0, 1});
        }
        TopicFixture.Collect collect = new TopicFixture.Collect();
        generationService.create(language, ai, "rain", 1, defaults, collect);
        ComplexTopic topic = collect.await();

        assertThat(llm.getCompletionRequests()).hasSize(3 + TopicGenerationService.MAX_ATTEMPTS);
        assertThat(llm.getCompletionRequests().get(4).getPromptText()).contains("/sections/1/start");
        Lesson lesson = topicService.findLessons(topic).getFirst();
        assertThat(lesson.getSections()).hasSize(1);
        assertThat(lesson.getSections().getFirst().text()).isEqualTo(EXPLANATION);
    }

    @Test
    void theNextLessonIsWrittenOnRequestAboutItsPartOfThePlan() throws Exception {
        ComplexTopic topic = createTopic();
        TopicFixture.enqueueLaterLesson(llm, "At home", "## Zu Hause\nShort.");
        TopicFixture.Collect collect = new TopicFixture.Collect();
        generationService.writeNext(topic, ai, defaults, collect);
        ComplexTopic written = collect.await();

        assertThat(llm.getCompletionRequests().get(4).getPromptText())
                .contains("This is lesson 2 of 3")
                .contains("The lessons before it taught: Why it rains.");
        List<Lesson> lessons = topicService.findLessons(written);
        assertThat(lessons.get(1).getTitle()).isEqualTo("At home");
        assertThat(lessons.get(1).getTopicPart()).isEqualTo(1);
        assertThat(lessons.get(2)).isNull();
    }

    @Test
    void theNextLessonIsPreparedOvernightOnceTheLessonsBeforeItAreFinished() throws Exception {
        ComplexTopic topic = createTopic();
        LocalDateTime night = LocalDateTime.now().withHour(TopicGenerationService.DEFAULT_HOUR).withMinute(10);
        // one topic: prepareAll would prepare the topics the other tests left too

        // lesson 1 waits for the learner: nothing to prepare
        assertThat(generationService.prepare(topicService.find(topic.getId()), night)).isNull();
        assertThat(topicService.find(topic.getId()).getPrepared()).isNull();

        lessonService.finish(topicService.findLessons(topic).getFirst());
        // before the hour nothing either
        generationService.prepare(topicService.find(topic.getId()), night.withHour(1));
        assertThat(topicService.find(topic.getId()).getPrepared()).isNull();

        TopicFixture.enqueueLaterLesson(llm, "At home", "## Zu Hause\nShort.");
        assertThat(generationService.prepare(topicService.find(topic.getId()), night)).isTrue();
        ComplexTopic prepared = topicService.find(topic.getId());
        assertThat(prepared.getPrepared()).isEqualTo(night.toLocalDate().toString());
        assertThat(prepared.getError()).isNull();
        assertThat(topicService.findLessons(prepared).get(1).getTitle()).isEqualTo("At home");
        int requests = llm.getCompletionRequests().size();

        // once a night; the profile can turn it off, or move the hour
        lessonService.finish(topicService.findLessons(prepared).get(1));
        generationService.prepare(topicService.find(topic.getId()), night.plusHours(1));
        Language profile = languageService.find(language.getId());
        profile.setTopicsOvernight(false);
        languageService.save(profile);
        generationService.prepare(topicService.find(topic.getId()), night.plusDays(1));
        profile = languageService.find(language.getId());
        profile.setTopicsOvernight(null);
        profile.setTopicHour(22);
        languageService.save(profile);
        generationService.prepare(topicService.find(topic.getId()), night.plusDays(1));
        assertThat(llm.getCompletionRequests()).hasSize(requests);
        assertThat(topicService.findLessons(topic).get(2)).isNull();

        TopicFixture.enqueueLaterLesson(llm, "Going out", "## Draußen\nShort.");
        generationService.prepare(topicService.find(topic.getId()), night.plusDays(1).withHour(23));
        assertThat(topicService.findLessons(topic).get(2).getTitle()).isEqualTo("Going out");
    }

    @Test
    void aFailedLessonIsKeptOnTheTopic() throws Exception {
        enqueuePlan(llm, "Rainy days", "Why it rains");
        llm.enqueue(MockLLMResponse.error(400, "the model is gone"));
        TopicFixture.Collect collect = new TopicFixture.Collect();
        generationService.create(language, ai, "rain", 1, defaults, collect);
        try {
            collect.await();
        } catch (Exception expected) {
            // the lesson failed
        }
        List<ComplexTopic> topics = topicService.findNewestFirst(language);
        assertThat(topics).hasSize(1);
        assertThat(topics.getFirst().getError()).isNotBlank();
        assertThat(topicService.findLessons(topics.getFirst())).containsExactly((Lesson) null);
    }

    @Test
    void theLearnerMovesOnAndTheTopicGoesWithItsLessons() throws Exception {
        ComplexTopic topic = createTopic();
        topic = topicService.advance(topic, 2);
        assertThat(topic.getStep()).isEqualTo(2);
        // never back
        topic = topicService.advance(topic, 1);
        assertThat(topic.getStep()).isEqualTo(2);
        assertThat(topic.isFinished()).isFalse();

        Lesson lesson = topicService.findLessons(topic).getFirst();
        topicService.delete(topic, false);
        assertThat(lessonService.find(lesson.getId()).isDeleted()).isTrue();
        assertThat(topicService.findNewestFirst(language)).isEmpty();
    }
}
