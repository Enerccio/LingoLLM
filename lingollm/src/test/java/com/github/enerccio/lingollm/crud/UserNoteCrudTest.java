package com.github.enerccio.lingollm.crud;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.NoteCategory;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.UserNote;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.UserNoteService;
import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class UserNoteCrudTest extends ExtendableCrudContract<UserNote> {

    @Autowired
    private UserNoteService noteService;

    @Autowired
    private LanguageService languageService;

    @Override
    protected OwnedService<UserNote, ?> service() {
        return noteService;
    }

    @Override
    protected UserNote newEntity() throws Exception {
        Language language = new Language();
        language.setLanguage(Languages.GERMAN);
        language.setNameOverride(uniqueName("german"));
        UserNote note = new UserNote();
        note.setLanguage(languageService.save(language));
        note.setTitle("Separable verbs");
        note.setCategory(NoteCategory.GRAMMAR);
        note.setText("The prefix goes to the end.");
        note.setForLessonPlanner(true);
        return note;
    }

    @Override
    protected void assertCreated(UserNote loaded) {
        assertThat(loaded.getTitle()).isEqualTo("Separable verbs");
        assertThat(loaded.getCategory()).isEqualTo(NoteCategory.GRAMMAR);
        assertThat(loaded.getText()).isEqualTo("The prefix goes to the end.");
        assertThat(loaded.isForLessonPlanner()).isTrue();
        assertThat(loaded.getLanguage()).isNotNull();
    }

    @Override
    protected void modify(UserNote entity) {
        entity.setCategory(NoteCategory.WORDS);
        entity.setForLessonPlanner(false);
    }

    @Override
    protected void assertModified(UserNote loaded) {
        assertThat(loaded.getTitle()).isEqualTo("Separable verbs");
        assertThat(loaded.getCategory()).isEqualTo(NoteCategory.WORDS);
        assertThat(loaded.isForLessonPlanner()).isFalse();
    }
}
