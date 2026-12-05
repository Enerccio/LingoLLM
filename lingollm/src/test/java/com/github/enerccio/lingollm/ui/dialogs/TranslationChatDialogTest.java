package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.model.TranslationHelp;
import com.github.enerccio.lingollm.domain.model.TranslationSentence;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.service.FreeChatService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.TranslationService;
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

/** Ask about it: a temporary chat about one sentence of a graded exercise, nothing of it is saved. */
class TranslationChatDialogTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private TranslationService translationService;

    @Autowired
    private FreeChatService freeChatService;

    private Translation translation;
    private AI ai;
    // the current UI is held weakly
    private UI ui;

    @BeforeEach
    void exercise() throws Exception {
        login();
        ui = new UI();
        UI.setCurrent(ui);
        Language l = new Language();
        l.setLanguage(Languages.JAPANESE);
        l.setUserGrade(CEFR.A2);
        Language language = languageService.save(l);
        ai = createAI();
        Translation t = new Translation();
        t.setLanguage(language);
        t.setTopic("Pets");
        t.setLevel(CEFR.A2);
        TranslationSentence sentence = TranslationSentence.of("I have a cat.", "私は猫（ねこ）を飼（か）っています。")
                .withHelp(new TranslationHelp("cat", "猫（ねこ）", "ねこ"))
                .withAnswer("私は猫がいます。").graded(TestVerdict.PARTIAL, "私は猫（ねこ）がいます。", "いる fits animals.");
        t.setSentences(List.of(sentence));
        translation = translationService.save(t);
    }

    @AfterEach
    void noUi() {
        UI.setCurrent(null);
    }

    private static void waitFor(TranslationChatDialog dialog) throws InterruptedException {
        for (int i = 0; i < 200 && dialog.isAnswering(); i++) {
            Thread.sleep(25);
        }
        assertThat(dialog.isAnswering()).isFalse();
    }

    @Test
    void theModelKnowsTheSentenceAndTheChatIsNotSaved() throws Exception {
        int chats = freeChatService.findAllForUser().size();
        llm.enqueue(MockLLMResponse.chunks("います ", "is for people and animals."));
        TranslationChatDialog dialog = new TranslationChatDialog(translation, 0, ai);
        dialog.create();
        dialog.sendForTest("Why not います?");
        waitFor(dialog);
        assertThat(dialog.messageTexts()).containsExactly("You: Why not います?",
                "Tutor: います is for people and animals.");

        String first = llm.getCompletionRequests().getLast().getPromptText();
        // the sentence, the translations without readings, the grading and the help
        assertThat(first).contains("The English sentence: I have a cat.")
                .contains("A good translation: 私は猫を飼っています。")
                .contains("The learner's translation: 私は猫がいます。").contains("The grading: PARTIAL.")
                .contains("corrected: 私は猫がいます。").contains("What the learner was told: いる fits animals.")
                .contains("\"cat\" is \"猫\"").contains("Why not います?").doesNotContain("{{");

        // the second question carries the first, and the answer
        llm.enqueue(MockLLMResponse.text("Yes, both are fine."));
        dialog.sendForTest("And ある?");
        waitFor(dialog);
        assertThat(dialog.history()).hasSize(4);
        String second = llm.getCompletionRequests().getLast().getPromptText();
        assertThat(second).contains("Why not います?").contains("is for people and animals.")
                .contains("And ある?");
        assertThat(dialog.messageTexts()).hasSize(4);

        // nothing is saved: no chat, the exercise is as it was; a new window starts empty
        assertThat(freeChatService.findAllForUser()).hasSize(chats);
        assertThat(translationService.find(translation.getId()).getSentences())
                .isEqualTo(translation.getSentences());
        TranslationChatDialog again = new TranslationChatDialog(translation, 0, ai);
        again.create();
        assertThat(again.messageTexts()).isEmpty();
        assertThat(again.history()).isEmpty();
    }

    @Test
    void aFailedAnswerGivesTheQuestionBack() throws Exception {
        llm.enqueue(MockLLMResponse.error(500, "boom"));
        TranslationChatDialog dialog = new TranslationChatDialog(translation, 0, ai);
        dialog.create();
        dialog.sendForTest("Why?");
        waitFor(dialog);
        assertThat(dialog.messageTexts()).isEmpty();
        assertThat(dialog.history()).isEmpty();
    }
}
