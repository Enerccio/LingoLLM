package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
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
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgedQuestion;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService;
import com.github.enerccio.lingollm.domain.service.TopicReportService;
import com.github.enerccio.lingollm.domain.service.TranslationExerciseService;
import com.github.enerccio.lingollm.domain.service.TranslationService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@code TopicReportService}: the model evaluates a finished topic from the scores, the items known and got wrong and
 * the graded translations of its lessons; a report it can't use is asked for again.
 */
class TopicReportTest extends LingoLLMTestBase {

    @Autowired
    private TopicGenerationService generationService;

    @Autowired
    private TopicReportService reportService;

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
    private TestQuestionService questionService;

    @Autowired
    private TestResultService resultService;

    @Autowired
    private TranslationService translationService;

    @Autowired
    private TranslationExerciseService exerciseService;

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

    /** A topic of one lesson, done: the exercises judged (the word Katze wrong), the translation graded. */
    private ComplexTopic finishedTopic() throws Exception {
        TopicFixture.enqueuePlan(llm, "Rainy days", "Why it rains");
        TopicFixture.enqueueLesson(llm, "Weil and the house", TopicFixture.EXPLANATION);
        TopicFixture.enqueueSplit(llm, new Object[]{"Weil", 0, 0}, new Object[]{"The house", 2, 1});
        TopicFixture.Collect collect = new TopicFixture.Collect();
        generationService.create(language, ai, "rain", 1, defaults, collect);
        ComplexTopic topic = collect.await();
        Lesson lesson = topicService.findLessons(topic).getFirst();

        Test test = lessonService.findTest(lesson);
        List<TestQuestion> questions = questionService.findByTest(test);
        List<JudgedQuestion> judged = new ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            // the last question practises Katze (the questions are of the items 0, 0, 1, 2)
            judged.add(new JudgedQuestion(questions.get(i), null, i == 3 ? TestVerdict.WRONG : TestVerdict.CORRECT));
        }
        lessonService.complete(lesson, judged, defaults);
        TestResult result = resultService.start(test);
        result.setFinished(true);
        result.setScore(6);
        result.setMaxScore(8);
        resultService.save(result);

        Translation translation = translationService.findForUser(lesson.getTopicTranslation());
        Translation answered = translationService.saveAnswers(translation, List.of("Ich bleibe, weil es regnet.",
                "Das Haus sind groß."));
        enqueueGrades();
        CountDownLatch graded = new CountDownLatch(1);
        exerciseService.grade(answered, ai, new TranslationExerciseService.TranslationCallback() {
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
        llm.reset();
        TopicFixture.sentencesByDefault(llm);
        return topicService.advance(topicService.find(topic.getId()), Integer.MAX_VALUE);
    }

    private void enqueueGrades() {
        JsonArray verdicts = new JsonArray();
        for (String verdict : List.of("CORRECT", "WRONG")) {
            JsonObject value = new JsonObject();
            value.addProperty("verdict", verdict);
            value.addProperty("correction", verdict.equals("CORRECT") ? "" : "Das Haus ist groß.");
            value.addProperty("explanation", "About " + verdict);
            verdicts.add(value);
        }
        JsonObject answer = new JsonObject();
        answer.add("verdicts", verdicts);
        answer.addProperty("summary", "Watch the verb.");
        llm.enqueue(MockLLMResponse.text(answer.toString()));
    }

    private static MockLLMResponse report(String summary, String next) {
        JsonObject answer = new JsonObject();
        answer.addProperty("summary", summary);
        JsonArray strengths = new JsonArray();
        for (int i = 0; i < 7; i++) {
            strengths.add("Strength " + i);
        }
        strengths.add("Strength 0");
        answer.add("strengths", strengths);
        JsonArray weaknesses = new JsonArray();
        weaknesses.add("sein in the plural");
        weaknesses.add("  ");
        answer.add("weaknesses", weaknesses);
        JsonArray repeat = new JsonArray();
        repeat.add("Katze");
        answer.add("repeat", repeat);
        answer.addProperty("nextTopic", next);
        return MockLLMResponse.text(answer.toString());
    }

    @org.junit.jupiter.api.Test
    void theModelEvaluatesHowEveryLessonWent() throws Exception {
        ComplexTopic topic = finishedTopic();
        assertThat(topic.isFinished()).isTrue();
        assertThat(topic.getReport()).isNull();

        llm.enqueue(report("You did well.", "Talking about the weather tomorrow"));
        TopicFixture.Collect collect = new TopicFixture.Collect();
        reportService.report(topic, ai, collect);
        ComplexTopic reported = collect.await();

        String prompt = llm.lastCompletionRequest().getPromptText();
        assertThat(prompt).contains("finished a short course titled \"Rainy days\"")
                .contains("Lesson 1: Weil and the house")
                .contains("Goal: Teaches Why it rains.")
                .contains("Exercises: 6 of 8 points.")
                .contains("Got wrong: Katze")
                .contains("Knew: weil (because)")
                .contains("Watch the verb.")
                .contains("\"The house is big.\": the learner wrote \"Das Haus sind groß.\", better: \"Das Haus ist groß.\"")
                .doesNotContain("I stay because it rains.")
                .doesNotContain("{{").doesNotContain("rejected");

        ComplexTopic.Report kept = topicService.find(reported.getId()).getReport();
        assertThat(kept.summary()).isEqualTo("You did well.");
        // at most five points, each once, no blanks
        assertThat(kept.strengths()).containsExactly("Strength 0", "Strength 1", "Strength 2", "Strength 3",
                "Strength 4");
        assertThat(kept.weaknesses()).containsExactly("sein in the plural");
        assertThat(kept.repeat()).containsExactly("Katze");
        assertThat(kept.nextTopic()).isEqualTo("Talking about the weather tomorrow");
    }

    @org.junit.jupiter.api.Test
    void aReportWithoutASummaryIsAskedForAgainAndFailsAfterThreeTries() throws Exception {
        ComplexTopic topic = finishedTopic();
        llm.enqueue(report(" ", "More rain"));
        llm.enqueue(report("Good.", "More rain"));
        TopicFixture.Collect collect = new TopicFixture.Collect();
        reportService.report(topic, ai, collect);
        collect.await();
        assertThat(llm.lastCompletionRequest().getPromptText()).contains("rejected").contains("/summary: must not be blank");
        assertThat(topicService.find(topic.getId()).getReport().summary()).isEqualTo("Good.");

        for (int i = 0; i < TopicReportService.MAX_ATTEMPTS; i++) {
            llm.enqueue(report("", ""));
        }
        TopicFixture.Collect failed = new TopicFixture.Collect();
        reportService.report(topic, ai, failed);
        assertThatThrownBy(failed::await).isInstanceOf(ExecutionException.class);
        // the report before stays
        assertThat(topicService.find(topic.getId()).getReport().summary()).isEqualTo("Good.");
    }
}
