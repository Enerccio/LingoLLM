package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.ComplexTopicService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.dto.TopicStep;
import com.github.enerccio.lingollm.domain.service.impl.TopicFixture;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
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
        TestDialog exercises = dialog.continueForTest();
        exercises.finishForTest(false);
        assertThat(resultService.find(result.getId()).isFinished()).isFalse();
        assertThat(dialog.shownStep()).isEqualTo(2);
        assertThat(dialog.positionText()).endsWith("section 2 of 2");

        dialog.continueForTest();
        answerService.record(result, questions.get(2), null, true);
        answerService.record(result, questions.get(3), null, true);
        exercises = dialog.continueForTest();
        assertThat(resultService.findByTest(test)).hasSize(1);
        // the last exercises finish the attempt: judged at once (nothing for the model), the lesson is finished
        exercises.finishForTest(false);
        assertThat(resultService.find(result.getId()).isFinished()).isTrue();
        assertThat(lessonService.find(lesson.getId()).isFinished()).isTrue();
        assertThat(lessonService.find(lesson.getId()).getOutcomes()).hasSize(3);
        assertThat(dialog.steps().get(dialog.shownStep()).kind()).isEqualTo(TopicStep.Kind.WAITING);
        assertThat(dialog.positionText()).isEqualTo("Lesson 2 of 2: At home");
        assertThat(changed.get()).isEqualTo(4);
        assertThat(TopicGenerationService.needsLesson(topicService.find(topic.getId()),
                topicService.findLessons(topic))).isTrue();
    }
}
