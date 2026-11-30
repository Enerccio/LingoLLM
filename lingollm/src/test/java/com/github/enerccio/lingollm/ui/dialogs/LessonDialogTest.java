package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.TestService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/** The lesson dialog starts, continues and finishes the exercises of a lesson. */
class LessonDialogTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private TestService testService;

    @Autowired
    private TestResultService testResultService;

    @Autowired
    private StatisticsService statisticsService;

    private Language language;
    private UI ui;

    @BeforeEach
    void profile() throws Exception {
        login();
        ui = new UI();
        UI.setCurrent(ui);
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        language = languageService.save(l);
    }

    @AfterEach
    void noUi() {
        UI.setCurrent(null);
    }

    @org.junit.jupiter.api.Test
    void theExercisesAreStartedContinuedAndJudged() throws Exception {
        Test test = new Test();
        test.setLanguage(language);
        test.setType(TestType.LESSON);
        test.setName("Weil");
        test = testService.save(test);
        Lesson lesson = new Lesson();
        lesson.setLanguage(language);
        lesson.setDay(statisticsService.today());
        lesson.setKind(LessonKind.DAILY);
        lesson.setTitle("Weil");
        lesson.setExplanation("## weil");
        lesson.setTest(test);
        lesson.setItems(List.of());
        lesson = lessonService.save(lesson);

        AtomicInteger changed = new AtomicInteger();
        LessonDialog dialog = new LessonDialog(lessonService.find(lesson.getId()), List.of(), changed::incrementAndGet, null);
        dialog.create();
        assertThat(dialog.exercisesButtonText()).isEqualTo("Start the exercises");
        assertThat(dialog.chatButtonShown()).isFalse();

        TestResult result = testResultService.start(test);
        dialog = new LessonDialog(lessonService.find(lesson.getId()), List.of(), changed::incrementAndGet, null);
        dialog.create();
        assertThat(dialog.exercisesButtonText()).isEqualTo("Continue the exercises");

        result.setFinished(true);
        result = testResultService.save(result);
        dialog = new LessonDialog(lessonService.find(lesson.getId()), List.of(), changed::incrementAndGet, null);
        dialog.create();
        assertThat(dialog.exercisesButtonText()).isEqualTo("Judge the answers");

        // nothing for the model: judged at once
        dialog.judge(result);
        assertThat(dialog.exercisesButtonText()).isEqualTo("Repeat the exercises");
        assertThat(dialog.practiseButtonShown()).isFalse();
        assertThat(dialog.chatButtonShown()).isTrue();
        assertThat(dialog.resultTexts()).containsExactly("Score: 0 of 0 points");
        assertThat(changed.get()).isEqualTo(1);
        assertThat(lessonService.find(lesson.getId()).isFinished()).isTrue();

        // a repeated attempt is judged and scored, the lesson stays as it was finished
        TestResult second = testResultService.start(test);
        AtomicReference<Lesson> practised = new AtomicReference<>();
        dialog = new LessonDialog(lessonService.find(lesson.getId()), List.of(), changed::incrementAndGet, practised::set);
        dialog.create();
        assertThat(dialog.exercisesButtonText()).isEqualTo("Continue the exercises");
        assertThat(dialog.practiseButtonShown()).isTrue();
        second.setFinished(true);
        second = testResultService.save(second);
        dialog.judge(second);
        assertThat(dialog.exercisesButtonText()).isEqualTo("Repeat the exercises");
        assertThat(dialog.resultTexts()).containsExactly("Attempt 2 – score: 0 of 0 points");
        assertThat(changed.get()).isEqualTo(1);
        assertThat(practised.get()).isNull();
    }
}
