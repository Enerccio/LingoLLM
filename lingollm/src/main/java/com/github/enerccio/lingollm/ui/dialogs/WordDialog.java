package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;
import java.util.Set;

/**
 * Edits one {@link Word} of the learner, or makes a new one: the writing and the reading (fixed for an existing word,
 * they are what the word is), the meanings, the CEFR level and the SRS level. A default word of the language is stored
 * by the first save; <i>Reset to default</i> removes the stored copy of a default word, <i>Delete</i> moves a word of
 * the learner's own (one the language doesn't have) to the trash.
 */
@Configurable
public class WordDialog extends Dialog {

    /** Called after the word was saved, reset or deleted. */
    @FunctionalInterface
    public interface WordChanged {
        void changed();
    }

    @Autowired
    private WordService wordService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private Localization loc;

    private final Word word;
    private final Language language;
    private final Set<String> defaultKeys;
    private final WordChanged onChange;

    private TextField nameField;
    private TextField readingField;
    private TextArea meaningsField;
    private ComboBox<CEFR> levelCombo;
    private ComboBox<SrsLevel> srsCombo;
    private ComboBox<SrsLevel> reverseSrsCombo;

    /**
     * @param word        the word as the learner has it (stored or the default), null for a new one
     * @param language    the profile a new word belongs to
     * @param defaultKeys the {@link Word#getKey() keys} of the default words of the language
     */
    public WordDialog(Word word, Language language, Set<String> defaultKeys, WordChanged onChange) {
        this.word = word;
        this.language = language;
        this.defaultKeys = defaultKeys == null ? Set.of() : defaultKeys;
        this.onChange = onChange;
    }

    private boolean isNew() {
        return word == null;
    }

