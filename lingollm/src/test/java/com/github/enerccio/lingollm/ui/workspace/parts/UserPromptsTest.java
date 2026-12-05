package com.github.enerccio.lingollm.ui.workspace.parts;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.settings.UserSetting;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.LanguageDefaults;
import com.github.enerccio.lingollm.ui.lang.LanguagePrompt;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.combobox.ComboBox;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The user's own prompts of a language: kept per language in the settings, shown with the built-in prompt as the
 * placeholder, and used between the prompts of a profile and the built-in ones; and the models of the tasks.
 */
class UserPromptsTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private SettingService settingService;

    private Language german;
    // the current UI is held weakly: without this reference a garbage collection takes it away in the middle of a test
    private UI ui;

    @BeforeEach
    void profile() throws Exception {
        login();
        ui = new UI();
        UI.setCurrent(ui);
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        german = languageService.save(l);
    }

    @AfterEach
    void noUi() {
        UI.setCurrent(null);
    }

    @Test
    void theUsersPromptComesBetweenTheProfilesAndTheBuiltInOne() throws Exception {
        String builtIn = LanguageDefaults.GERMAN.getFreeChatPrompt();
        assertThat(languageService.getFreeChatPrompt(german)).isEqualTo(builtIn);

        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        LanguageDefaults own = new LanguageDefaults();
        own.setFreeChatPrompt("Mine: {{language}}");
        setting.setLanguagePrompts(Languages.GERMAN, own);
        settingService.save(setting);
        assertThat(languageService.getFreeChatPrompt(languageService.find(german.getId()))).isEqualTo("Mine: {{language}}");
        // the other prompts and the other languages keep the built-in ones
        assertThat(languageService.getLessonChatPrompt(german)).isEqualTo(LanguageDefaults.GERMAN.getLessonChatPrompt());
        Language czech = new Language();
        czech.setLanguage(Languages.CZECH);
        czech = languageService.save(czech);
        assertThat(languageService.getFreeChatPrompt(czech)).isEqualTo(LanguageDefaults.CZECH.getFreeChatPrompt());

        // the profile's own prompt wins
        Language profile = languageService.find(german.getId());
        profile.getDefaults().setFreeChatPrompt("The profile's");
        profile = languageService.save(profile);
        assertThat(languageService.getFreeChatPrompt(profile)).isEqualTo("The profile's");
    }

    @Test
    void theSettingsKeepThePromptsOfEveryLanguage() throws Exception {
        UserPart part = new UserPart(null);
        part.create();
        String[] shown = part.promptFieldForTest(Languages.GERMAN, LanguagePrompt.FREE_CHAT);
        assertThat(shown[0]).isEmpty();
        assertThat(shown[1]).isEqualTo(LanguageDefaults.GERMAN.getFreeChatPrompt());

        part.setPromptForTest(Languages.GERMAN, LanguagePrompt.FREE_CHAT, "German chat");
        // another language: what was typed for German is kept
        part.setPromptForTest(Languages.JAPANESE, LanguagePrompt.WRITE_GRAMMAR, "Japanese grammar");
        part.saveForTest();

        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        assertThat(setting.getLanguagePrompts(Languages.GERMAN).getFreeChatPrompt()).isEqualTo("German chat");
        assertThat(setting.getLanguagePrompts(Languages.GERMAN).getWriteGrammarPrompt()).isNull();
        assertThat(setting.getLanguagePrompts(Languages.JAPANESE).getWriteGrammarPrompt()).isEqualTo("Japanese grammar");
        assertThat(setting.getLanguagePrompts(Languages.CZECH).getFreeChatPrompt()).isNull();

        // opened again: the texts are there; emptied, the built-in prompt is used again
        UserPart again = new UserPart(null);
        again.create();
        assertThat(again.promptFieldForTest(Languages.GERMAN, LanguagePrompt.FREE_CHAT)[0]).isEqualTo("German chat");
        again.setPromptForTest(Languages.GERMAN, LanguagePrompt.FREE_CHAT, " ");
        again.saveForTest();
        assertThat(settingService.getOrCreate(UserSetting.class).getLanguagePrompts(Languages.GERMAN).getFreeChatPrompt())
                .isNull();
        assertThat(languageService.getFreeChatPrompt(german)).isEqualTo(LanguageDefaults.GERMAN.getFreeChatPrompt());
    }

    @Test
    void theSettingsKeepTheModelsOfTheTasks() throws Exception {
        AI byDefault = createAI();
        AI forChats = createAI();
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setDefaultModel(byDefault.getId());
        settingService.save(setting);

        UserPart part = new UserPart(null);
        part.create();
        ComboBox<AI> chat = part.taskModelFieldForTest(ModelTask.CHAT);
        assertThat(chat.getValue()).isNull();
        assertThat(chat.getPlaceholder()).as("the default model").contains(byDefault.getName());
        chat.setValue(chat.getListDataView().getItems().filter(model -> model.getId().equals(forChats.getId()))
                .findFirst().orElseThrow());
        part.saveForTest();
        assertThat(settingService.getOrCreate(UserSetting.class).getTaskModel(ModelTask.CHAT))
                .isEqualTo(forChats.getUuid());
        assertThat(settingService.getOrCreate(UserSetting.class).getTaskModel(ModelTask.TESTS)).isNull();

        UserPart again = new UserPart(null);
        again.create();
        assertThat(again.taskModelFieldForTest(ModelTask.CHAT).getValue().getId()).isEqualTo(forChats.getId());
        again.taskModelFieldForTest(ModelTask.CHAT).setValue(null);
        again.saveForTest();
        assertThat(settingService.getOrCreate(UserSetting.class).getTaskModel(ModelTask.CHAT)).isNull();
    }
}
