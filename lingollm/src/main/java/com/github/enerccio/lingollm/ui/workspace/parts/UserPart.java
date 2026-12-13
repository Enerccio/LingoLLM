package com.github.enerccio.lingollm.ui.workspace.parts;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.collections.TopicView;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.lang.LanguageDefaults;
import com.github.enerccio.lingollm.ui.lang.LanguagePrompt;
import com.github.enerccio.lingollm.ui.widgets.LanguageItem;
import com.github.enerccio.llm.commons.ui.components.ApiKeysView;
import com.github.enerccio.llm.commons.ui.components.WebhooksView;
import com.github.enerccio.llm.commons.ui.widgets.ResizableTextArea;
import com.github.enerccio.llm.commons.ui.widgets.TemplateHints;
import com.github.enerccio.llm.commons.ui.widgets.TextAreaPopoverComponent;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import org.apache.commons.lang3.StringUtils;

import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.lingollm.domain.model.impl.settings.UserSetting;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.*;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.lingollm.ui.workspace.Workspace;
import com.github.enerccio.lingollm.ui.workspace.WorkspaceComponent;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.component.accordion.Accordion;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.tabs.TabSheet;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The settings of the user: the general ones and a panel for every extension that has settings (extensions fill the
 * accordion by decorating {@link #refresh()} and {@link #save()}).
 */
@Configurable
@Extendable
public class UserPart implements WorkspaceComponent {

    private static final String CHANGE_TRACKED_KEY = UserPart.class.getName() + ".changeTracked";

    @Autowired
    private Localization loc;

    @Autowired
    private SettingService settingService;

    @Autowired
    private AIService aiService;

    private final Workspace workspace;

    private VerticalLayout mainLayout;
    private TabSheet tabSheet;
    protected Span unsavedChangesSpan;
    protected Button discardButton;

    private ComboBox<AI> defaultModelCombo;
    // the model of each task, empty for the default model
    private final Map<ModelTask, ComboBox<AI>> taskModelCombos = new EnumMap<>(ModelTask.class);
    private Checkbox studyRepeatFailedCheckbox;
    private Select<TopicView> topicViewSelect;

    // the user's own prompts of every language: the language shown, the fields, and what was typed per language
    private Select<Languages> promptLanguageSelect;
    private final Map<LanguagePrompt, TextAreaPopoverComponent> promptFields = new EnumMap<>(LanguagePrompt.class);
    private final Map<Languages, LanguageDefaults> editedPrompts = new EnumMap<>(Languages.class);
    private Languages shownPromptLanguage;

    // extensions add their settings here
    private Accordion extensionSettings;

    private UserSetting userSetting;

    // true while refresh() (and the extension decorators around it) fills the fields
    private boolean loading;
    private boolean changed;

    public UserPart(Workspace workspace) {
        this.workspace = workspace;
    }

    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = String.class))
    public String getName() {
        return loc.getValue(LL_L.LABEL_SETTINGS);
    }

    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "headerLayout", type = Component.class),
                    @APILocals(name = "defaultsFormLayout", type = FormLayout.class)})
    @Override
    public Component create() throws Exception {
        mainLayout = new VerticalLayout();
        mainLayout.setSizeFull();
        mainLayout.setPadding(true);
        mainLayout.setSpacing(true);

        Component headerLayout = createHeader();

        createFields();

        tabSheet = new TabSheet();
        tabSheet.setSizeFull();
        tabSheet.addClassName(CssStyles.MIN_HEIGHT_0);

        FormLayout defaultsFormLayout = new FormLayout();
        defaultsFormLayout.setWidthFull();
        defaultsFormLayout.add(defaultModelCombo, studyRepeatFailedCheckbox, topicViewSelect);
        defaultsFormLayout.add(createTaskModels(), 2);

        tabSheet.add(loc.getValue(L.LABEL_GENERAL_SETTINGS), defaultsFormLayout);

        tabSheet.add(loc.getValue(LL_L.LABEL_PROMPTS), createPromptsTab());

        // the keys are stored at once, not by the Save of the settings
        tabSheet.add(loc.getValue(LL_L.LABEL_API_KEYS), new ApiKeysView());
        // the webhooks too
        tabSheet.add(loc.getValue(L.LABEL_WEBHOOKS), new WebhooksView());

        extensionSettings = new Accordion();
        extensionSettings.setSizeFull();
        tabSheet.add(loc.getValue(LL_L.LABEL_EXTENSION_SETTINGS), extensionSettings);

        mainLayout.add(headerLayout, tabSheet);
        mainLayout.setFlexGrow(1, tabSheet);

        refresh();

        return mainLayout;
    }

    /**
     * The top of the part: the title, the unsaved changes hint and the buttons. {@link #unsavedChangesSpan} and
     * {@link #discardButton} must be created here, the change tracking toggles them.
     */
    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "headerLayout", type = HorizontalLayout.class),
                    @APILocals(name = "titleSpan", type = Span.class),
                    @APILocals(name = "saveButton", type = Button.class)})
    protected Component createHeader() {
        HorizontalLayout headerLayout = new HorizontalLayout();
        headerLayout.setWidthFull();
        headerLayout.setAlignItems(FlexComponent.Alignment.CENTER);

        Span titleSpan = createTitle();
        unsavedChangesSpan = createUnsavedChangesSpan();

        discardButton = createDiscardButton();
        Button saveButton = createSaveButton();

        headerLayout.add(titleSpan, unsavedChangesSpan, discardButton, saveButton);
        headerLayout.setFlexGrow(1, titleSpan);
        headerLayout.setJustifyContentMode(FlexComponent.JustifyContentMode.BETWEEN);
        return headerLayout;
    }

    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = Span.class),
            locals = {@APILocals(name = "titleSpan", type = Span.class)})
    protected Span createTitle() {
        Span titleSpan = new Span(loc.getValue(LL_L.LABEL_SETTINGS));
        titleSpan.addClassName(CssStyles.SECTION_TITLE);
        return titleSpan;
    }

    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = Span.class),
            locals = {@APILocals(name = "span", type = Span.class)})
    protected Span createUnsavedChangesSpan() {
        Span span = new Span(loc.getValue(LL_L.MSG_UNSAVED_SETTINGS));
        span.addClassName(CssStyles.TEXT_ERROR);
        span.setVisible(false);
        return span;
    }

    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = Button.class),
            locals = {@APILocals(name = "button", type = Button.class)})
    protected Button createDiscardButton() {
        Button button = new Button(loc.getValue(LL_L.LABEL_DISCARD_CHANGES), event -> discard());
        button.setEnabled(false);
        return button;
    }

    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = Button.class),
            locals = {@APILocals(name = "button", type = Button.class)})
    protected Button createSaveButton() {
        Button button = new Button(loc.getValue(L.LABEL_SAVE), event -> save());
        button.setThemeName("primary");
        return button;
    }

    /**
     * The user's own prompts: a language, then a field for every prompt of it. An empty field uses the built-in prompt,
     * which is its placeholder and which the hints of the field fill in. The texts of every language are kept while
     * another one is shown and saved with the settings.
     */
    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "hint", type = Span.class),
                    @APILocals(name = "form", type = FormLayout.class),
                    @APILocals(name = "prompt", type = LanguagePrompt.class),
                    @APILocals(name = "field", type = TextAreaPopoverComponent.class)})
    private Component createPromptsTab() {
        Span hint = new Span(loc.getValue(LL_L.MSG_PROMPTS_HINT));
        hint.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.WHITE_SPACE_NORMAL);

        promptLanguageSelect = new Select<>();
        promptLanguageSelect.setLabel(loc.getValue(L.LABEL_LANGUAGE));
        promptLanguageSelect.setItems(Languages.values());
        promptLanguageSelect.setRenderer(new ComponentRenderer<>(language -> LanguageItem.create(loc, language)));
        promptLanguageSelect.setItemLabelGenerator(language -> loc.getValue(language.getLabel()));
        // choosing the language changes no setting
        ComponentUtil.setData(promptLanguageSelect, CHANGE_TRACKED_KEY, Boolean.TRUE);
        promptLanguageSelect.addValueChangeListener(event -> showPrompts(event.getValue()));

        FormLayout form = new FormLayout();
        form.setWidthFull();
        form.addClassName(CssStyles.FORM_PADDING_BOTTOM);
        form.add(hint, 2);
        form.add(promptLanguageSelect, 2);
        for (LanguagePrompt prompt : LanguagePrompt.values()) {
            TextAreaPopoverComponent field = new TextAreaPopoverComponent(loc.getValue(prompt.getLabel()));
            field.setWidthFull();
            field.setHelperText(loc.getValue(prompt.getVariables()));
            ResizableTextArea.install(loc, field, "160px");
            promptFields.put(prompt, field);
            form.add(field, 2);
        }
        return form;
    }

    /** Keeps what the fields say for the language shown, then shows the prompts of the language. */
    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "language", type = Languages.class)},
            locals = {@APILocals(name = "edited", type = LanguageDefaults.class),
                    @APILocals(name = "entry", type = Map.Entry.class),
                    @APILocals(name = "prompt", type = LanguagePrompt.class),
                    @APILocals(name = "field", type = TextAreaPopoverComponent.class),
                    @APILocals(name = "builtIn", type = String.class)})
    private void showPrompts(Languages language) {
        keepShownPrompts();
        shownPromptLanguage = language;
        boolean wasLoading = loading;
        loading = true;
        try {
            LanguageDefaults edited = language == null ? null : editedPrompts.get(language);
            for (Map.Entry<LanguagePrompt, TextAreaPopoverComponent> entry : promptFields.entrySet()) {
                LanguagePrompt prompt = entry.getKey();
                TextAreaPopoverComponent field = entry.getValue();
                String builtIn = language == null ? null : prompt.get(language.defaults);
                field.setPlaceholder(StringUtils.defaultString(builtIn));
                field.setPopoverContent(TemplateHints.create(loc, field, field.getPopover(), null, builtIn));
                field.setValue(StringUtils.defaultString(prompt.get(edited)));
                field.setEnabled(language != null);
            }
        } finally {
            loading = wasLoading;
        }
    }

    /** What the fields say becomes the edited prompts of the language shown. */
    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "edited", type = LanguageDefaults.class)})
    private void keepShownPrompts() {
        if (shownPromptLanguage == null) {
            return;
        }
        LanguageDefaults edited = new LanguageDefaults();
        promptFields.forEach((prompt, field) -> prompt.set(edited, StringUtils.trimToNull(field.getValue())));
        editedPrompts.put(shownPromptLanguage, edited);
    }

    /** Only for the tests: types the prompt of the language into its field. */
    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "language", type = Languages.class),
                    @APIParameter(name = "prompt", type = LanguagePrompt.class),
                    @APIParameter(name = "text", type = String.class)})
    void setPromptForTest(Languages language, LanguagePrompt prompt, String text) {
        promptLanguageSelect.setValue(language);
        promptFields.get(prompt).setValue(text);
    }

    /** Only for the tests: what the field of the prompt says and its placeholder. */
    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = String[].class),
            parameters = {@APIParameter(name = "language", type = Languages.class),
                    @APIParameter(name = "prompt", type = LanguagePrompt.class)},
            locals = {@APILocals(name = "field", type = TextAreaPopoverComponent.class)})
    String[] promptFieldForTest(Languages language, LanguagePrompt prompt) {
        promptLanguageSelect.setValue(language);
        TextAreaPopoverComponent field = promptFields.get(prompt);
        return new String[]{field.getValue(), field.getPlaceholder()};
    }

    /** Only for the tests: the field of the model of the task. */
    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = ComboBox.class),
            parameters = {@APIParameter(name = "task", type = ModelTask.class)})
    ComboBox<AI> taskModelFieldForTest(ModelTask task) {
        return taskModelCombos.get(task);
    }

    /** Only for the tests: clicks Save. */
    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = void.class))
    void saveForTest() {
        save();
    }

    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "task", type = ModelTask.class),
                    @APILocals(name = "combo", type = ComboBox.class)})
    private void createFields() {
        defaultModelCombo = new ComboBox<>(loc.getValue(LL_L.LABEL_DEFAULT_MODEL));
        defaultModelCombo.setWidthFull();
        defaultModelCombo.setItemLabelGenerator(AI::getName);
        defaultModelCombo.setClearButtonVisible(true);
        studyRepeatFailedCheckbox = new Checkbox(loc.getValue(LL_L.LABEL_STUDY_REPEAT_FAILED_DEFAULT));
        topicViewSelect = new Select<>();
        topicViewSelect.setLabel(loc.getValue(LL_L.LABEL_TOPIC_VIEW));
        topicViewSelect.setItems(TopicView.values());
        topicViewSelect.setItemLabelGenerator(view -> loc.getValue(view.getLabel()));
        for (ModelTask task : ModelTask.values()) {
            ComboBox<AI> combo = new ComboBox<>(loc.getValue(task.getLabel()));
            combo.setWidthFull();
            combo.setItemLabelGenerator(AI::getName);
            combo.setClearButtonVisible(true);
            taskModelCombos.put(task, combo);
        }
        defaultModelCombo.addValueChangeListener(event -> showTaskModelDefaults());
    }

    /** The models of the tasks: a title, a hint and a field for every task. */
    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = Component.class),
            locals = {@APILocals(name = "title", type = Span.class),
                    @APILocals(name = "hint", type = Span.class),
                    @APILocals(name = "form", type = FormLayout.class)})
    private Component createTaskModels() {
        Span title = new Span(loc.getValue(LL_L.LABEL_MODELS_BY_TASK));
        title.addClassName(CssStyles.TEXT_SEMIBOLD);
        Span hint = new Span(loc.getValue(LL_L.MSG_USER_TASK_MODELS_HINT));
        hint.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.WHITE_SPACE_NORMAL);
        FormLayout form = new FormLayout();
        form.setWidthFull();
        form.add(title, 2);
        form.add(hint, 2);
        taskModelCombos.values().forEach(form::add);
        return form;
    }

    /** The placeholder of every task field: the default model it uses when empty. */
    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "fallback", type = AI.class),
                    @APILocals(name = "placeholder", type = String.class)})
    private void showTaskModelDefaults() {
        AI fallback = defaultModelCombo.getValue();
        String placeholder = fallback == null ? null
                : String.format(loc.getValue(LL_L.ENUM_REPEAT_FAILED_DEFAULT), fallback.getName());
        taskModelCombos.values().forEach(combo -> combo.setPlaceholder(placeholder));
    }

    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "allModels", type = List.class),
                    @APILocals(name = "taskModel", type = Map.Entry.class),
                    @APILocals(name = "uuid", type = String.class),
                    @APILocals(name = "language", type = Languages.class),
                    @APILocals(name = "defaultModelId", type = Long.class),
                    @APILocals(name = "selectedModel", type = AI.class),
                    @APILocals(name = "e", type = Exception.class)})
    @Override
    public void refresh() throws Exception {
        loading = true;
        try {
            userSetting = settingService.getOrCreate(UserSetting.class);

            List<AI> allModels = aiService.findAllForUser();
            defaultModelCombo.setItems(allModels);
            for (Map.Entry<ModelTask, ComboBox<AI>> taskModel : taskModelCombos.entrySet()) {
                String uuid = userSetting.getTaskModel(taskModel.getKey());
                taskModel.getValue().setItems(allModels);
                taskModel.getValue().setValue(uuid == null ? null : allModels.stream()
                        .filter(model -> uuid.equals(model.getUuid())).findFirst().orElse(null));
            }

            studyRepeatFailedCheckbox.setValue(userSetting.getStudyRepeatFailed() == null
                    || userSetting.getStudyRepeatFailed());
            topicViewSelect.setValue(userSetting.getTopicView() == null ? TopicView.BY_SCREEN
                    : userSetting.getTopicView());

            editedPrompts.clear();
            for (Languages language : Languages.values()) {
                editedPrompts.put(language, userSetting.getLanguagePrompts(language));
            }
            shownPromptLanguage = null;
            if (promptLanguageSelect.getValue() == null) {
                promptLanguageSelect.setValue(Languages.values()[0]);
            } else {
                showPrompts(promptLanguageSelect.getValue());
            }

            Long defaultModelId = userSetting.getDefaultModel();
            if (defaultModelId != null) {
                AI selectedModel = aiService.find(defaultModelId);
                if (selectedModel != null && !selectedModel.isDeleted()) {
                    defaultModelCombo.setValue(selectedModel);
                } else {
                    defaultModelCombo.setValue(null);
                }
            } else {
                defaultModelCombo.setValue(null);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        } finally {
            finishLoading();
        }
    }

    /**
     * Extension decorators fill their settings forms after refresh() returns, so the fields are tracked (and the
     * loaded values accepted as unchanged) only before the response is sent.
     */
    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = void.class))
    private void finishLoading() {
        mainLayout.getElement().getNode().runWhenAttached(ui -> ui.beforeClientResponse(mainLayout, ctx -> {
            trackChanges(mainLayout);
            // a TabSheet keeps only the content of the selected tab in the component tree
            for (int i = 0; i < tabSheet.getTabCount(); i++) {
                trackChanges(tabSheet.getComponent(tabSheet.getTabAt(i)));
            }
            loading = false;
            setChanged(false);
        }));
    }

    /**
     * Listens to every field of the part, including the extension settings forms. Any change outside of refresh()
     * locks the workspace navigation until the settings are saved or discarded.
     */
    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "component", type = Component.class)},
            locals = {@APILocals(name = "field", type = HasValue.class)})
    private void trackChanges(Component component) {
        if (component instanceof HasValue<?, ?> field && ComponentUtil.getData(component, CHANGE_TRACKED_KEY) == null) {
            ComponentUtil.setData(component, CHANGE_TRACKED_KEY, Boolean.TRUE);
            field.addValueChangeListener(e -> {
                if (!loading) {
                    setChanged(true);
                }
            });
        }
        component.getChildren().forEach(this::trackChanges);
    }

    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = void.class),
            parameters = {@APIParameter(name = "changed", type = boolean.class)})
    private void setChanged(boolean changed) {
        if (this.changed == changed) {
            return;
        }
        this.changed = changed;
        unsavedChangesSpan.setVisible(changed);
        discardButton.setEnabled(changed);
        workspace.setNavigationLocked(changed);
    }

    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "e", type = Exception.class)})
    private void discard() {
        try {
            refresh();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = void.class),
            locals = {@APILocals(name = "selectedModel", type = AI.class),
                    @APILocals(name = "e", type = Exception.class)})
    private void save() {
        if (userSetting == null) {
            return;
        }

        try {
            AI selectedModel = defaultModelCombo.getValue();
            userSetting.setDefaultModel(selectedModel != null ? selectedModel.getId() : null);
            taskModelCombos.forEach((task, combo) ->
                    userSetting.setTaskModel(task, combo.getValue() == null ? null : combo.getValue().getUuid()));
            userSetting.setStudyRepeatFailed(studyRepeatFailedCheckbox.getValue());
            userSetting.setTopicView(topicViewSelect.getValue());
            keepShownPrompts();
            editedPrompts.forEach(userSetting::setLanguagePrompts);

            settingService.save(userSetting);
            setChanged(false);
            Notification.success(loc.getValue(L.MSG_SETTINGS_SAVED));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = void.class))
    @Override
    public void onTabSwitched() throws Exception {
        refresh();
    }

    @PublicAPI(from = "1.0.0",
            returns = @APIReturn(type = void.class))
    @Override
    public void onTabClosed() throws Exception {

    }
}
