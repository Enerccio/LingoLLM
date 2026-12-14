package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.LessonSection;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.ComplexTopicService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService;
import com.github.enerccio.lingollm.domain.service.TranslationService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.dto.TopicStep.Kind;
import com.github.enerccio.lingollm.domain.service.dto.TopicStep;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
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

    @Autowired
    private TranslationService translationService;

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
        TopicFixture.sentencesByDefault(llm);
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

        assertThat(llm.getCompletionRequests()).hasSize(5);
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
        // the sentences to translate are about the topic and the lesson
        assertThat(llm.getCompletionRequests().get(4).getPromptText()).contains("Rainy days: Weil and the house")
                .contains("The learner has just learned this; every sentence should need some of it: weil, Haus.")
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
                new TopicStep(Kind.PART, 0, 1), new TopicStep(Kind.EXERCISES, 0, 1), new TopicStep(Kind.REVIEW, 0, 0),
                new TopicStep(Kind.TRANSLATE, 0, 0), new TopicStep(Kind.WAITING, 1, 0));
        assertThat(lesson.getTopicReviews()).isEqualTo(TopicGenerationService.DEFAULT_REVIEW_CARDS);
        Translation translation = translationService.findForUser(lesson.getTopicTranslation());
        assertThat(translation.getSentences()).hasSize(2);
        // the exercise's title is the topic and the lesson, what it teaches only went to the prompt
        assertThat(translation.getTopic()).isEqualTo("Rainy days: Weil and the house");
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
        // a short lesson is one section: no request to split it, only the sentences to translate
        assertThat(llm.getCompletionRequests()).hasSize(5);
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

        // the plan, the explanation, the exercises, the splits and the sentences
        assertThat(llm.getCompletionRequests()).hasSize(4 + TopicGenerationService.MAX_ATTEMPTS);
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

        assertThat(llm.getCompletionRequests().get(5).getPromptText())
                .contains("This is lesson 2 of 3")
                .contains("The lessons before it taught: Why it rains.");
        List<Lesson> lessons = topicService.findLessons(written);
        assertThat(lessons.get(1).getTitle()).isEqualTo("At home");
        assertThat(lessons.get(1).getTopicPart()).isEqualTo(1);
        assertThat(lessons.get(2)).isNull();
    }

    @Test
    void aLongTopicIsPlannedInBatchesEachContinuingTheLessonsBefore() throws Exception {
        String[] lessons = new String[23];
        for (int i = 0; i < lessons.length; i++) {
            lessons[i] = "Lesson " + (i + 1);
        }
        enqueuePlan(llm, "Rainy days", java.util.Arrays.copyOfRange(lessons, 0, 10));
        // a batch of the wrong size is asked for again, as the first one would be
        TopicFixture.enqueuePlanBatch(llm, "Too few");
        TopicFixture.enqueuePlanBatch(llm, java.util.Arrays.copyOfRange(lessons, 10, 20));
        TopicFixture.enqueuePlanBatch(llm, java.util.Arrays.copyOfRange(lessons, 20, 23));
        enqueueLesson(llm, "Weil", "## weil\nShort.");
        TopicFixture.Collect collect = new TopicFixture.Collect();
        generationService.create(language, ai, "rain", 23, defaults, collect);
        ComplexTopic topic = collect.await();

        assertThat(collect.events).containsExactly("planned 10 of 23", "planned 20 of 23", "planned Rainy days");
        assertThat(topic.getTitle()).isEqualTo("Rainy days");
        assertThat(topic.getParts()).extracting(ComplexTopic.Part::title).containsExactly(lessons);
        String first = llm.getCompletionRequests().get(0).getPromptText();
        assertThat(first).contains("exactly 23 lesson(s)").contains("\"title\": a short title of the course")
                .contains("exactly 10 item(s): lessons 1 to 10 of the 23; the lessons")
                .contains("after them are planned later").doesNotContain("planned already").doesNotContain("{{");
        String second = llm.getCompletionRequests().get(1).getPromptText();
        assertThat(second).contains("These lessons of the course \"Rainy days\" are planned already:")
                .contains("1. Lesson 1: Teaches Lesson 1.").contains("10. Lesson 10: Teaches Lesson 10.")
                .contains("lessons 11 to 20 of the 23,").contains("never repeating them")
                .doesNotContain("a short title of the course").doesNotContain("{{");
        assertThat(llm.getCompletionRequests().get(2).getPromptText()).contains("rejected")
                .contains("lessons 11 to 20 of the 23");
        String last = llm.getCompletionRequests().get(3).getPromptText();
        assertThat(last).contains("20. Lesson 20: Teaches Lesson 20.").contains("lessons 21 to 23 of the 23,")
                .doesNotContain("planned later");
        // the first lesson names its place in the long plan
        assertThat(llm.getCompletionRequests().get(4).getPromptText()).contains("This is lesson 1 of 23");
        assertThat(TopicGenerationServiceImpl.lessonFocus(topic, 15))
                .contains("The last 10 lessons before it taught: Lesson 6; Lesson 7;")
                .contains("Lesson 15.").doesNotContain("Lesson 5;");
    }

    @Test
    void theNextLessonsAreRevisedFromTheResultsBeforeTheNextIsWritten() throws Exception {
        ComplexTopic topic = createTopic();
        lessonService.finish(topicService.findLessons(topic).getFirst());
        int before = llm.getCompletionRequests().size();
        TopicFixture.enqueueRevision(llm, "At home, with weil again", "Going out");
        TopicFixture.enqueueLaterLesson(llm, "At home, with weil again", "## Zu Hause\nShort.");
        TopicFixture.Collect collect = new TopicFixture.Collect();
        generationService.writeNext(topic, ai, defaults, collect);
        ComplexTopic written = collect.await();

        String revision = llm.getCompletionRequests().get(before).getPromptText();
        assertThat(revision).contains("your course \"Rainy days\" of 3 lessons")
                .contains("Lesson 1: Weil and the house").contains("The exercises were not judged.")
                .contains("2. At home: Teaches At home.").contains("3. Going out: Teaches Going out.")
                .contains("exactly 2 item(s)").doesNotContain("planned for later").doesNotContain("{{");
        assertThat(written.getParts()).extracting(ComplexTopic.Part::title)
                .containsExactly("Why it rains", "At home, with weil again", "Going out");
        assertThat(written.getParts().get(1).goal()).isEqualTo("Revised: At home, with weil again.");
        // the lesson is written about its revised part
        assertThat(llm.getCompletionRequests().get(before + 1).getPromptText())
                .contains("This lesson, \"At home, with weil again\": Revised: At home, with weil again.");
        assertThat(topicService.findLessons(written).get(1).getTitle()).isEqualTo("At home, with weil again");
    }

    @Test
    void aRevisionRejectedThreeTimesKeepsThePlan() throws Exception {
        ComplexTopic topic = createTopic();
        lessonService.finish(topicService.findLessons(topic).getFirst());
        for (int i = 0; i < TopicGenerationService.MAX_ATTEMPTS; i++) {
            TopicFixture.enqueueRevision(llm, "Only one");
        }
        TopicFixture.enqueueLaterLesson(llm, "At home", "## Zu Hause\nShort.");
        TopicFixture.Collect collect = new TopicFixture.Collect();
        generationService.writeNext(topic, ai, defaults, collect);
        ComplexTopic written = collect.await();

        assertThat(written.getParts()).extracting(ComplexTopic.Part::title)
                .containsExactly("Why it rains", "At home", "Going out");
        assertThat(written.getError()).isNull();
        assertThat(topicService.findLessons(written).get(1).getTitle()).isEqualTo("At home");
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

        // lesson 1 is finished: the next lessons are revised first (the model keeps them)
        TopicFixture.enqueueRevision(llm, "At home", "Going out");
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

        TopicFixture.enqueueRevision(llm, "Going out");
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
        Translation translation = translationService.findForUser(lesson.getTopicTranslation());
        topicService.delete(topic, false);
        assertThat(lessonService.find(lesson.getId()).isDeleted()).isTrue();
        assertThat(translationService.find(translation.getId()).isDeleted()).isTrue();
        assertThat(topicService.findNewestFirst(language)).isEmpty();
    }

    @Test
    void withoutReviewsAndSentencesALessonEndsWithItsExercises() throws Exception {
        Language profile = languageService.find(language.getId());
        profile.setTopicReviewCards(0);
        profile.setTopicSentences(0);
        languageService.save(profile);
        ComplexTopic topic = createTopic();
        // the plan, the explanation, the exercises and the split: no sentences
        assertThat(llm.getCompletionRequests()).hasSize(4);
        Lesson lesson = topicService.findLessons(topic).getFirst();
        assertThat(lesson.getTopicReviews()).isZero();
        assertThat(lesson.getTopicTranslation()).isNull();
        assertThat(ComplexTopicService.steps(topic, topicService.findLessons(topic))).extracting(TopicStep::kind)
                .containsExactly(Kind.PART, Kind.EXERCISES, Kind.PART, Kind.EXERCISES, Kind.WAITING);
    }

    @Test
    void sentencesThatFailLeaveTheLessonWithoutThem() throws Exception {
        llm.fallback(MockLLMResponse.error(400, "no sentences today"));
        ComplexTopic topic = createTopic();
        Lesson lesson = topicService.findLessons(topic).getFirst();
        assertThat(lesson.getTopicTranslation()).isNull();
        assertThat(lesson.getSections()).hasSize(2);
        assertThat(topicService.find(topic.getId()).getError()).isNull();
    }

    @Test
    void theReviewIsOfDueCardsOfEarlierLessonsNotOfTheLessonsOwn() throws Exception {
        ComplexTopic topic = createTopic();
        Lesson lesson = topicService.findLessons(topic).getFirst();
        Date past = Date.from(Instant.now().minus(1, ChronoUnit.HOURS));
        for (Word word : wordService.findAllForUser(language)) {
            // every stored word is due, the lesson's own ones are left out
            word.setSrsLevel(SrsLevel.APPRENTICE_2);
            word.setNextReview(past);
            wordService.save(word);
        }
        List<String> due = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            Word word = new Word();
            word.setLanguage(language);
            word.setName("Wort" + i);
            word.setReading("");
            word.setLevel(CEFR.A1);
            word.setMeanings(List.of("word " + i));
            word.setSrsLevel(SrsLevel.APPRENTICE_2);
            word.setNextReview(past);
            wordService.save(word);
            due.add(word.getName());
        }
        List<SrsReview> cards = topicService.reviewCards(lesson, new Date());
        assertThat(cards).hasSize(TopicGenerationService.DEFAULT_REVIEW_CARDS);
        // Katze (a review of the lesson) and the new Haus are the lesson's own; Hund was learned before
        assertThat(cards).extracting(card -> ((Word) card.item()).getName()).doesNotContain("Katze", "Haus")
                .allMatch(name -> due.contains(name) || name.equals("Hund"));
    }
}
