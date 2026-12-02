package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.collections.NoteCategory;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.UserNote;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.domain.service.UserNoteService;
import com.github.enerccio.lingollm.domain.model.impl.settings.UserSetting;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.workspace.ModelChooser;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.combobox.ComboBox;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The settings of a profile: its name, note and study settings are saved; deleting it takes what belongs to it along.
 */
class LanguageSettingsDialogTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private UserNoteService noteService;

    @Autowired
    private StudyService studyService;

    @Autowired
    private SettingService settingService;

    @Autowired
    private Language currentLanguage;

    private Language language;
    private UI ui;

    @BeforeEach
    void profile() throws Exception {
        login();
        ui = new UI();
        UI.setCurrent(ui);
        Language l = new Language();
        l.setLanguage(Languages.CZECH);
        l.setNameOverride("Czech");
        language = languageService.save(l);
    }

    @AfterEach
    void noUi() {
        UI.setCurrent(null);
    }

    @Test
    void savesTheSettingsAndDeletesTheProfile() throws Exception {
        List<Language> saved = new ArrayList<>();
        List<Language> deleted = new ArrayList<>();
        LanguageSettingsDialog dialog = new LanguageSettingsDialog(language, saved::add, deleted::add);
        dialog.create();
        assertThat(dialog.nameField.getValue()).isEqualTo("Czech");
        assertThat(dialog.repeatSelect.getValue()).isEqualTo(LanguageSettingsDialog.Repeat.DEFAULT);

        dialog.nameField.setValue("  ");
        dialog.save();
        assertThat(saved).isEmpty();

        dialog.nameField.setValue(" Čeština ");
        dialog.noteField.setValue("for the trip");
        dialog.repeatSelect.setValue(LanguageSettingsDialog.Repeat.NO);
        dialog.newCardsField.setValue(5);
        dialog.save();
        Language loaded = languageService.find(language.getId());
        assertThat(saved).hasSize(1);
        assertThat(loaded.getNameOverride()).isEqualTo("Čeština");
        assertThat(loaded.getNote()).isEqualTo("for the trip");
        assertThat(loaded.getStudyRepeatFailed()).isFalse();
        assertThat(studyService.newCardLimit(loaded)).isEqualTo(5);

        UserNote note = new UserNote();
        note.setLanguage(loaded);
        note.setTitle("Háčky");
        note.setCategory(NoteCategory.OTHER);
        note = noteService.save(note);
        LanguageSettingsDialog again = new LanguageSettingsDialog(loaded, saved::add, deleted::add);
        again.create();
        again.delete();
        assertThat(deleted).hasSize(1);
        assertThat(languageService.find(language.getId()).isDeleted()).isTrue();
        assertThat(noteService.find(note.getId()).isDeleted()).isTrue();
    }

    @Test
    void theModelOfTheProfileWinsOverTheDefaultModel() throws Exception {
        AI first = createAI();
        AI second = createAI();
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setDefaultModel(first.getId());
        settingService.save(setting);
        currentLanguage.setId(language.getId());
        try {
            assertThat(chosen()).isEqualTo(first.getId());

            LanguageSettingsDialog dialog = new LanguageSettingsDialog(language, profile -> {
            }, profile -> {
            });
            dialog.create();
            assertThat(dialog.modelCombo.getValue()).isNull();
            assertThat(dialog.modelCombo.getPlaceholder()).contains(first.getName());
            dialog.modelCombo.setValue(dialog.modelCombo.getListDataView().getItems()
                    .filter(model -> model.getId().equals(second.getId())).findFirst().orElseThrow());
            dialog.save();
            assertThat(languageService.find(language.getId()).getModel()).isEqualTo(second.getUuid());
            assertThat(chosen()).isEqualTo(second.getId());

            // a model the user can no longer use is passed over
            aiService.delete(aiService.find(second.getId()), false);
            assertThat(chosen()).isEqualTo(first.getId());

            LanguageSettingsDialog again = new LanguageSettingsDialog(language, profile -> {
            }, profile -> {
            });
            again.create();
            assertThat(again.modelCombo.getValue()).isNull();
            again.save();
            assertThat(languageService.find(language.getId()).getModel()).isNull();
        } finally {
            currentLanguage.setId(null);
        }
    }

    @Test
    void theModelOfATaskWinsOverTheModelsOfTheProfileAndTheUser() throws Exception {
        AI byDefault = createAI();
        AI ofProfile = createAI();
        AI forTests = createAI();
        AI usersGrading = createAI();
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setDefaultModel(byDefault.getId());
        setting.setTaskModel(ModelTask.GRADING, usersGrading.getUuid());
        settingService.save(setting);
        currentLanguage.setId(language.getId());
        try {
            // the user's settings: the model of the task, else the default model
            assertThat(chosen(ModelTask.GRADING)).isEqualTo(usersGrading.getId());
            assertThat(chosen(ModelTask.TESTS)).isEqualTo(byDefault.getId());

            LanguageSettingsDialog dialog = new LanguageSettingsDialog(language, profile -> {
            }, profile -> {
            });
            dialog.create();
            assertThat(dialog.taskModels.isOpened()).as("closed while no task has a model").isFalse();
            assertThat(dialog.taskCombos.get(ModelTask.GRADING).getPlaceholder()).contains(usersGrading.getName());
            assertThat(dialog.taskCombos.get(ModelTask.TESTS).getPlaceholder()).contains(byDefault.getName());
            dialog.modelCombo.setValue(pick(dialog.modelCombo.getListDataView().getItems().toList(), ofProfile));
            assertThat(dialog.taskCombos.get(ModelTask.GRADING).getPlaceholder()).as("the model of the profile")
                    .contains(ofProfile.getName());
            ComboBox<AI> tests = dialog.taskCombos.get(ModelTask.TESTS);
            tests.setValue(pick(tests.getListDataView().getItems().toList(), forTests));
            dialog.save();

            Language saved = languageService.find(language.getId());
            assertThat(saved.getTaskModel(ModelTask.TESTS)).isEqualTo(forTests.getUuid());
            assertThat(saved.getTaskModel(ModelTask.GRADING)).isNull();
            // the profile: the model of the task, else the model of the profile, which wins over the user's task
            assertThat(chosen(ModelTask.TESTS)).isEqualTo(forTests.getId());
            assertThat(chosen(ModelTask.GRADING)).isEqualTo(ofProfile.getId());
            assertThat(chosen(ModelTask.CHAT)).isEqualTo(ofProfile.getId());

            LanguageSettingsDialog again = new LanguageSettingsDialog(language, profile -> {
            }, profile -> {
            });
            again.create();
            assertThat(again.taskModels.isOpened()).isTrue();
            assertThat(again.taskCombos.get(ModelTask.TESTS).getValue().getId()).isEqualTo(forTests.getId());
            again.taskCombos.get(ModelTask.TESTS).setValue(null);
            again.modelCombo.setValue(null);
            again.save();
            assertThat(languageService.find(language.getId()).getTaskModel(ModelTask.TESTS)).isNull();
            assertThat(chosen(ModelTask.TESTS)).isEqualTo(byDefault.getId());
            assertThat(chosen(ModelTask.GRADING)).isEqualTo(usersGrading.getId());
        } finally {
            currentLanguage.setId(null);
        }
    }

    @Test
    void aGivenModelIsTakenOnlyWhenNoSettingNamesOne() throws Exception {
        AI first = createAI();
        AI second = createAI();
        assertThat(chosen(ModelTask.GRADING, second)).as("instead of asking").isEqualTo(second.getId());
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setTaskModel(ModelTask.GRADING, first.getUuid());
        settingService.save(setting);
        assertThat(chosen(ModelTask.GRADING, second)).isEqualTo(first.getId());
    }

    private static AI pick(List<AI> items, AI model) {
        return items.stream().filter(item -> item.getId().equals(model.getId())).findFirst().orElseThrow();
    }

    private Long chosen() throws Exception {
        return chosen(ModelTask.LESSONS);
    }

    private Long chosen(ModelTask task) throws Exception {
        return chosen(task, null);
    }

    private Long chosen(ModelTask task, AI fallback) throws Exception {
        List<AI> chosen = new ArrayList<>();
        new ModelChooser().choose(task, "models", LL_L.MSG_LESSON_NO_MODEL, fallback, chosen::add);
        assertThat(chosen).hasSize(1);
        return chosen.getFirst().getId();
    }
}
