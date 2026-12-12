package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.ComplexTopicService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService;
import com.github.enerccio.lingollm.domain.service.TranslationExerciseService;
import com.github.enerccio.lingollm.domain.service.TranslationService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.dto.TopicStep;
import com.github.enerccio.lingollm.domain.service.impl.TopicFixture;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The topic dialog goes through a lesson section by section: the exercises of a section are its questions in the
 * attempt that goes on, the last ones finish the attempt and the lesson.
 */
class TopicDialogTest extends LingoLLMTestBase {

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
    private TestResultService resultService;

    @Autowired
    private TestQuestionService questionService;

    @Autowired
    private TestQuestionResultService answerService;

    @Autowired
    private TranslationService translationService;

    @Autowired
    private TranslationExerciseService exerciseService;

    private UI ui;

    @BeforeEach
    void ui() throws Exception {
        login();
        ui = new UI();
        UI.setCurrent(ui);
    }

    @AfterEach
    void noUi() {
        UI.setCurrent(null);
    }

    @org.junit.jupiter.api.Test
    void aLessonIsDoneSectionBySection() throws Exception {
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        l.setUserGrade(CEFR.A2);
        Language language = languageService.save(l);
        List<Word> defaults = TopicFixture.items(language, grammarService, wordService);
        TopicFixture.sentencesByDefault(llm);
        TopicFixture.enqueuePlan(llm, "Rainy days", "Why it rains", "At home");
        TopicFixture.enqueueLesson(llm, "Weil and the house", TopicFixture.EXPLANATION);
        TopicFixture.enqueueSplit(llm, new Object[]{"Weil", 0, 0}, new Object[]{"The house", 2, 1});
        TopicFixture.Collect collect = new TopicFixture.Collect();
        generationService.create(language, createAI(), "rain", 2, defaults, collect);
        ComplexTopic topic = collect.await();
        Lesson lesson = topicService.findLessons(topic).getFirst();
        Test test = lessonService.findTest(lesson);
        List<TestQuestion> questions = questionService.findByTest(test);

        AtomicInteger changed = new AtomicInteger();
        TopicDialog dialog = new TopicDialog(topic, defaults, changed::incrementAndGet);
        dialog.create();
        assertThat(dialog.shownStep()).isZero();
        assertThat(dialog.positionText()).isEqualTo("Lesson 1 of 2: Weil and the house · section 1 of 2");

        // read the first section
        assertThat(dialog.continueForTest()).isNull();
        assertThat(dialog.shownStep()).isEqualTo(1);
        assertThat(topicService.find(topic.getId()).getStep()).isEqualTo(1);

        // its exercises: the first two questions, the attempt goes on
        // the answers are given before the dialog opens: it shows them
        TestResult result = resultService.start(test);
        answerService.record(result, questions.get(0), null, true);
        answerService.record(result, questions.get(1), null, true);
        TestDialog exercises = (TestDialog) dialog.continueForTest();
        exercises.finishForTest(false);
        assertThat(resultService.find(result.getId()).isFinished()).isFalse();
        assertThat(dialog.shownStep()).isEqualTo(2);
        assertThat(dialog.positionText()).endsWith("section 2 of 2");

        dialog.continueForTest();
        answerService.record(result, questions.get(2), null, true);
        answerService.record(result, questions.get(3), null, true);
        exercises = (TestDialog) dialog.continueForTest();
        assertThat(resultService.findByTest(test)).hasSize(1);
        // the last exercises finish the attempt: judged at once (nothing for the model), the lesson is finished
        exercises.finishForTest(false);
        assertThat(resultService.find(result.getId()).isFinished()).isTrue();
        assertThat(lessonService.find(lesson.getId()).isFinished()).isTrue();
        assertThat(lessonService.find(lesson.getId()).getOutcomes()).hasSize(3);

        // then a card of something learned earlier is reviewed; closing the session moves on
        assertThat(dialog.steps().get(dialog.shownStep()).kind()).isEqualTo(TopicStep.Kind.REVIEW);
        assertThat(dialog.positionText()).isEqualTo("Lesson 1 of 2: Weil and the house · Review");
        Word earlier = new Word();
        earlier.setLanguage(language);
        earlier.setName("Regen");
        earlier.setReading("");
        earlier.setLevel(CEFR.A1);
        earlier.setMeanings(List.of("rain"));
        earlier.setSrsLevel(SrsLevel.GURU_1);
        earlier.setNextReview(Date.from(Instant.now().minus(1, ChronoUnit.HOURS)));
        wordService.save(earlier);
        StudyDialog review = (StudyDialog) dialog.continueForTest();
        assertThat(review.getSession().remaining()).isEqualTo(1);
        assertThat(((Word) review.getSession().current().item()).getName()).isEqualTo("Regen");
        review.close();
        assertThat(dialog.steps().get(dialog.shownStep()).kind()).isEqualTo(TopicStep.Kind.TRANSLATE);

        // the sentences about the lesson: graded, the learner moves on
        Translation translation = translationService.findForUser(lessonService.find(lesson.getId())
                .getTopicTranslation());
        assertThat(dialog.continueForTest()).isInstanceOf(TranslationDialog.class);
        Translation answered = translationService.saveAnswers(translation, List.of("Ich bleibe, weil es regnet.",
                "Das Haus ist groß."));
        enqueueGrades();
        CountDownLatch graded = new CountDownLatch(1);
        exerciseService.grade(answered, createAI(), new TranslationExerciseService.TranslationCallback() {
            @Override
            public void onDone(Translation done) {
                graded.countDown();
            }

            @Override
            public void onError(Throwable error) {
                graded.countDown();
            }
        });
        assertThat(graded.await(60, TimeUnit.SECONDS)).isTrue();
        assertThat(translationService.find(translation.getId()).isGraded()).isTrue();
        assertThat(dialog.continueForTest()).isNull();
        assertThat(dialog.steps().get(dialog.shownStep()).kind()).isEqualTo(TopicStep.Kind.WAITING);
        assertThat(dialog.positionText()).isEqualTo("Lesson 2 of 2: At home");
        assertThat(changed.get()).isEqualTo(6);
        assertThat(TopicGenerationService.needsLesson(topicService.find(topic.getId()),
                topicService.findLessons(topic))).isTrue();
    }

