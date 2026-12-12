package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.settings.UserSetting;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.widgets.LanguageItem;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The settings of a language profile: its name and note, the model that writes everything for it and the models of
 * single tasks (instead of the user's models, see {@code ModelChooser}), and how the Study tab works for it (whether failed cards come
 * again in a session by default, how many new cards a session takes) and for a Japanese profile kana input and on'yomi in hiragana. The template of a profile can't change. The
 * profile can also be deleted here, with everything that belongs to it (to the trash).
 */
@Configurable
public class LanguageSettingsDialog extends Dialog {

    /** Whether failed cards come again: as the user's settings say, or the profile's own yes / no. */
    enum Repeat {
        DEFAULT(null),
        YES(Boolean.TRUE),
        NO(Boolean.FALSE);

        final Boolean value;

        Repeat(Boolean value) {
            this.value = value;
        }

        static Repeat of(Boolean value) {
            return value == null ? DEFAULT : value ? YES : NO;
        }
    }

    @Autowired
    private Localization loc;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private StudyService studyService;

    @Autowired
    private AIService aiService;

    @Autowired
    private SettingService settingService;

    private final Language profile;
    private final Consumer<Language> onSaved;
    private final Consumer<Language> onDeleted;

    TextField nameField;
    TextArea noteField;
    ComboBox<AI> modelCombo;
    Details taskModels;
    final Map<ModelTask, ComboBox<AI>> taskCombos = new EnumMap<>(ModelTask.class);
    Select<Repeat> repeatSelect;
    IntegerField newCardsField;
    Checkbox kanaBox;
    Checkbox topicsOvernightBox;
    IntegerField topicHourField;
    IntegerField topicReviewsField;
    IntegerField topicSentencesField;
    Checkbox onyomiBox;

    /**
     * @param onSaved   gets the saved profile
     * @param onDeleted gets the deleted profile
     */
    public LanguageSettingsDialog(Language profile, Consumer<Language> onSaved, Consumer<Language> onDeleted) {
        this.profile = profile;
        this.onSaved = onSaved;
        this.onDeleted = onDeleted;
    }

