package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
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

import java.util.Arrays;
import java.util.List;

/**
 * Makes or edits one {@link Grammar} point: the pattern (required, unique in the profile), reading, meaning, CEFR
 * level, SRS level, explanation and examples (one per line). An existing one can also be deleted (to the trash).
 */
@Configurable
public class GrammarDialog extends Dialog {

    /** Called after the grammar point was saved or deleted. */
    @FunctionalInterface
    public interface GrammarChanged {
        void changed();
    }

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private Localization loc;

    private final Grammar grammar;
    private final Language language;
    private final GrammarChanged onChange;

    TextField patternField;
    TextField readingField;
    TextField meaningField;
    ComboBox<CEFR> levelCombo;
    ComboBox<SrsLevel> srsCombo;
    TextArea explanationField;
    TextArea examplesField;

    /**
     * @param grammar  the grammar point to edit, {@code null} for a new one
     * @param language the profile a new grammar point belongs to
     */
    public GrammarDialog(Grammar grammar, Language language, GrammarChanged onChange) {
        this.grammar = grammar;
        this.language = language;
        this.onChange = onChange;
    }

    private boolean isNew() {
        return grammar == null || grammar.getId() == null;
    }

    public void create() {
        setHeaderTitle(loc.getValue(isNew() ? LL_L.LABEL_NEW_GRAMMAR : L.LABEL_EDIT));
        setWidth("640px");
        setMaxWidth("100%");
        Grammar shown = grammar == null ? new Grammar() : grammar;

        FormLayout form = new FormLayout();
        form.setWidthFull();
        form.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1), new FormLayout.ResponsiveStep("480px", 2));

        patternField = new TextField(loc.getValue(LL_L.LABEL_PATTERN));
        patternField.setRequired(true);
        patternField.setValue(StringUtils.defaultString(shown.getName()));
        readingField = new TextField(loc.getValue(LL_L.LABEL_READING));
        readingField.setValue(StringUtils.defaultString(shown.getReading()));
        meaningField = new TextField(loc.getValue(LL_L.LABEL_MEANING));
        meaningField.setValue(StringUtils.defaultString(shown.getMeaning()));
        form.add(patternField, readingField);
        form.add(meaningField, 2);

        levelCombo = new ComboBox<>(loc.getValue(LL_L.LABEL_LEVEL));
        levelCombo.setItems(CEFR.values());
        levelCombo.setItemLabelGenerator(level -> loc.getValue(level.getLabel()));
        levelCombo.setClearButtonVisible(true);
        levelCombo.setValue(shown.getLevel());
        srsCombo = new ComboBox<>(loc.getValue(LL_L.LABEL_SRS_LEVEL));
        srsCombo.setItems(SrsLevel.values());
        srsCombo.setItemLabelGenerator(level -> loc.getValue(level.getLabel()));
        srsCombo.setValue(shown.getSrsLevel());
        form.add(levelCombo, srsCombo);

        explanationField = new TextArea(loc.getValue(LL_L.LABEL_EXPLANATION));
        explanationField.setValue(StringUtils.defaultString(shown.getExplanation()));
        form.add(explanationField, 2);
        examplesField = new TextArea(loc.getValue(LL_L.LABEL_EXAMPLES));
        examplesField.setHelperText(loc.getValue(LL_L.MSG_EXAMPLES_HINT));
        examplesField.setValue(String.join("\n", shown.getExamples()));
        form.add(examplesField, 2);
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

    /** The lines of the examples field that are not blank. */
    static List<String> lines(String value) {
        return Arrays.stream(StringUtils.defaultString(value).split("\\R"))
                .map(String::trim)
                .filter(StringUtils::isNotEmpty)
                .toList();
    }

    /** Saves what the fields say; a missing or duplicate pattern marks the field instead. */
    void save() {
        try {
            String pattern = StringUtils.trimToNull(patternField.getValue());
            if (pattern == null) {
                patternField.setInvalid(true);
                return;
            }
            // an existing one is loaded again, so a stale copy does not overwrite what changed meanwhile
            Grammar target = isNew() ? new Grammar() : grammarService.find(grammar.getId());
            if (target == null) {
                close();
                onChange.changed();
                return;
            }
            Language profile = target.getLanguage() != null ? target.getLanguage() : languageService.find(language);
            target.setName(pattern);
            if (grammarService.isDuplicate(profile, target)) {
                patternField.setErrorMessage(String.format(loc.getValue(LL_L.ERROR_GRAMMAR_EXISTS), pattern));
                patternField.setInvalid(true);
                return;
            }
            target.setLanguage(profile);
            target.setReading(StringUtils.trimToNull(readingField.getValue()));
            target.setMeaning(StringUtils.trimToNull(meaningField.getValue()));
            target.setLevel(levelCombo.getValue());
            target.setSrsLevel(srsCombo.getValue());
            target.setExplanation(StringUtils.trimToNull(explanationField.getValue()));
            target.setExamples(lines(examplesField.getValue()));
            grammarService.save(target);
            close();
            onChange.changed();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void delete() {
        try {
            Grammar target = grammarService.find(grammar.getId());
            if (target != null) {
                grammarService.delete(target, false);
            }
            close();
            onChange.changed();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }
}
