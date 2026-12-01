package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.NoteCategory;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.UserNote;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.UserNoteService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/**
 * Writes or edits one {@link UserNote}: the title (required), the category, the text and whether the lesson planner
 * gets it. An existing note can also be deleted (to the trash).
 */
@Configurable
public class NoteDialog extends Dialog {

    @Autowired
    private UserNoteService noteService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private Localization loc;

    private final UserNote note;
    private final Language language;
    private final Runnable onChange;

    TextField titleField;
    Select<NoteCategory> categorySelect;
    TextArea textField;
    Checkbox plannerBox;

    /**
     * @param note     the note to edit, {@code null} for a new one
     * @param language the profile a new note belongs to
     * @param onChange called after the note was saved or deleted
     */
    public NoteDialog(UserNote note, Language language, Runnable onChange) {
        this.note = note;
        this.language = language;
        this.onChange = onChange;
    }

    private boolean isNew() {
        return note == null || note.getId() == null;
    }

    public void create() {
        setHeaderTitle(loc.getValue(isNew() ? LL_L.LABEL_NEW_NOTE : L.LABEL_EDIT));
        setWidth("640px");
        setMaxWidth("100%");
        UserNote shown = note == null ? new UserNote() : note;

        FormLayout form = new FormLayout();
        form.setWidthFull();
        form.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1), new FormLayout.ResponsiveStep("480px", 2));

        titleField = new TextField(loc.getValue(LL_L.LABEL_TITLE));
        titleField.setRequired(true);
        titleField.setMaxLength(255);
        titleField.setValue(StringUtils.defaultString(shown.getTitle()));
        categorySelect = new Select<>();
        categorySelect.setLabel(loc.getValue(LL_L.LABEL_CATEGORY));
        categorySelect.setItems(NoteCategory.values());
        categorySelect.setItemLabelGenerator(category -> loc.getValue(category.getLabel()));
        categorySelect.setValue(shown.getCategory() == null ? NoteCategory.OTHER : shown.getCategory());
        form.add(titleField, categorySelect);

        textField = new TextArea(loc.getValue(LL_L.LABEL_TEXT));
        textField.setValue(StringUtils.defaultString(shown.getText()));
        textField.setMinRows(6);
        form.add(textField, 2);

        plannerBox = new Checkbox(loc.getValue(LL_L.LABEL_FOR_LESSON_PLANNER), shown.isForLessonPlanner());
        Span hint = new Span(loc.getValue(LL_L.MSG_FOR_LESSON_PLANNER_HINT));
        hint.addClassNames(CssStyles.WHITE_SPACE_NORMAL);
        form.add(plannerBox, 2);
        form.add(hint, 2);
        add(form);

        Button saveButton = new Button(loc.getValue(L.LABEL_SAVE), event -> save());
        saveButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button deleteButton = new Button(loc.getValue(L.LABEL_DELETE),
                event -> ConfirmDialog.show(loc.getValue(L.MSG_CONFIRM_DELETE), this::delete));
        deleteButton.addThemeVariants(ButtonVariant.LUMO_ERROR);
        deleteButton.setVisible(!isNew());
        Button cancelButton = new Button(loc.getValue(L.LABEL_CANCEL), event -> close());
        getFooter().add(deleteButton, cancelButton, saveButton);
    }

    /** Saves what the fields say; a missing title marks the field instead. */
    void save() {
        try {
            String title = StringUtils.trimToNull(titleField.getValue());
            if (title == null) {
                titleField.setInvalid(true);
                return;
            }
            // an existing one is loaded again, so a stale copy does not overwrite what changed meanwhile
            UserNote target = isNew() ? new UserNote() : noteService.find(note.getId());
            if (target == null) {
                close();
                onChange.run();
                return;
            }
            if (target.getLanguage() == null) {
                target.setLanguage(languageService.find(language));
            }
            target.setTitle(title);
            target.setCategory(categorySelect.getValue() == null ? NoteCategory.OTHER : categorySelect.getValue());
            target.setText(StringUtils.trimToNull(textField.getValue()));
            target.setForLessonPlanner(plannerBox.getValue());
            noteService.save(target);
            close();
            onChange.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Deletes the note (to the trash). */
    void delete() {
        try {
            UserNote target = noteService.find(note.getId());
            if (target != null) {
                noteService.delete(target, false);
            }
            close();
            onChange.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Only for the tests: fills the fields and clicks <i>Save</i>. */
    public void saveForTest(String title, NoteCategory category, String text, boolean forLessonPlanner) {
        titleField.setValue(title);
        categorySelect.setValue(category);
        textField.setValue(text);
        plannerBox.setValue(forLessonPlanner);
        save();
    }
}
