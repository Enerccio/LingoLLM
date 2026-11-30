package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The chat window of a lesson: the tutor begins, the learner answers, a reopened chat shows the conversation. */
class LessonChatDialogTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private StatisticsService statisticsService;

    private Lesson lesson;
    private AI ai;
    // the current UI is held weakly
    private UI ui;

    @BeforeEach
    void lesson() throws Exception {
        login();
        ui = new UI();
        UI.setCurrent(ui);
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        l.setUserGrade(CEFR.A1);
        Language language = languageService.save(l);
        ai = createAI();
        Lesson lesson = new Lesson();
        lesson.setLanguage(language);
        lesson.setDay(statisticsService.today());
        lesson.setKind(LessonKind.DAILY);
        lesson.setTitle("Tiere");
        lesson.setItems(List.of(new LessonItemRef(LessonItemRef.Type.WORD, LessonItemRef.Role.NEW, null, "Katze", "", "cat")));
        lesson.setQuestionItems(List.of());
        lesson.setFinished(true);
        this.lesson = lessonService.save(lesson);
    }

    @AfterEach
    void noUi() {
        UI.setCurrent(null);
    }

    private static void waitFor(LessonChatDialog dialog) throws InterruptedException {
        for (int i = 0; i < 200 && dialog.isAnswering(); i++) {
            Thread.sleep(25);
        }
        assertThat(dialog.isAnswering()).isFalse();
    }

    @Test
    void theTutorBeginsAndTheConversationIsKept() throws Exception {
        llm.enqueue(MockLLMResponse.chunks("Hallo! ", "Hast du eine Katze?"));
        LessonChatDialog dialog = new LessonChatDialog(lessonService.find(lesson.getId()), ai);
        dialog.create();
        waitFor(dialog);
        assertThat(dialog.messageTexts()).containsExactly("Tutor: Hallo! Hast du eine Katze?");

        llm.enqueue(MockLLMResponse.text("Toll!"));
        dialog.ask("Ja, ich habe eine Katze.");
        waitFor(dialog);
        assertThat(dialog.messageTexts()).containsExactly("Tutor: Hallo! Hast du eine Katze?",
                "You: Ja, ich habe eine Katze.", "Tutor: Toll!");

        // opened again: the conversation is there and the tutor waits for the learner
        int requests = llm.getCompletionRequests().size();
        LessonChatDialog again = new LessonChatDialog(lessonService.find(lesson.getId()), ai);
        again.create();
        assertThat(again.isAnswering()).isFalse();
        assertThat(again.messageTexts()).hasSize(3);
        assertThat(llm.getCompletionRequests()).hasSize(requests);
    }
}