    public void create() throws Exception {
        Language shown = languageService.find(profile.getId());
        setHeaderTitle(loc.getValue(LL_L.LABEL_PROFILE_SETTINGS));
        setWidth("560px");
        setMaxWidth("100%");

        FormLayout form = new FormLayout();
        form.setWidthFull();
        form.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1), new FormLayout.ResponsiveStep("400px", 2));
        form.add(LanguageItem.create(loc, shown.getLanguage()), 2);

        nameField = new TextField(loc.getValue(LL_L.LABEL_PROFILE_NAME));
        nameField.setRequired(true);
        nameField.setValue(StringUtils.defaultString(shown.getNameOverride()));
        form.add(nameField, 2);
        noteField = new TextArea(loc.getValue(LL_L.LABEL_NOTE));
        noteField.setValue(StringUtils.defaultString(shown.getNote()));
        form.add(noteField, 2);

        modelCombo = new ComboBox<>(loc.getValue(L.LABEL_MODEL));
        modelCombo.setItemLabelGenerator(AI::getName);
        modelCombo.setClearButtonVisible(true);
        List<AI> models = aiService.findAllForUser();
        modelCombo.setItems(models);
        Long defaultId = settingService.getOrCreate(UserSetting.class).getDefaultModel();
        models.stream().filter(model -> model.getId().equals(defaultId)).findFirst().ifPresent(model ->
                modelCombo.setPlaceholder(String.format(loc.getValue(LL_L.ENUM_REPEAT_FAILED_DEFAULT), model.getName())));
        modelCombo.setHelperText(loc.getValue(LL_L.MSG_PROFILE_MODEL_HINT));
        modelCombo.setValue(find(models, shown.getModel()));
        form.add(modelCombo, 2);

        // a model of each task, empty for the model of the profile (or of the user's settings)
        UserSetting userSetting = settingService.getOrCreate(UserSetting.class);
        AI defaultModel = models.stream().filter(model -> model.getId().equals(defaultId)).findFirst().orElse(null);
        FormLayout taskForm = new FormLayout();
        taskForm.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1), new FormLayout.ResponsiveStep("400px", 2));
        Span taskHint = new Span(loc.getValue(LL_L.MSG_PROFILE_TASK_MODELS_HINT));
        taskHint.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.WHITE_SPACE_NORMAL);
        taskForm.add(taskHint, 2);
        boolean anyTaskModel = false;
        for (ModelTask task : ModelTask.values()) {
            ComboBox<AI> combo = new ComboBox<>(loc.getValue(task.getLabel()));
            combo.setItemLabelGenerator(AI::getName);
            combo.setClearButtonVisible(true);
            combo.setItems(models);
            combo.setValue(find(models, shown.getTaskModel(task)));
            anyTaskModel |= combo.getValue() != null;
            taskCombos.put(task, combo);
            taskForm.add(combo);
        }
        Runnable placeholders = () -> taskCombos.forEach((task, combo) -> {
            AI fallback = modelCombo.getValue();
            if (fallback == null) {
                fallback = find(models, userSetting.getTaskModel(task));
            }
            if (fallback == null) {
                fallback = defaultModel;
            }
            combo.setPlaceholder(fallback == null ? null
                    : String.format(loc.getValue(LL_L.ENUM_REPEAT_FAILED_DEFAULT), fallback.getName()));
        });
        placeholders.run();
        modelCombo.addValueChangeListener(event -> placeholders.run());
        taskModels = new Details(loc.getValue(LL_L.LABEL_MODELS_BY_TASK), taskForm);
        taskModels.setOpened(anyTaskModel);
        form.add(taskModels, 2);

        Span study = new Span(loc.getValue(LL_L.LABEL_STUDY));
        study.addClassName(CssStyles.TEXT_SEMIBOLD);
        form.add(study, 2);
        boolean userDefault = studyService.isRepeatFailedByDefault(null);
        repeatSelect = new Select<>();
        repeatSelect.setLabel(loc.getValue(LL_L.LABEL_REPEAT_FAILED));
        repeatSelect.setItems(Repeat.values());
        repeatSelect.setItemLabelGenerator(choice -> switch (choice) {
            case DEFAULT -> String.format(loc.getValue(LL_L.ENUM_REPEAT_FAILED_DEFAULT),
                    loc.getValue(userDefault ? L.LABEL_YES : L.LABEL_NO));
            case YES -> loc.getValue(L.LABEL_YES);
            case NO -> loc.getValue(L.LABEL_NO);
        });
        repeatSelect.setValue(Repeat.of(shown.getStudyRepeatFailed()));
        newCardsField = new IntegerField(loc.getValue(LL_L.LABEL_NEW_CARDS_PER_SESSION));
        newCardsField.setMin(0);
        newCardsField.setMax(1000);
        newCardsField.setStepButtonsVisible(true);
        newCardsField.setClearButtonVisible(true);
        newCardsField.setHelperText(String.format(loc.getValue(LL_L.MSG_NEW_CARDS_DEFAULT),
                StudyService.DEFAULT_NEW_CARDS));
        newCardsField.setValue(shown.getStudyNewCards());
        form.add(repeatSelect, newCardsField);
        kanaBox = new Checkbox(loc.getValue(LL_L.LABEL_KANA_INPUT), !Boolean.FALSE.equals(shown.getKanaInput()));
        kanaBox.setVisible(shown.getLanguage() == Languages.JAPANESE);
        Span kanaHint = new Span(loc.getValue(LL_L.MSG_KANA_INPUT_HINT));
        kanaHint.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.WHITE_SPACE_NORMAL);
        kanaHint.setVisible(kanaBox.isVisible());
        form.add(kanaBox, 2);
        form.add(kanaHint, 2);
        onyomiBox = new Checkbox(loc.getValue(LL_L.LABEL_ONYOMI_HIRAGANA), shown.isOnyomiInHiragana());
        onyomiBox.setVisible(kanaBox.isVisible());
        Span onyomiHint = new Span(loc.getValue(LL_L.MSG_ONYOMI_HIRAGANA_HINT));
        onyomiHint.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.WHITE_SPACE_NORMAL);
        onyomiHint.setVisible(onyomiBox.isVisible());
        form.add(onyomiBox, 2);
        form.add(onyomiHint, 2);

        Span topics = new Span(loc.getValue(LL_L.LABEL_TOPICS));
        topics.addClassName(CssStyles.TEXT_SEMIBOLD);
        form.add(topics, 2);
        topicsOvernightBox = new Checkbox(loc.getValue(LL_L.LABEL_TOPICS_OVERNIGHT),
                !Boolean.FALSE.equals(shown.getTopicsOvernight()));
        topicHourField = new IntegerField(loc.getValue(LL_L.LABEL_TOPIC_HOUR));
        topicHourField.setMin(0);
        topicHourField.setMax(23);
        topicHourField.setStepButtonsVisible(true);
        topicHourField.setClearButtonVisible(true);
        topicHourField.setPlaceholder(String.valueOf(TopicGenerationService.DEFAULT_HOUR));
        topicHourField.setHelperText(loc.getValue(LL_L.MSG_TOPIC_HOUR_HINT));
        topicHourField.setValue(shown.getTopicHour());
        topicHourField.setEnabled(topicsOvernightBox.getValue());
        topicsOvernightBox.addValueChangeListener(event -> topicHourField.setEnabled(event.getValue()));
        form.add(topicsOvernightBox, topicHourField);
        topicReviewsField = new IntegerField(loc.getValue(LL_L.LABEL_TOPIC_REVIEW_CARDS));
        topicReviewsField.setMin(0);
        topicReviewsField.setMax(TopicGenerationService.MAX_REVIEW_CARDS);
        topicReviewsField.setStepButtonsVisible(true);
        topicReviewsField.setClearButtonVisible(true);
        topicReviewsField.setPlaceholder(String.valueOf(TopicGenerationService.DEFAULT_REVIEW_CARDS));
        topicReviewsField.setValue(shown.getTopicReviewCards());
        topicSentencesField = new IntegerField(loc.getValue(LL_L.LABEL_TOPIC_SENTENCES));
        topicSentencesField.setMin(0);
        topicSentencesField.setMax(TopicGenerationService.MAX_SENTENCES);
        topicSentencesField.setStepButtonsVisible(true);
        topicSentencesField.setClearButtonVisible(true);
        topicSentencesField.setPlaceholder(String.valueOf(TopicGenerationService.DEFAULT_SENTENCES));
        topicSentencesField.setValue(shown.getTopicSentences());
        form.add(topicReviewsField, topicSentencesField);
        Span afterHint = new Span(loc.getValue(LL_L.MSG_TOPIC_AFTER_LESSON_HINT));
        afterHint.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.WHITE_SPACE_NORMAL);
        form.add(afterHint, 2);
        add(form);

        Button saveButton = new Button(loc.getValue(L.LABEL_SAVE), event -> save());
        saveButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button deleteButton = new Button(loc.getValue(LL_L.LABEL_DELETE_PROFILE), event -> ConfirmDialog.show(
                String.format(loc.getValue(LL_L.MSG_CONFIRM_DELETE_PROFILE), shown.getNameOverride()), this::delete));
        deleteButton.addThemeVariants(ButtonVariant.LUMO_ERROR);
        Button cancelButton = new Button(loc.getValue(L.LABEL_CANCEL), event -> close());
        getFooter().add(deleteButton, cancelButton, saveButton);
    }

    /** Saves what the fields say; a missing name marks the field instead. */
    void save() {
        try {
            String name = StringUtils.trimToNull(nameField.getValue());
            if (name == null) {
                nameField.setInvalid(true);
                return;
            }
            Language target = languageService.find(profile.getId());
            if (target == null) {
                close();
                return;
            }
            target.setNameOverride(name);
            target.setNote(StringUtils.trimToNull(noteField.getValue()));
            target.setModel(modelCombo.getValue() == null ? null : modelCombo.getValue().getUuid());
            taskCombos.forEach((task, combo) ->
                    target.setTaskModel(task, combo.getValue() == null ? null : combo.getValue().getUuid()));
            target.setStudyRepeatFailed(repeatSelect.getValue() == null ? null : repeatSelect.getValue().value);
            Integer newCards = newCardsField.getValue();
            target.setStudyNewCards(newCards == null ? null : Math.max(0, newCards));
            if (kanaBox.isVisible()) {
                // on is the default
                target.setKanaInput(kanaBox.getValue() ? null : Boolean.FALSE);
                // off is the default
                target.setOnyomiHiragana(onyomiBox.getValue() ? Boolean.TRUE : null);
            }
            // on is the default
            target.setTopicsOvernight(topicsOvernightBox.getValue() ? null : Boolean.FALSE);
            Integer hour = topicHourField.getValue();
            target.setTopicHour(hour == null ? null : Math.floorMod(hour, 24));
            Integer reviews = topicReviewsField.getValue();
            target.setTopicReviewCards(reviews == null ? null
                    : Math.max(0, Math.min(TopicGenerationService.MAX_REVIEW_CARDS, reviews)));
            Integer sentences = topicSentencesField.getValue();
            target.setTopicSentences(sentences == null ? null
                    : Math.max(0, Math.min(TopicGenerationService.MAX_SENTENCES, sentences)));
            Language saved = languageService.save(target);
            close();
            onSaved.accept(saved);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The model of the uuid among the models, null for none. */
    private static AI find(List<AI> models, String uuid) {
        return uuid == null ? null : models.stream().filter(model -> uuid.equals(model.getUuid())).findFirst()
                .orElse(null);
    }

    /** Deletes the profile with everything in it (to the trash). */
    void delete() {
        try {
            Language target = languageService.find(profile.getId());
            if (target != null) {
                languageService.delete(target, false);
            }
            close();
            onDeleted.accept(target == null ? profile : target);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }
}
