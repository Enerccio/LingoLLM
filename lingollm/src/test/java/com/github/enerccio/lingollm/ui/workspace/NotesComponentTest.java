package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.NoteCategory;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.UserNote;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.UserNoteService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.dialogs.NoteDialog;
import com.github.enerccio.lingollm.ui.lang.languages.German;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Notes tab: notes are written in their dialog, listed newest first, filtered by category, marked for the lesson
 * planner in the list and deleted to the trash.
 */
class NotesComponentTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private UserNoteService noteService;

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
        l.setUserGrade(CEFR.A1);
        language = languageService.save(l);
    }

    @AfterEach
    void noUi() {
        UI.setCurrent(null);
    }

    private void write(String title, NoteCategory category, String text, boolean planner) {
        NoteDialog dialog = new NoteDialog(null, language, () -> {
        });
        dialog.create();
        dialog.saveForTest(title, category, text, planner);
    }

    @Test
    void notesAreWrittenFilteredMarkedAndDeleted() throws Exception {
        German german = new German(Languages.GERMAN, null);
        german.setLanguage(language);
        NotesComponent tab = new NotesComponent(german);
        tab.create();
        assertThat(tab.shownNotes()).isEmpty();

        // a note without a title is not saved
        write("  ", NoteCategory.OTHER, "nothing", false);
        assertThat(noteService.findAllForUser(language)).isEmpty();

        write("Dative", NoteCategory.GRAMMAR, "mit, bei, nach", true);
        Thread.sleep(5);
        write("Kitchen", NoteCategory.WORDS, "der Löffel\ndie Gabel", false);
        tab.refresh();
        assertThat(tab.shownNotes()).extracting(UserNote::getTitle).containsExactly("Kitchen", "Dative");
        assertThat(NotesComponent.preview(tab.shownNotes().getFirst())).isEqualTo("der Löffel die Gabel");
        assertThat(noteService.findForLessonPlanner(language)).extracting(UserNote::getTitle)
                .containsExactly("Dative");

        tab.categoryFilter().setValue(NoteCategory.GRAMMAR);
        assertThat(tab.shownNotes()).extracting(UserNote::getTitle).containsExactly("Dative");
        tab.categoryFilter().setValue(null);
        assertThat(tab.shownNotes()).hasSize(2);

        // the check box in the list
        UserNote kitchen = tab.shownNotes().getFirst();
        tab.setForLessonPlanner(kitchen, true);
        assertThat(noteService.findForLessonPlanner(language)).extracting(UserNote::getTitle)
                .containsExactlyInAnyOrder("Dative", "Kitchen");

        // editing keeps the note, deleting puts it in the trash
        NoteDialog edit = new NoteDialog(noteService.find(kitchen.getId()), language, tab::refresh);
        edit.create();
        edit.saveForTest("Kitchen things", NoteCategory.WORDS, "der Topf", false);
        assertThat(noteService.find(kitchen.getId()).getTitle()).isEqualTo("Kitchen things");
        assertThat(noteService.find(kitchen.getId()).isForLessonPlanner()).isFalse();
        tab.delete(noteService.find(kitchen.getId()));
        assertThat(tab.shownNotes()).extracting(UserNote::getTitle).containsExactly("Dative");
        assertThat(noteService.find(kitchen.getId()).isDeleted()).isTrue();
    }
}
