package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.FreeChatService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.languages.German;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The Free chat tab lists the free chats of the profile, starts new ones and deletes them. */
class FreeChatComponentTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private FreeChatService freeChatService;

    private Language language;
    private AI ai;
    // the current UI is held weakly
    private UI ui;

    @BeforeEach
    void profile() throws Exception {
        login();
        ui = new UI();
        UI.setCurrent(ui);
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        l.setUserGrade(CEFR.A1);
        language = languageService.save(l);
        ai = createAI();
    }

    @AfterEach
    void noUi() {
        UI.setCurrent(null);
    }

    @Test
    void chatsAreStartedListedAndDeleted() throws Exception {
        German german = new German(Languages.GERMAN, null);
        german.setLanguage(language);
        FreeChatComponent tab = new FreeChatComponent(german);
        tab.create();
        assertThat(tab.shownChats()).isEmpty();

        FreeChat older = freeChatService.createFreeChat(language, "", List.of());
        Thread.sleep(5);
        // the partner begins the new chat as it opens
        llm.enqueue(MockLLMResponse.text("Hallo! Fährst du gern Fahrrad?"));
        tab.start("my bike", ai);
        List<FreeChat> chats = tab.shownChats();
        assertThat(chats).hasSize(2);
        assertThat(tab.shownTopic(chats.getFirst())).isEqualTo("my bike");
        assertThat(tab.shownTopic(chats.getLast())).isEqualTo("Chosen by your partner");
        assertThat(chats.getLast().getId()).isEqualTo(older.getId());
        for (int i = 0; i < 200 && freeChatService.findMessages(chats.getFirst()).isEmpty(); i++) {
            Thread.sleep(25);
        }
        assertThat(freeChatService.findMessages(chats.getFirst())).hasSize(1);

        tab.delete(older);
        assertThat(tab.shownChats()).extracting(FreeChat::getPrompt).containsExactly("my bike");

        // renamed: the list shows the name, an empty name shows the topic again
        tab.rename(tab.shownChats().getFirst(), "Cycling");
        assertThat(tab.shownTopic(tab.shownChats().getFirst())).isEqualTo("Cycling");
        tab.rename(tab.shownChats().getFirst(), "");
        assertThat(tab.shownTopic(tab.shownChats().getFirst())).isEqualTo("my bike");
    }
}
