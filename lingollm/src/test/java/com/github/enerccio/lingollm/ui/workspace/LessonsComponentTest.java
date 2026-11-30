package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.LessonItemOutcome;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.languages.Japanese;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Lessons tab offers to write today's lesson, opens it once it is there, offers an extra one once it is finished,
 * and lists the lessons newest first.
 */
class LessonsComponentTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private StatisticsService statisticsService;

    private Language language;
    // the current UI is held weakly
    private UI ui;

    @BeforeEach
    void profile() throws Exception {
        login();
        ui = new UI();
        UI.setCurrent(ui);
        Language l = new Language();
        l.setLanguage(Languages.JAPANESE);
        l.setUserGrade(CEFR.A1);
        language = languageService.save(l);
    }

    @AfterEach
    void noUi() {
        UI.setCurrent(null);
    }

    private Lesson lesson(String title, int daysAgo) throws Exception {
        Lesson lesson = new Lesson();
        lesson.setLanguage(language);
        lesson.setDay(statisticsService.today().minusDays(daysAgo));
        lesson.setKind(LessonKind.DAILY);
        lesson.setTitle(title);
        lesson.setExplanation("## " + title);
        lesson.setItems(List.of(new LessonItemRef(LessonItemRef.Type.WORD, LessonItemRef.Role.NEW, null, "猫", "ねこ", "cat")));
        lesson.setQuestionItems(List.of());
        return lessonService.save(lesson);
    }

    @Test
    void todaysLessonIsWrittenOpenedAndFollowedByExtraOnes() throws Exception {
        Japanese japanese = new Japanese(Languages.JAPANESE, null);
        japanese.setLanguage(language);
        LessonsComponent tab = new LessonsComponent(japanese);
        tab.create();
        assertThat(tab.todayButtonTexts()).containsExactly("Write today's lesson");
        assertThat(tab.shownLessons()).isEmpty();

        Lesson old = lesson("Yesterday", 1);
        tab.refresh();
        assertThat(tab.todayButtonTexts()).containsExactly("Write today's lesson");

        Lesson today = lesson("Today", 0);
        tab.refresh();
        assertThat(tab.todayButtonTexts()).containsExactly("Open");
        assertThat(tab.shownLessons()).extracting(Lesson::getTitle).containsExactly("Today", "Yesterday");

        lessonService.finish(today);
        tab.refresh();
        assertThat(tab.todayButtonTexts()).containsExactly("Open", "Extra lesson");
        assertThat(lessonService.find(old.getId()).isFinished()).isFalse();

        // a word answered wrong yesterday can be practised
        Lesson wrong = lessonService.find(old.getId());
        wrong.setOutcomes(List.of(new LessonItemOutcome(false, SrsLevel.NONE, SrsLevel.APPRENTICE_1)));
        wrong.setFinished(true);
        lessonService.save(wrong);
        tab.refresh();
        assertThat(tab.todayButtonTexts()).containsExactly("Open", "Extra lesson", "Practise my mistakes");
    }
}
