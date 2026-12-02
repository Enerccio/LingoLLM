package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Story;
import com.github.enerccio.lingollm.domain.service.StoryService;
import com.github.enerccio.lingollm.domain.service.StoryWritingService;
import com.github.enerccio.lingollm.domain.service.StoryWritingService.StoryCallback;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.dialogs.StoryDialog;
import com.github.enerccio.lingollm.ui.dialogs.TestGenerationDialog;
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
import com.vaadin.flow.component.textfield.TextArea;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.text.DateFormat;
import java.util.List;

/**
 * The tab Fiction of a language profile: the learner describes a plot and chooses the level (the profile's by
 * default), the model ({@link StoryWritingService}) writes a short story and then the reading comprehension questions
 * about it. The stories are listed newest first; a click opens the {@link StoryDialog}.
 */
@Configurable
public class FictionComponent implements LanguageUIComponent {

    private static final Logger log = LoggerFactory.getLogger(FictionComponent.class);

    @Autowired
    private Localization loc;

    @Autowired
    private StoryService storyService;

    @Autowired
    private StoryWritingService storyWritingService;

    private final LanguageUIBase owner;

    private final TextArea plotField = new TextArea();
    private final Select<CEFR> levelSelect = new Select<>();
    private final Button writeButton = new Button();
    private final Span emptyText = new Span();
    private Grid<Story> grid;

    // set while the model writes; the number tells the answers of a stopped writing from the current one
    private CancellationToken writing;
    private TestGenerationDialog writingDialog;
    private int writingNumber;

    public FictionComponent(LanguageUIBase owner) {
        this.owner = owner;
    }

    @Override
    public String getName() {
        return loc.getValue(LL_L.LABEL_FICTION);
    }

    @Override
    public Component create() {
        VerticalLayout layout = new VerticalLayout();
        layout.addClassName(CssStyles.FULL_SIZE);
        layout.setPadding(false);

        plotField.setLabel(loc.getValue(LL_L.LABEL_PLOT));
        plotField.setHelperText(loc.getValue(LL_L.MSG_PLOT_HINT));
        plotField.setMaxLength(2000);
        plotField.setRequiredIndicatorVisible(true);
        plotField.addClassName(CssStyles.FULL_WIDTH);
        levelSelect.setLabel(loc.getValue(LL_L.LABEL_LEVEL));
        levelSelect.setItems(CEFR.values());
        levelSelect.setItemLabelGenerator(level -> loc.getValue(level.getLabel()));
        writeButton.setText(loc.getValue(LL_L.LABEL_WRITE_STORY));
        writeButton.setIcon(Solid.ROBOT.create());
        writeButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        writeButton.addClickListener(event -> write());
        HorizontalLayout row = new HorizontalLayout(levelSelect, writeButton);
        row.addClassName(CssStyles.FLEX_WRAP);
        row.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        Div form = new Div(plotField, row);
        form.addClassNames(CssStyles.SUBTLE_BOX, CssStyles.FULL_WIDTH, CssStyles.BORDER_BOX);

        emptyText.setText(loc.getValue(LL_L.MSG_NO_STORIES));
        emptyText.addClassName(CssStyles.WHITE_SPACE_NORMAL);

        grid = new Grid<>();
        grid.addClassName(CssStyles.FULL_SIZE);
        grid.addColumn(story -> StringUtils.defaultString(story.getTitle()))
                .setHeader(loc.getValue(LL_L.LABEL_TITLE)).setFlexGrow(1);
        grid.addColumn(story -> story.getLevel() == null ? "" : loc.getValue(story.getLevel().getLabel()))
                .setHeader(loc.getValue(LL_L.LABEL_LEVEL)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(story -> story.getCreation() == null ? ""
                        : DateFormat.getDateInstance(DateFormat.MEDIUM, loc.getLocale()).format(story.getCreation()))
                .setHeader(loc.getValue(L.LABEL_CREATED)).setAutoWidth(true).setFlexGrow(0);
        grid.addItemClickListener(event -> open(event.getItem()));

        layout.add(form, emptyText, grid);
        refresh();
        return layout;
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
            List<Story> stories = hasProfile ? storyService.findNewestFirst(language) : List.of();
            grid.setItems(stories);
            grid.setVisible(!stories.isEmpty());
            emptyText.setVisible(stories.isEmpty());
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

    void open(Story story) {
        try {
            Story loaded = storyService.find(story.getId());
            if (loaded == null) {
                refresh();
                return;
            }
            StoryDialog dialog = new StoryDialog(loaded, this::refresh, this::writeQuestions);
            dialog.create();
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void write() {
        String plot = StringUtils.trimToNull(plotField.getValue());
        if (plot == null) {
            plotField.setInvalid(true);
            return;
        }
        plotField.setInvalid(false);
        CEFR level = levelSelect.getValue();
        choose((ai, callback) -> storyWritingService.write(owner.getLanguage(), ai, plot, level, callback), true);
    }

    /** Has the questions of a story written that has none (from the {@link StoryDialog}). */
    void writeQuestions(Story story) {
        choose((ai, callback) -> storyWritingService.writeQuestions(story, ai, callback), false);
    }

    @FunctionalInterface
    private interface Writer {
        CancellationToken start(AI ai, StoryCallback callback) throws Exception;
    }

    private void choose(Writer writer, boolean story) {
        if (writing != null) {
            return;
        }
        try {
            new ModelChooser().choose(ModelTask.STORIES, loc.getValue(LL_L.LABEL_WRITING_STORY),
                    LL_L.MSG_STORY_NO_MODEL, ai -> start(writer, story, ai));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void start(Writer writer, boolean story, AI ai) {
        UI ui = UI.getCurrent();
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        int number = ++writingNumber;
        // whether the story is saved: a failure later is one of the questions
        boolean[] written = {!story};
        try {
            writingDialog = new TestGenerationDialog(LL_L.LABEL_WRITING_STORY, this::stopWriting);
            writingDialog.create();
            writingDialog.setStatus(loc.getValue(story ? LL_L.MSG_WRITING_STORY : LL_L.MSG_WRITING_QUESTIONS));
            writingDialog.open();
            writing = writer.start(ai, new StoryCallback() {
                @Override
                public void onStoryWritten(Story saved) {
                    written[0] = true;
                    access(ui, attributes, () -> {
                        if (current(number)) {
                            writingDialog.setStatus(loc.getValue(LL_L.MSG_WRITING_QUESTIONS));
                            plotField.clear();
                            refresh();
                        }
                    });
                }

                @Override
                public void onProgress(int done, int total) {
                    access(ui, attributes, () -> {
                        if (current(number)) {
                            writingDialog.setProgress(done, total);
                        }
                    });
                }

                @Override
                public void onStory(Story saved) {
                    access(ui, attributes, () -> {
                        if (!current(number)) {
                            refresh();
                            return;
                        }
                        stopWritingDialog();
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
                        refresh();
                        Notification.error(String.format(loc.getValue(written[0] ? LL_L.MSG_QUESTIONS_FAILED
                                : LL_L.MSG_STORY_FAILED), InferenceErrors.messageOf(loc, error)),
                                Notification.DURATION_INFINITE);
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
            log.warn("The UI is gone, the written story is not shown");
        }
    }

    /** Only for the tests: the stories shown. */
    List<Story> shown() {
        return grid.getListDataView().getItems().toList();
    }

    /** Only for the tests: the plot field. */
    TextArea plotField() {
        return plotField;
    }
}
