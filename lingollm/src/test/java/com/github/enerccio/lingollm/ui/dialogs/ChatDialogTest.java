package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.domain.service.FreeChatService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonChatService;
import com.github.enerccio.lingollm.loc.LL_L;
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

import com.github.enerccio.llm.commons.test.TestImages;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The chat window: the model begins, the learner answers, a reopened chat shows the conversation. */
class ChatDialogTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private LessonChatService lessonChatService;

    @Autowired
    private FreeChatService freeChatService;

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

    private static void waitFor(ChatDialog dialog) throws InterruptedException {
        for (int i = 0; i < 200 && dialog.isAnswering(); i++) {
            Thread.sleep(25);
        }
        assertThat(dialog.isAnswering()).isFalse();
    }

    @Test
    void theTutorBeginsAndTheConversationIsKept() throws Exception {
        llm.enqueue(MockLLMResponse.chunks("Hallo! ", "Hast du eine Katze?"));
        FreeChat chat = lessonChatService.chatFor(lesson);
        ChatDialog dialog = new ChatDialog(chat, ai, "Tiere", LL_L.LABEL_TUTOR);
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
        ChatDialog again = new ChatDialog(freeChatService.find(chat.getId()), ai, "Tiere", LL_L.LABEL_PARTNER);
        again.create();
        assertThat(again.isAnswering()).isFalse();
        assertThat(again.messageTexts()).containsExactly("Partner: Hallo! Hast du eine Katze?",
                "You: Ja, ich habe eine Katze.", "Partner: Toll!");
        assertThat(llm.getCompletionRequests()).hasSize(requests);
    }

    @Test
    void aCorrectionGoesOverTheLearnersMessage() throws Exception {
        llm.enqueue(MockLLMResponse.text("Hallo! Hast du eine Katze?"));
        FreeChat chat = lessonChatService.chatFor(lesson);
        ChatDialog dialog = new ChatDialog(chat, ai, "Tiere", LL_L.LABEL_TUTOR);
        dialog.create();
        waitFor(dialog);

        llm.enqueue(MockLLMResponse.chunks("Correction: Ich habe eine Katze ", "(haben, not hat).\n", "\nToll! ",
                "Wie heißt sie?"));
        dialog.ask("Ja, ich hat eine Katze.");
        waitFor(dialog);
        assertThat(dialog.messageTexts()).containsExactly("Tutor: Hallo! Hast du eine Katze?",
                "You: Ja, ich hat eine Katze.", "Tutor: Toll! Wie heißt sie?");
        assertThat(dialog.correctionTexts()).containsExactly("Correction: Ich habe eine Katze (haben, not hat).");

        // opened again: the same
        ChatDialog again = new ChatDialog(freeChatService.find(chat.getId()), ai, "Tiere", LL_L.LABEL_TUTOR);
        again.create();
        assertThat(again.messageTexts()).containsExactly("Tutor: Hallo! Hast du eine Katze?",
                "You: Ja, ich hat eine Katze.", "Tutor: Toll! Wie heißt sie?");
        assertThat(again.correctionTexts()).containsExactly("Correction: Ich habe eine Katze (haben, not hat).");
    }

    @Test
    void imagesAreSentWithTheNextMessageAndShown() throws Exception {
        AI multimodal = createAI();
        multimodal.setMultimodal(true);
        multimodal = aiService.save(multimodal);
        llm.enqueue(MockLLMResponse.text("Hallo! Hast du eine Katze?"));
        FreeChat chat = lessonChatService.chatFor(lesson);
        ChatDialog dialog = new ChatDialog(chat, multimodal, "Tiere", LL_L.LABEL_TUTOR);
        dialog.create();
        waitFor(dialog);
        assertThat(dialog.canAddImages()).isTrue();

        dialog.addImage("cat.png", TestImages.image(16, 16, "png"));
        dialog.addImage("notes.txt", "no image".getBytes());
        assertThat(dialog.pendingImages()).hasSize(1);

        llm.enqueue(MockLLMResponse.text("Eine schöne Katze!"));
        dialog.sendForTest("");
        waitFor(dialog);
        assertThat(dialog.pendingImages()).isEmpty();
        assertThat(dialog.messageTexts()).containsExactly("Tutor: Hallo! Hast du eine Katze?", "You: ",
                "Tutor: Eine schöne Katze!");
        assertThat(dialog.imageCounts()).containsExactly(0, 1, 0);

        ChatDialog again = new ChatDialog(freeChatService.find(chat.getId()), ai, "Tiere", LL_L.LABEL_TUTOR);
        again.create();
        assertThat(again.imageCounts()).containsExactly(0, 1, 0);
        // the default model of these tests takes no images
        assertThat(again.canAddImages()).isFalse();
    }
}