    public void create() {
        setHeaderTitle(loc.getValue(isNew() ? LL_L.LABEL_NEW_WORD : L.LABEL_EDIT));
        setWidth("560px");
        setMaxWidth("100%");

        FormLayout form = new FormLayout();
        form.setWidthFull();
        form.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1));

        nameField = new TextField();
        nameField.setWidthFull();
        nameField.setRequired(true);
        nameField.setMaxLength(64);
        nameField.setReadOnly(!isNew());
        form.addFormItem(nameField, loc.getValue(LL_L.LABEL_WORD));
        readingField = new TextField();
        readingField.setWidthFull();
        readingField.setMaxLength(64);
        readingField.setReadOnly(!isNew());
        readingField.setHelperText(isNew() ? loc.getValue(LL_L.MSG_WORD_READING_HINT) : null);
        form.addFormItem(readingField, loc.getValue(LL_L.LABEL_READING));
        meaningsField = new TextArea();
        meaningsField.setWidthFull();
        meaningsField.setHelperText(loc.getValue(LL_L.MSG_GLYPH_LIST_SEPARATOR_HINT));
        form.addFormItem(meaningsField, loc.getValue(LL_L.LABEL_MEANINGS));
        levelCombo = new ComboBox<>();
        levelCombo.setWidthFull();
        levelCombo.setItems(CEFR.values());
        levelCombo.setItemLabelGenerator(level -> loc.getValue(level.getLabel()));
        levelCombo.setClearButtonVisible(true);
        form.addFormItem(levelCombo, loc.getValue(LL_L.LABEL_LEVEL));
        srsCombo = new ComboBox<>();
        srsCombo.setWidthFull();
        srsCombo.setItems(SrsLevel.values());
        srsCombo.setItemLabelGenerator(level -> loc.getValue(level.getLabel()));
        form.addFormItem(srsCombo, loc.getValue(LL_L.LABEL_SRS_LEVEL));
        reverseSrsCombo = GlyphDialog.srsCombo(loc);
        form.addFormItem(reverseSrsCombo, loc.getValue(LL_L.LABEL_REVERSE_SRS_LEVEL));
        add(form);

        if (isNew()) {
            srsCombo.setValue(SrsLevel.NONE);
            reverseSrsCombo.setValue(SrsLevel.NONE);
        } else {
            nameField.setValue(StringUtils.defaultString(word.getName()));
            readingField.setValue(StringUtils.defaultString(word.getReading()));
            meaningsField.setValue(String.join(", ", word.getMeanings()));
            levelCombo.setValue(word.getLevel());
            srsCombo.setValue(word.getSrsLevel());
            reverseSrsCombo.setValue(word.getReverseSrsLevel());
        }

        Button saveButton = new Button(loc.getValue(L.LABEL_SAVE), event -> save());
        saveButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        boolean stored = !isNew() && word.isStored();
        boolean hasDefault = !isNew() && defaultKeys.contains(word.getKey());
        Button resetButton = new Button(loc.getValue(L.LABEL_RESET_TO_DEFAULT), event -> reset());
        resetButton.addThemeVariants(ButtonVariant.LUMO_ERROR);
        resetButton.setVisible(stored && hasDefault);
        Button deleteButton = new Button(loc.getValue(L.LABEL_DELETE),
                event -> ConfirmDialog.show(loc.getValue(L.MSG_CONFIRM_DELETE), this::delete));
        deleteButton.addThemeVariants(ButtonVariant.LUMO_ERROR);
        deleteButton.setVisible(stored && !hasDefault);
        Button cancelButton = new Button(loc.getValue(L.LABEL_CANCEL), event -> close());
        getFooter().add(resetButton, deleteButton, cancelButton, saveButton);
    }

    void save() {
        try {
            String name = StringUtils.trimToNull(nameField.getValue());
            if (name == null) {
                nameField.setInvalid(true);
                return;
            }
            String reading = StringUtils.trimToEmpty(readingField.getValue());
            Language profile = languageService.find(language);
            Word target;
            if (isNew()) {
                if (exists(profile, name, reading)) {
                    nameField.setErrorMessage(String.format(loc.getValue(LL_L.ERROR_WORD_EXISTS), name));
                    nameField.setInvalid(true);
                    return;
                }
                target = new Word();
                target.setName(name);
                target.setReading(reading);
            } else {
                // a stored word is loaded again, so a stale copy does not overwrite what changed meanwhile (a sync)
                target = word.isStored() ? wordService.find(word.getId()) : word;
                if (target == null) {
                    close();
                    onChange.changed();
                    return;
                }
            }
            if (target.getLanguage() == null) {
                target.setLanguage(profile);
            }
            target.setMeanings(GlyphDialog.split(meaningsField.getValue()));
            target.setLevel(levelCombo.getValue());
            target.setSrsLevel(srsCombo.getValue() == null ? SrsLevel.NONE : srsCombo.getValue());
            target.setReverseSrsLevel(reverseSrsCombo.getValue());
            wordService.save(target);
            close();
            onChange.changed();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Whether the profile has the word already: stored, or a default of the language. */
    private boolean exists(Language profile, String name, String reading) throws Exception {
        String key = Word.key(name, reading);
        if (defaultKeys.contains(key)) {
            return true;
        }
        List<Word> stored = wordService.findByNames(profile, List.of(name));
        return stored.stream().anyMatch(other -> other.getKey().equals(key));
    }

    void reset() {
        try {
            wordService.reset(word);
            close();
            onChange.changed();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    void delete() {
        try {
            Word loaded = wordService.find(word.getId());
            if (loaded != null) {
                wordService.delete(loaded, false);
            }
            close();
            onChange.changed();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Only for the tests: fills the form. */
    void fill(String name, String reading, String meanings, CEFR level, SrsLevel srs) {
        if (isNew()) {
            nameField.setValue(name);
            readingField.setValue(reading);
        }
        meaningsField.setValue(meanings);
        levelCombo.setValue(level);
        srsCombo.setValue(srs);
    }

    /** Only for the tests: sets the level of reading → writing. */
    void fillReverse(SrsLevel srs) {
        reverseSrsCombo.setValue(srs);
    }

    /** Only for the tests: the error of the writing, null when there is none. */
    String nameError() {
        return nameField.isInvalid() ? nameField.getErrorMessage() : null;
    }
}