    @org.junit.jupiter.api.Test
    void aFinishedTopicShowsItsReport() throws Exception {
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        l.setUserGrade(CEFR.A2);
        Language language = languageService.save(l);
        List<Word> defaults = TopicFixture.items(language, grammarService, wordService);
        TopicFixture.sentencesByDefault(llm);
        TopicFixture.enqueuePlan(llm, "Rainy days", "Why it rains");
        TopicFixture.enqueueLesson(llm, "Weil", "## weil\nShort.");
        TopicFixture.Collect collect = new TopicFixture.Collect();
        generationService.create(language, createAI(), "rain", 1, defaults, collect);
        ComplexTopic topic = topicService.advance(collect.await(), Integer.MAX_VALUE);

        TopicDialog empty = new TopicDialog(topic, defaults, () -> {
        });
        empty.create();
        assertThat(empty.steps().get(empty.shownStep()).kind()).isEqualTo(TopicStep.Kind.DONE);
        assertThat(empty.bodyText()).contains("write you a report");

        topic.setReport(new ComplexTopic.Report("You did well.", List.of("Word order"), List.of("Plurals"),
                List.of("Katze"), "The weather tomorrow"));
        topic = topicService.save(topic);
        AtomicReference<String> planned = new AtomicReference<>();
        TopicDialog dialog = new TopicDialog(topic, defaults, () -> {
        });
        dialog.setOnPlanNext(planned::set);
        dialog.create();
        assertThat(dialog.bodyText()).contains("You did well.").contains("Word order").contains("Plurals")
                .contains("Katze").contains("The weather tomorrow");
        dialog.planNextForTest();
        assertThat(planned.get()).isEqualTo("The weather tomorrow");
    }

    private void enqueueGrades() {
        JsonArray verdicts = new JsonArray();
        for (int i = 0; i < 2; i++) {
            JsonObject verdict = new JsonObject();
            verdict.addProperty("verdict", "CORRECT");
            verdict.addProperty("correction", "");
            verdict.addProperty("explanation", "Fine.");
            verdicts.add(verdict);
        }
        JsonObject answer = new JsonObject();
        answer.add("verdicts", verdicts);
        answer.addProperty("summary", "Well done.");
        llm.enqueue(MockLLMResponse.text(answer.toString()));
    }
}
