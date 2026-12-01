package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.NoteCategory;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.UserNote;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.domain.service.UserNoteService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.vaadin.flow.component.UI;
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
}
