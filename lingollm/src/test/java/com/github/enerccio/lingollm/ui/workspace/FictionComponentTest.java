package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Story;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.StoryService;
import com.github.enerccio.lingollm.domain.service.TestService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.dialogs.StoryDialog;
import com.github.enerccio.lingollm.ui.lang.languages.German;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Fiction tab lists the stories newest first; a story without questions offers to write them, one with questions
 * to answer them.
 */
class FictionComponentTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private StoryService storyService;

    @Autowired
    private TestService testService;

    private Language language;
    // the current UI is held weakly
    private UI ui;

    @BeforeEach
    void profile() throws Exception {
        login();
        ui = new UI();
        UI.setCurrent(ui);
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        l.setUserGrade(CEFR.B1);
        language = languageService.save(l);
    }

    @AfterEach
    void noUi() {
        UI.setCurrent(null);
    }

    private Story story(String title, Test test) throws Exception {
        Story story = new Story();
        story.setLanguage(language);
        story.setTitle(title);
        story.setLevel(CEFR.A2);
        story.setPlot("A plot");
        story.setText("Ein Text.");
        story.setTranslation("A text.");
        story.setTest(test);
        return storyService.save(story);
    }

    @org.junit.jupiter.api.Test
    void storiesAreListedAndOfferTheirQuestions() throws Exception {
        German german = new German(Languages.GERMAN, null);
        german.setLanguage(language);
        FictionComponent tab = new FictionComponent(german);
        tab.create();
        assertThat(tab.shown()).isEmpty();
        assertThat(tab.plotField().getValue()).isEmpty();

        Story first = story("Erste", null);
        Thread.sleep(5);
        Test test = new Test();
        test.setLanguage(language);
        test.setName("Zweite");
        test.setType(TestType.STORY);
        test = testService.save(test);
        Story second = story("Zweite", test);
        tab.refresh();
        assertThat(tab.shown()).extracting(Story::getTitle).containsExactly("Zweite", "Erste");

        StoryDialog withoutQuestions = new StoryDialog(first, () -> {
        }, story -> {
        });
        withoutQuestions.create();
        assertThat(withoutQuestions.questionsButtonText()).isEqualTo("Write the questions");
        StoryDialog withQuestions = new StoryDialog(second, () -> {
        }, story -> {
        });
        withQuestions.create();
        assertThat(withQuestions.questionsButtonText()).isEqualTo("Answer the questions");
    }
}
