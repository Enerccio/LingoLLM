package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.GradedBy;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.TopicView;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionResult;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.ComplexTopicService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.dto.TopicStep;
import com.github.enerccio.lingollm.domain.service.impl.TopicFixture;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.languages.common.impl.WordOrderQuestionHandler;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The guided view of a topic: the section said in bubbles, the exercises one by one with the verdict at once, the
 * answers recorded in the attempt the classic window uses too, the lesson judged after its last exercises.
 */
class GuidedTopicDialogTest extends LingoLLMTestBase {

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
    private TestQuestionResultService answerService;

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
    void aLessonIsGuidedOneStepAtATime() throws Exception {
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

        AtomicInteger changed = new AtomicInteger();
        GuidedTopicDialog dialog = new GuidedTopicDialog(topic, defaults, changed::incrementAndGet);
        dialog.create();

        // the first section, said bubble by bubble
        assertThat(dialog.stepForTest().kind()).isEqualTo(TopicStep.Kind.PART);
        assertThat(dialog.bubbleText()).contains("**Weil**");
        readSection(dialog);

        // its two exercises, the first a word order: right
        assertThat(dialog.stepForTest().kind()).isEqualTo(TopicStep.Kind.EXERCISES);
        assertThat(dialog.bubbleText()).contains("2 exercises");
        assertThat(dialog.handlerForTest()).isInstanceOf(WordOrderQuestionHandler.class);
        assertThat(dialog.mainLabel()).isEqualTo("Check");
        // nothing answered: nothing is checked
        dialog.clickMain();
        assertThat(dialog.feedbackText()).contains("Answer first");
        assertThat(dialog.mainLabel()).isEqualTo("Check");
        dialog.answerForTest("[0,1,2,3]");
        dialog.clickMain();
        assertThat(dialog.feedbackText()).isEqualTo("Right");
        assertThat(dialog.mainLabel()).isEqualTo("Continue");
        TestResult attempt = resultService.findByTest(test).getLast();
        assertThat(answerService.findByTestResult(attempt)).hasSize(1);

        // a dialog opened again continues at the first question not answered, in the same attempt
        GuidedTopicDialog again = new GuidedTopicDialog(topic, defaults, () -> {
        });
        again.create();
        assertThat(again.stepForTest().kind()).isEqualTo(TopicStep.Kind.EXERCISES);
        assertThat(again.bubbleText()).contains("Question 2 of 2");
        assertThat(resultService.findByTest(test)).hasSize(1);

        // a choice, wrong: the right one is said
        dialog.clickMain();
        assertThat(dialog.bubbleText()).contains("Question 2 of 2");
        dialog.answerForTest("0");
        dialog.clickMain();
        assertThat(dialog.feedbackText()).startsWith("Not quite").endsWith("b");

        // the section's exercises are done: the next section (the attempt goes on)
        dialog.clickMain();
        assertThat(dialog.stepForTest().kind()).isEqualTo(TopicStep.Kind.PART);
        assertThat(resultService.find(attempt.getId()).isFinished()).isFalse();
        readSection(dialog);

        dialog.answerForTest("1");
        dialog.clickMain();
        assertThat(dialog.feedbackText()).isEqualTo("Right");
        dialog.clickMain();
        // I don't know: wrong, the answer is said
        dialog.clickSecond();
        assertThat(dialog.feedbackText()).startsWith("Not quite");
        assertThat(answerService.findByTestResult(attempt)).hasSize(4);

        // the last exercises of the lesson: judged at once (nothing for the model), the lesson is finished
        dialog.clickMain();
        assertThat(resultService.find(attempt.getId()).isFinished()).isTrue();
        assertThat(lessonService.find(lesson.getId()).isFinished()).isTrue();
        assertThat(dialog.bubbleText()).contains("Lesson finished.").contains("Score: ");
        assertThat(dialog.stepForTest().kind()).isEqualTo(TopicStep.Kind.EXERCISES);

        // an answer the model judged (as a written one is) gets a screen of its own after the score
        TestQuestionResult first = answerService.findByTestResult(attempt).stream()
                .filter(answer -> !answer.isDontKnow()).findFirst().orElseThrow();
        first.setGradedBy(GradedBy.LLM);
        first.setVerdict(TestVerdict.PARTIAL);
        first.setFeedback("Nearly: mind the comma.");
        answerService.save(first);
        GuidedTopicDialog judgedView = new GuidedTopicDialog(topicService.find(topic.getId()), defaults, () -> {
        });
        judgedView.create();
        assertThat(judgedView.bubbleText()).contains("Score: ").contains("1 answers");
        judgedView.clickMain();
        assertThat(judgedView.bubbleText()).contains("Question 1 of 1 · Partly right").contains("Your answer:");
        assertThat(judgedView.feedbackText()).isEqualTo("Nearly: mind the comma.");
        judgedView.clickMain();
        assertThat(judgedView.stepForTest().kind()).isEqualTo(TopicStep.Kind.REVIEW);

        // then the review of earlier cards: none is due
        dialog.clickMain();
        assertThat(dialog.stepForTest().kind()).isEqualTo(TopicStep.Kind.REVIEW);
        assertThat(dialog.bubbleText()).contains("Nothing from earlier lessons");
        dialog.clickMain();
        assertThat(dialog.stepForTest().kind()).isEqualTo(TopicStep.Kind.TRANSLATE);
        assertThat(dialog.bubbleText()).contains("Translate 2 sentences");
        assertThat(dialog.mainLabel()).isEqualTo("Translate the sentences");
        assertThat(dialog.progressForTest()).isGreaterThan(0).isLessThan(1);
        assertThat(changed.get()).isGreaterThan(0);
    }

