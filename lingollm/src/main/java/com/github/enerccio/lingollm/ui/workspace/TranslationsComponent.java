package com.github.enerccio.lingollm.ui.workspace;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.service.TranslationExerciseService;
import com.github.enerccio.lingollm.domain.service.TranslationExerciseService.TranslationCallback;
import com.github.enerccio.lingollm.domain.service.TranslationService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.dialogs.TestGenerationDialog;
import com.github.enerccio.lingollm.ui.dialogs.TranslationDialog;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.text.DateFormat;
import java.util.List;

/**
 * The tab Translations of a language profile: the learner names a topic, the level (the profile's by default) and how
 * many sentences; the model ({@link TranslationExerciseService}) writes that many English sentences about the topic for
 * the learner to translate into the language of the profile. The exercises are listed newest first with their number
 * of sentences and how far they are (translated so far, or the score); a click opens the {@link TranslationDialog},
 * where an exercise is translated, saved to go on later, and graded.
 */
@Configurable
public class TranslationsComponent implements LanguageUIComponent {

    private static final Logger log = LoggerFactory.getLogger(TranslationsComponent.class);

    @Autowired
    private Localization loc;

    @Autowired
    private TranslationService translationService;

    @Autowired
    private TranslationExerciseService exerciseService;

    private final LanguageUIBase owner;

    private final TextField topicField = new TextField();
    private final Select<CEFR> levelSelect = new Select<>();
    private final IntegerField countField = new IntegerField();
    private final Button writeButton = new Button();
    private final Span emptyText = new Span();
    private Grid<Translation> grid;

    // set while the model writes; the number tells the answers of a stopped writing from the current one
    private CancellationToken writing;
    private TestGenerationDialog writingDialog;
    private int writingNumber;

    public TranslationsComponent(LanguageUIBase owner) {
        this.owner = owner;
    }

    @Override
    public String getName() {
        return loc.getValue(LL_L.LABEL_TRANSLATIONS);
    }

