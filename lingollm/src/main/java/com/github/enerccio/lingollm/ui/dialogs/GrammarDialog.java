package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.model.GrammarSentence;
import com.github.enerccio.lingollm.domain.service.GrammarWritingService;
import com.github.enerccio.lingollm.domain.service.GrammarWritingService.GrammarCallback;
import com.github.enerccio.lingollm.ui.components.GrammarSentenceView;
import com.github.enerccio.lingollm.ui.workspace.ModelChooser;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.details.Details;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.server.VaadinSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.context.request.RequestAttributes;
import java.util.ArrayList;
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
 * level, SRS level, explanation and examples (one per line), and the example sentences with the grammar marked (used by
 * the grammar reviews; one can be removed). An existing one can also be deleted (to the trash), and the model can write
 * it ({@link GrammarWritingService}): <i>Write with AI</i> writes the explanation (shown in its field, kept by Save)
 * and sentences, <i>More sentences</i> only sentences; what it writes is saved at once.
 */
@Configurable
public class GrammarDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(GrammarDialog.class);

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

    @Autowired
    private GrammarWritingService writingService;

    private final Grammar grammar;
    private final Language language;
    private final GrammarChanged onChange;

    TextField patternField;
    TextField readingField;
    TextField meaningField;
    ComboBox<CEFR> levelCombo;
    ComboBox<SrsLevel> srsCombo;
    TextArea explanationField;
    TextField clueField;
    TextArea examplesField;
    private final List<GrammarSentence> sentences = new ArrayList<>();
    private final Div sentenceList = new Div();
    private Button writeButton;
    private Button moreButton;
    private CancellationToken writing;
    private TestGenerationDialog writingDialog;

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
        clueField = new TextField(loc.getValue(LL_L.LABEL_CLUE));
        clueField.setHelperText(loc.getValue(LL_L.MSG_CLUE_HELP));
        clueField.setValue(StringUtils.defaultString(shown.getClue()));
        form.add(clueField, 2);
        examplesField = new TextArea(loc.getValue(LL_L.LABEL_EXAMPLES));
        examplesField.setHelperText(loc.getValue(LL_L.MSG_EXAMPLES_HINT));
        examplesField.setValue(String.join("\n", shown.getExamples()));
        form.add(examplesField, 2);
        sentences.addAll(shown.getSentences());
        Span sentencesTitle = new Span(loc.getValue(LL_L.LABEL_MARKED_SENTENCES));
        sentencesTitle.addClassName(CssStyles.TEXT_SEMIBOLD);
        form.add(sentencesTitle, 2);
        form.add(sentenceList, 2);
        form.add(createSentenceForm(), 2);
        renderSentences();
        add(form);

        Button saveButton = new Button(loc.getValue(L.LABEL_SAVE), event -> save());
        saveButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button deleteButton = new Button(loc.getValue(L.LABEL_DELETE),
                event -> ConfirmDialog.show(loc.getValue(L.MSG_CONFIRM_DELETE), this::delete));
        deleteButton.addThemeVariants(ButtonVariant.LUMO_ERROR);
        deleteButton.setVisible(!isNew());
        Button cancelButton = new Button(loc.getValue(L.LABEL_CANCEL), event -> close());
        writeButton = new Button(loc.getValue(LL_L.LABEL_WRITE_WITH_AI), VaadinIcon.MAGIC.create(),
                event -> write(true));
        moreButton = new Button(loc.getValue(LL_L.LABEL_MORE_SENTENCES), VaadinIcon.PLUS.create(),
                event -> write(false));
        writeButton.setVisible(!isNew());
        moreButton.setVisible(!isNew());
        getFooter().add(deleteButton, writeButton, moreButton, cancelButton, saveButton);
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
            target.setClue(StringUtils.trimToNull(clueField.getValue()));
            target.setExamples(lines(examplesField.getValue()));
            target.setSentences(sentences);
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

    /** The marked sentences: the grammar in bold, the translation below, a button that removes one. */
    private void renderSentences() {
        sentenceList.removeAll();
        if (sentences.isEmpty()) {
            Span empty = new Span(loc.getValue(LL_L.MSG_NO_MARKED_SENTENCES));
            empty.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.WHITE_SPACE_NORMAL);
            sentenceList.add(empty);
            return;
        }
        for (GrammarSentence sentence : List.copyOf(sentences)) {
            Div text = GrammarSentenceView.sentence(sentence);
            text.addClassName(CssStyles.WHITE_SPACE_NORMAL);
            List<String> notes = new ArrayList<>();
            if (StringUtils.isNotBlank(sentence.hint())) {
                notes.add(loc.getValue(LL_L.LABEL_HINT) + ": " + sentence.hint());
            }
            if (StringUtils.isNotBlank(sentence.reading())) {
                notes.add(loc.getValue(LL_L.LABEL_READING) + ": " + sentence.reading());
            }
            if (StringUtils.isNotBlank(sentence.cue())) {
                notes.add(loc.getValue(LL_L.LABEL_CUE) + ": " + sentence.cue());
            }
            if (!sentence.alternatives().isEmpty()) {
                notes.add(loc.getValue(LL_L.LABEL_ALTERNATIVES) + ": " + String.join("; ", sentence.alternatives()));
            }
            if (!sentence.nearMisses().isEmpty()) {
                notes.add(loc.getValue(LL_L.LABEL_NEAR_MISSES) + ": " + String.join("; ",
                        sentence.nearMisses().stream().map(GrammarSentence.NearMiss::answer).toList()));
            }
            if (!notes.isEmpty()) {
                Span details = new Span(" (" + String.join(" · ", notes) + ")");
                details.addClassName(CssStyles.TEXT_SECONDARY);
                text.add(details);
            }
            Div translation = GrammarSentenceView.translation(sentence);
            translation.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.WHITE_SPACE_NORMAL);
            Button remove = new Button(VaadinIcon.CLOSE_SMALL.create(), event -> {
                sentences.remove(sentence);
                renderSentences();
            });
            remove.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
            remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
            HorizontalLayout row = new HorizontalLayout(new Div(text, translation), remove);
            row.setWidthFull();
            row.setFlexGrow(1, row.getComponentAt(0));
            sentenceList.add(row);
        }
    }

    /**
     * The fields of a sentence written by hand: the sentence, the blanked part (copied from it, split grammar with
     * {@value GrammarSentence#PART_SEPARATOR}), the hint, the reading, the cue, other right answers (separated by
     * {@code ;}) and the translation; <i>Add sentence</i> puts it
     * in the list (kept by Save) when the blanked part is in the sentence.
     */
    private Component createSentenceForm() {
        TextField sentenceField = new TextField(loc.getValue(LL_L.LABEL_SENTENCE));
        TextField targetField = new TextField(loc.getValue(LL_L.LABEL_BLANKED_PART));
        targetField.setHelperText(loc.getValue(LL_L.MSG_BLANKED_PART_HELP));
        TextField hintField = new TextField(loc.getValue(LL_L.LABEL_HINT));
        hintField.setHelperText(loc.getValue(LL_L.MSG_HINT_HELP));
        TextField readingField = new TextField(loc.getValue(LL_L.LABEL_READING));
        TextField cueField = new TextField(loc.getValue(LL_L.LABEL_CUE));
        cueField.setHelperText(loc.getValue(LL_L.MSG_CUE_HELP));
        TextField alternativesField = new TextField(loc.getValue(LL_L.LABEL_ALTERNATIVES));
        alternativesField.setHelperText(loc.getValue(LL_L.MSG_ALTERNATIVES_HELP));
        TextField translationField = new TextField(loc.getValue(LL_L.LABEL_TRANSLATION));
        translationField.setHelperText(loc.getValue(LL_L.MSG_TRANSLATION_BOLD_HELP));
        Button add = new Button(loc.getValue(LL_L.LABEL_ADD_SENTENCE), VaadinIcon.PLUS.create(), event -> {
            GrammarSentence sentence = new GrammarSentence(StringUtils.trimToNull(sentenceField.getValue()),
                    StringUtils.trimToNull(targetField.getValue()), StringUtils.trimToNull(translationField.getValue()),
                    StringUtils.trimToNull(hintField.getValue()), StringUtils.trimToNull(readingField.getValue()),
                    StringUtils.trimToNull(cueField.getValue()), Arrays.asList(alternativesField.getValue().split(";")),
                    List.of());
            if (!sentence.isValid()) {
                targetField.setErrorMessage(loc.getValue(LL_L.ERROR_SENTENCE_TARGET));
                targetField.setInvalid(true);
                return;
            }
            targetField.setInvalid(false);
            sentences.add(sentence);
            List.of(sentenceField, targetField, hintField, readingField, cueField, alternativesField, translationField)
                    .forEach(TextField::clear);
            renderSentences();
        });
        FormLayout fields = new FormLayout(sentenceField, targetField, hintField, readingField, cueField,
                alternativesField, translationField);
        fields.setColspan(sentenceField, 2);
        fields.setColspan(translationField, 2);
        Details details = new Details(loc.getValue(LL_L.LABEL_ADD_SENTENCE), new Div(fields, add));
        details.addClassName(CssStyles.FULL_WIDTH);
        return details;
    }

    /** Has the model write the grammar point: the explanation too, or only more sentences. */
    void write(boolean explanation) {
        if (writing != null || isNew()) {
            return;
        }
        try {
            new ModelChooser().choose(ModelTask.GRAMMAR, loc.getValue(LL_L.LABEL_WRITING_GRAMMAR),
                    LL_L.MSG_LESSON_NO_MODEL, ai -> startWriting(ai, explanation));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void startWriting(AI ai, boolean explanation) {
        UI ui = UI.getCurrent();
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        try {
            writingDialog = new TestGenerationDialog(LL_L.LABEL_WRITING_GRAMMAR, this::stopWriting);
            writingDialog.create();
            writingDialog.setStatus(loc.getValue(LL_L.LABEL_WRITING_GRAMMAR));
            writingDialog.open();
            writing = new CancellationToken();
            updateWriteButtons();
            CancellationToken token = writingService.write(grammar, ai, explanation, new GrammarCallback() {
                @Override
                public void onWritten(Grammar written) {
                    access(ui, attributes, () -> {
                        if (writing == null) {
                            return;
                        }
                        stopWriting();
                        if (explanation) {
                            explanationField.setValue(StringUtils.defaultString(written.getExplanation()));
                        }
                        if (explanation || clueField.isEmpty()) {
                            clueField.setValue(StringUtils.defaultString(written.getClue()));
                        }
                        // the new sentences after those kept here
                        for (GrammarSentence sentence : written.getSentences()) {
                            if (!sentences.contains(sentence)) {
                                sentences.add(sentence);
                            }
                        }
                        renderSentences();
                        onChange.changed();
                    });
                }

                @Override
                public void onError(Throwable error) {
                    access(ui, attributes, () -> {
                        if (writing == null) {
                            return;
                        }
                        stopWriting();
                        Notification.error(String.format(loc.getValue(LL_L.MSG_GRAMMAR_NOT_WRITTEN),
                                InferenceErrors.messageOf(loc, error)), Notification.DURATION_INFINITE);
                    });
                }

                @Override
                public void onCancel() {
                    access(ui, attributes, () -> stopWriting());
                }
            });
            if (writing != null) {
                writing = token;
            }
        } catch (Exception e) {
            stopWriting();
            UIUtils.internalServerError(loc, e);
        }
    }

    private void stopWriting() {
        CancellationToken token = writing;
        writing = null;
        if (writingDialog != null) {
            writingDialog.close();
            writingDialog = null;
            if (token != null) {
                token.cancel();
            }
        }
        updateWriteButtons();
    }

    private void updateWriteButtons() {
        if (writeButton != null) {
            writeButton.setEnabled(writing == null);
            moreButton.setEnabled(writing == null);
        }
    }

    private void access(UI ui, RequestAttributes attributes, Runnable change) {
        VaadinSession session = ui == null ? null : ui.getSession();
        if (session == null || session.hasLock()) {
            change.run();
            return;
        }
        try {
            ui.access(() -> {
                try (InRequestScope _ = new InRequestScope(attributes)) {
                    change.run();
                } catch (Exception e) {
                    UIUtils.internalServerError(loc, e);
                }
            });
        } catch (UIDetachedException e) {
            log.warn("The UI is gone, the written grammar point is not shown");
        }
    }

    /** Only for the tests: the marked sentences shown. */
    public List<GrammarSentence> shownSentences() {
        return List.copyOf(sentences);
    }
}