    @org.junit.jupiter.api.Test
    void theEndOfATopicSaysTheReport() throws Exception {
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

        // no report yet: she offers to write it
        GuidedTopicDialog empty = new GuidedTopicDialog(topic, defaults, () -> {
        });
        empty.create();
        assertThat(empty.stepForTest().kind()).isEqualTo(TopicStep.Kind.DONE);
        assertThat(empty.bubbleText()).contains("write you a report");
        assertThat(empty.mainLabel()).isEqualTo("Write the report");
        assertThat(empty.stageText()).contains("1. Weil");

        topic.setReport(new ComplexTopic.Report("You did well.", List.of("Word order"), List.of("Plurals"),
                List.of("Katze"), "The weather tomorrow"));
        topic = topicService.save(topic);
        AtomicReference<String> planned = new AtomicReference<>();
        GuidedTopicDialog dialog = new GuidedTopicDialog(topic, defaults, () -> {
        });
        dialog.setOnPlanNext(planned::set);
        dialog.create();
        // the report, part by part
        assertThat(dialog.bubbleText()).contains("You did well.");
        dialog.clickMain();
        assertThat(dialog.bubbleText()).contains("What went well").contains("- Word order");
        dialog.clickMain();
        assertThat(dialog.bubbleText()).contains("Plurals");
        dialog.clickMain();
        assertThat(dialog.bubbleText()).contains("Katze");
        dialog.clickMain();
        assertThat(dialog.bubbleText()).contains("The weather tomorrow");
        assertThat(dialog.mainLabel()).isEqualTo("Plan this topic");
        dialog.clickMain();
        assertThat(planned.get()).isEqualTo("The weather tomorrow");
    }

    @org.junit.jupiter.api.Test
    void aSectionIsSplitIntoBubbles() {
        String paragraph = "A paragraph long enough to be said in a bubble of its own, without the next one.";
        List<String> bubbles = GuidedTopicDialog.bubbles("Title", "## Heading\n\n" + paragraph + "\n\nShort.\n\n"
                + paragraph);
        assertThat(bubbles).containsExactly("**Title**\n\n## Heading\n\n" + paragraph,
                "Short.\n\n" + paragraph);
        // a short last paragraph goes into the bubble before it
        assertThat(GuidedTopicDialog.bubbles(null, paragraph + "\n\nThe end.")).containsExactly(paragraph
                + "\n\nThe end.");
        assertThat(GuidedTopicDialog.bubbles("Title", "")).containsExactly("**Title**");
    }

    @org.junit.jupiter.api.Test
    void theSettingChoosesTheView() {
        assertThat(TopicView.BY_SCREEN.isGuided(true)).isTrue();
        assertThat(TopicView.BY_SCREEN.isGuided(false)).isFalse();
        assertThat(TopicView.GUIDED.isGuided(false)).isTrue();
        assertThat(TopicView.CLASSIC.isGuided(true)).isFalse();
    }

    /** Clicks Continue until the section is said. */
    private void readSection(GuidedTopicDialog dialog) {
        TopicStep start = dialog.stepForTest();
        for (int i = 0; i < 20 && dialog.stepForTest().equals(start); i++) {
            assertThat(dialog.mainLabel()).isEqualTo("Continue");
            dialog.clickMain();
        }
        assertThat(dialog.stepForTest()).isNotEqualTo(start);
    }
}