    @Override
    public Component create() {
        VerticalLayout layout = new VerticalLayout();
        layout.addClassName(CssStyles.FULL_SIZE);
        layout.setPadding(false);

        topicField.setLabel(loc.getValue(LL_L.LABEL_TOPIC));
        topicField.setHelperText(loc.getValue(LL_L.MSG_TRANSLATION_TOPIC_HINT));
        topicField.setMaxLength(255);
        topicField.setRequiredIndicatorVisible(true);
        topicField.addClassName(CssStyles.FULL_WIDTH);
        levelSelect.setLabel(loc.getValue(LL_L.LABEL_LEVEL));
        levelSelect.setItems(CEFR.values());
        levelSelect.setItemLabelGenerator(level -> loc.getValue(level.getLabel()));
        countField.setLabel(loc.getValue(LL_L.LABEL_SENTENCES));
        countField.setMin(TranslationExerciseService.MIN_SENTENCES);
        countField.setMax(TranslationExerciseService.MAX_SENTENCES);
        countField.setStepButtonsVisible(true);
        countField.setValue(TranslationExerciseService.DEFAULT_SENTENCES);
        writeButton.setText(loc.getValue(LL_L.LABEL_WRITE_SENTENCES));
        writeButton.setIcon(Solid.ROBOT.create());
        writeButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        writeButton.addClickListener(event -> write());
        HorizontalLayout row = new HorizontalLayout(levelSelect, countField, writeButton);
        row.addClassName(CssStyles.FLEX_WRAP);
        row.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        Div form = new Div(topicField, row);
        form.addClassNames(CssStyles.SUBTLE_BOX, CssStyles.FULL_WIDTH, CssStyles.BORDER_BOX);

        emptyText.setText(loc.getValue(LL_L.MSG_NO_TRANSLATIONS));
        emptyText.addClassName(CssStyles.WHITE_SPACE_NORMAL);

        grid = new Grid<>();
        grid.addClassName(CssStyles.FULL_SIZE);
        grid.addColumn(translation -> StringUtils.defaultString(translation.getTopic()))
                .setHeader(loc.getValue(LL_L.LABEL_TOPIC)).setFlexGrow(1);
        grid.addColumn(translation -> translation.getSentences().size())
                .setHeader(loc.getValue(LL_L.LABEL_SENTENCES)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(this::progress)
                .setHeader(loc.getValue(LL_L.LABEL_PROGRESS)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(translation -> translation.getLevel() == null ? ""
                        : loc.getValue(translation.getLevel().getLabel()))
                .setHeader(loc.getValue(LL_L.LABEL_LEVEL)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(translation -> translation.getCreation() == null ? ""
                        : DateFormat.getDateInstance(DateFormat.MEDIUM, loc.getLocale()).format(translation.getCreation()))
                .setHeader(loc.getValue(L.LABEL_CREATED)).setAutoWidth(true).setFlexGrow(0);
        grid.addItemClickListener(event -> open(event.getItem()));

        layout.add(form, emptyText, grid);
        refresh();
        return layout;
    }

    /** How far the exercise is: the score once graded, else how many sentences are translated. */
    String progress(Translation translation) {
        if (translation.isGraded()) {
            return String.format(loc.getValue(LL_L.MSG_LESSON_SCORE), translation.getScore(),
                    translation.getMaxScore());
        }
        return String.format(loc.getValue(LL_L.MSG_ANSWERED_OF), translation.getAnswered(),
                translation.getSentences().size());
    }

    @Override
    public void refresh() {
        if (grid == null) {
            return;
        }
        try {
            Language language = owner.getLanguage();
            boolean hasProfile = language != null && language.getId() != null;
            if (levelSelect.getValue() == null && hasProfile) {
                levelSelect.setValue(language.getUserGrade() != null ? language.getUserGrade() : CEFR.A1);
            }
            List<Translation> translations = hasProfile ? translationService.findNewestFirst(language) : List.of();
            grid.setItems(translations);
            grid.setVisible(!translations.isEmpty());
            emptyText.setVisible(translations.isEmpty());
            writeButton.setEnabled(hasProfile);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @Override
    public void onEnter() {
        refresh();
    }

    @Override
    public void onLeave() {
    }

    void open(Translation translation) {
        try {
            Translation loaded = translationService.find(translation.getId());
            if (loaded == null) {
                refresh();
                return;
            }
            TranslationDialog dialog = new TranslationDialog(loaded, this::refresh);
            dialog.create();
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void write() {
        String topic = StringUtils.trimToNull(topicField.getValue());
        topicField.setInvalid(topic == null);
        Integer count = countField.getValue();
        boolean countValid = count != null && count >= TranslationExerciseService.MIN_SENTENCES
                && count <= TranslationExerciseService.MAX_SENTENCES;
        countField.setInvalid(!countValid);
        if (topic == null || !countValid || writing != null) {
            return;
        }
        CEFR level = levelSelect.getValue();
        try {
            new ModelChooser().choose(ModelTask.TESTS, loc.getValue(LL_L.LABEL_WRITING_SENTENCES),
                    LL_L.MSG_TRANSLATION_NO_MODEL, ai -> start(ai, topic, level, count));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void start(AI ai, String topic, CEFR level, int count) {
        UI ui = UI.getCurrent();
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        int number = ++writingNumber;
        try {
            writingDialog = new TestGenerationDialog(LL_L.LABEL_WRITING_SENTENCES, this::stopWriting);
            writingDialog.create();
            writingDialog.setStatus(loc.getValue(LL_L.MSG_WRITING_TRANSLATION_SENTENCES));
            writingDialog.open();
            writing = exerciseService.write(owner.getLanguage(), ai, topic, level, count, new TranslationCallback() {
                @Override
                public void onDone(Translation saved) {
                    access(ui, attributes, () -> {
                        if (!current(number)) {
                            refresh();
                            return;
                        }
                        stopWritingDialog();
                        topicField.clear();
                        refresh();
                        open(saved);
                    });
                }

                @Override
                public void onError(Throwable error) {
                    access(ui, attributes, () -> {
                        if (!current(number)) {
                            return;
                        }
                        stopWritingDialog();
                        Notification.error(String.format(loc.getValue(LL_L.MSG_TRANSLATION_SENTENCES_FAILED),
                                InferenceErrors.messageOf(loc, error)), Notification.DURATION_INFINITE);
                    });
                }

                @Override
                public void onCancel() {
                    access(ui, attributes, () -> {
                        if (current(number)) {
                            stopWritingDialog();
                        }
                        refresh();
                    });
                }
            });
        } catch (Exception e) {
            stopWritingDialog();
            UIUtils.internalServerError(loc, e);
        }
    }

    private boolean current(int number) {
        return number == writingNumber && writing != null;
    }

    private void stopWriting() {
        CancellationToken token = writing;
        stopWritingDialog();
        if (token != null) {
            token.cancel();
        }
    }

    private void stopWritingDialog() {
        writing = null;
        if (writingDialog != null) {
            writingDialog.close();
            writingDialog = null;
        }
    }

    private void access(UI ui, RequestAttributes attributes, Runnable change) {
        try {
            ui.access(() -> {
                try (InRequestScope _ = new InRequestScope(attributes)) {
                    change.run();
                } catch (Exception e) {
                    UIUtils.internalServerError(loc, e);
                }
            });
        } catch (UIDetachedException e) {
            log.warn("The UI is gone, the written translation exercise is not shown");
        }
    }

    /** Only for the tests: the exercises shown. */
    List<Translation> shown() {
        return grid.getListDataView().getItems().toList();
    }
}
