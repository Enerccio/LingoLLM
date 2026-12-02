package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.service.LessonGenerationService;
import com.github.enerccio.lingollm.domain.service.LessonGenerationService.LessonCallback;
import com.github.enerccio.lingollm.domain.service.LessonGenerationService.NothingToLearnException;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.dialogs.LessonDialog;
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
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.util.ArrayList;
import java.util.List;

/**
 * The tab Lessons of a language profile: today's lesson (written by the model on request, then opened; once it is
 * finished an extra lesson can be written; the optional focus tells the model what the learner wants it to be about), a lesson of the recent mistakes when there are some, and all the lessons
 * of the profile, newest first. Writing a lesson takes a while: a modal {@link TestGenerationDialog} shows it and stops
 * it. A lesson opens in a {@link LessonDialog}, which can ask for new exercises of a finished lesson.
 */
@Configurable
public class LessonsComponent implements LanguageUIComponent {

    private static final Logger log = LoggerFactory.getLogger(LessonsComponent.class);

    @Autowired
    private Localization loc;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private LessonGenerationService lessonGenerationService;

    private final LanguageUIBase owner;

    private final Div today = new Div();
    private final Span emptyText = new Span();
    private Grid<Lesson> grid;
    private final List<Button> todayButtons = new ArrayList<>();
    private final TextField focusField = new TextField();

    // set while the model writes a lesson; the number tells the answer of a stopped writing from the current one
    private CancellationToken generation;
    private TestGenerationDialog generationDialog;
    private int generationNumber;

    public LessonsComponent(LanguageUIBase owner) {
        this.owner = owner;
    }

    @Override
    public String getName() {
        return loc.getValue(LL_L.LABEL_LESSONS);
    }

    @Override
    public Component create() {
        VerticalLayout layout = new VerticalLayout();
        layout.addClassName(CssStyles.FULL_SIZE);
        layout.setPadding(false);

        today.addClassNames(CssStyles.SUBTLE_BOX, CssStyles.FULL_WIDTH, CssStyles.BORDER_BOX);
        emptyText.setText(loc.getValue(LL_L.MSG_NO_LESSONS));
        focusField.setLabel(loc.getValue(LL_L.LABEL_LESSON_FOCUS));
        focusField.setHelperText(loc.getValue(LL_L.MSG_LESSON_FOCUS_HINT));
        focusField.setClearButtonVisible(true);
        focusField.setMaxLength(500);
        focusField.addClassName(CssStyles.FULL_WIDTH);

        grid = new Grid<>();
        grid.addClassName(CssStyles.FULL_SIZE);
        grid.addColumn(lesson -> lesson.getDay() == null ? "" : lesson.getDay().toString())
                .setHeader(loc.getValue(LL_L.LABEL_DAY)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(lesson -> loc.getValue(lesson.getKind().getLabel()))
                .setHeader(loc.getValue(LL_L.LABEL_KIND)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(lesson -> StringUtils.defaultString(lesson.getTitle()))
                .setHeader(loc.getValue(LL_L.LABEL_TITLE)).setFlexGrow(1);
        grid.addColumn(lesson -> lesson.isFinished() ? loc.getValue(L.LABEL_YES) : "")
                .setHeader(loc.getValue(LL_L.LABEL_FINISHED)).setAutoWidth(true).setFlexGrow(0);
        grid.addItemClickListener(event -> open(event.getItem()));

        layout.add(today, emptyText, grid);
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
            Lesson lesson = lessonService.findToday(language);
            showToday(lesson, lessonService.findMistakes(language, Integer.MAX_VALUE).size());
            List<Lesson> lessons = lessonService.findNewestFirst(language);
            grid.setItems(lessons);
            grid.setVisible(!lessons.isEmpty());
            emptyText.setVisible(lessons.isEmpty());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void showToday(Lesson lesson, int mistakes) {
        today.removeAll();
        todayButtons.clear();
        Span heading = new Span(loc.getValue(LL_L.LABEL_TODAYS_LESSON));
        heading.addClassName(CssStyles.SECTION_TITLE);
        today.add(heading);
        HorizontalLayout row = new HorizontalLayout();
        row.addClassName(CssStyles.FLEX_WRAP);
        row.setAlignItems(HorizontalLayout.Alignment.BASELINE);
        if (lesson == null) {
            Span text = new Span(loc.getValue(LL_L.MSG_TODAYS_LESSON_NOT_WRITTEN));
            text.addClassName(CssStyles.WHITE_SPACE_NORMAL);
            Button write = new Button(loc.getValue(LL_L.LABEL_WRITE_TODAYS_LESSON), Solid.ROBOT.create(),
                    event -> write(LessonKind.DAILY));
            write.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            todayButtons.add(write);
            row.add(text, write);
        } else {
            Span title = new Span(StringUtils.defaultString(lesson.getTitle()));
            title.addClassName(CssStyles.TEXT_SEMIBOLD);
            row.add(title);
            if (lesson.isFinished()) {
                Span done = new Span(loc.getValue(LL_L.LABEL_FINISHED));
                done.addClassName(CssStyles.TEXT_SUCCESS);
                row.add(done);
            }
            Button openButton = new Button(loc.getValue(L.LABEL_OPEN), Solid.BOOK_OPEN.create(), event -> open(lesson));
            openButton.addThemeVariants(lesson.isFinished() ? ButtonVariant.LUMO_TERTIARY : ButtonVariant.LUMO_PRIMARY);
            todayButtons.add(openButton);
            row.add(openButton);
            if (lesson.isFinished()) {
                Button extra = new Button(loc.getValue(LL_L.LABEL_EXTRA_LESSON), Solid.ROBOT.create(),
                        event -> write(LessonKind.EXTRA));
                todayButtons.add(extra);
                row.add(extra);
            }
        }
        if (lesson == null || lesson.isFinished()) {
            // what the next lesson should focus on, read when it is written
            today.add(focusField);
        }
        today.add(row);
        if (mistakes > 0) {
            HorizontalLayout mistakesRow = new HorizontalLayout();
            mistakesRow.addClassName(CssStyles.FLEX_WRAP);
            mistakesRow.setAlignItems(HorizontalLayout.Alignment.BASELINE);
            Span text = new Span(String.format(loc.getValue(LL_L.MSG_MISTAKES_COUNT), mistakes,
                    LessonService.MISTAKE_DAYS));
            text.addClassName(CssStyles.WHITE_SPACE_NORMAL);
            Button practise = new Button(loc.getValue(LL_L.LABEL_PRACTISE_MISTAKES), Solid.ROBOT.create(),
                    event -> writeMistakes());
            todayButtons.add(practise);
            mistakesRow.add(text, practise);
            today.add(mistakesRow);
        }
    }

    @Override
    public void onEnter() {
        refresh();
    }

    @Override
    public void onLeave() {
    }

    /** Only for the tests: the field of what the next lesson should focus on. */
    TextField focusField() {
        return focusField;
    }

    void open(Lesson lesson) {
        try {
            Lesson loaded = lessonService.find(lesson.getId());
            if (loaded == null) {
                refresh();
                return;
            }
            LessonDialog dialog = new LessonDialog(loaded, owner.getDefaultWords(), this::refresh, this::writePractice);
            dialog.create();
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void write(LessonKind kind) {
        String focus = focusField.getValue();
        choose((ai, callback) -> lessonGenerationService.createLesson(owner.getLanguage(), ai, kind, focus,
                owner.getDefaultWords(), callback), LL_L.MSG_NOTHING_TO_LEARN);
    }

    /** New exercises for the items of a finished lesson. */
    void writePractice(Lesson source) {
        choose((ai, callback) -> lessonGenerationService.createPractice(source, ai, owner.getDefaultWords(), callback),
                LL_L.MSG_NOTHING_TO_LEARN);
    }

    private void writeMistakes() {
        choose((ai, callback) -> lessonGenerationService.createMistakesLesson(owner.getLanguage(), ai,
                owner.getDefaultWords(), callback), LL_L.MSG_NO_MISTAKES);
    }

    /** Has the model write a lesson, after choosing the model. */
    private void choose(Writer writer, LL_L nothingToLearn) {
        if (generation != null) {
            return;
        }
        try {
            new ModelChooser().choose(ModelTask.LESSONS, loc.getValue(LL_L.LABEL_GENERATING_LESSON),
                    LL_L.MSG_LESSON_NO_MODEL, ai -> generate(writer, nothingToLearn, ai));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Starts the writing of a lesson by one of the methods of {@link LessonGenerationService}. */
    @FunctionalInterface
    private interface Writer {
        CancellationToken start(AI ai, LessonCallback callback) throws Exception;
    }

    private void generate(Writer writer, LL_L nothingToLearn, AI ai) {
        UI ui = UI.getCurrent();
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        int number = ++generationNumber;
        log.info("Writing lesson {} for {} with the model {}", number, owner.getLanguage().getUuid(), ai.getName());
        try {
            generationDialog = new TestGenerationDialog(LL_L.LABEL_GENERATING_LESSON, this::stopGeneration);
            generationDialog.create();
            generationDialog.setStatus(loc.getValue(LL_L.MSG_WRITING_EXPLANATION));
            generationDialog.open();
            // the callbacks wait for the session lock, which this click holds, so they come after the token is set
            generation = writer.start(ai, new LessonCallback() {
                @Override
                public void onProgress(int done, int total) {
                    access(ui, attributes, () -> {
                        if (number == generationNumber && generation != null) {
                            generationDialog.setProgress(done, total);
                        }
                    });
                }

                @Override
                public void onLesson(Lesson lesson) {
                    access(ui, attributes, () -> {
                        if (number != generationNumber || generation == null) {
                            discard(lesson);
                            return;
                        }
                        stopGenerating();
                        refresh();
                        open(lesson);
                    });
                }

                @Override
                public void onError(Throwable error) {
                    access(ui, attributes, () -> {
                        if (number != generationNumber || generation == null) {
                            return;
                        }
                        stopGenerating();
                        Notification.error(String.format(loc.getValue(LL_L.MSG_LESSON_FAILED),
                                InferenceErrors.messageOf(loc, error)), Notification.DURATION_INFINITE);
                    });
                }

                @Override
                public void onCancel() {
                    access(ui, attributes, () -> {
                        if (number == generationNumber && generation != null) {
                            stopGenerating();
                        }
                    });
                }
            });
        } catch (NothingToLearnException e) {
            stopGenerating();
            Notification.warning(loc.getValue(nothingToLearn));
            refresh();
        } catch (Exception e) {
            stopGenerating();
            UIUtils.internalServerError(loc, e);
        }
    }

    private void stopGeneration() {
        CancellationToken token = generation;
        stopGenerating();
        if (token != null) {
            token.cancel();
        }
    }

    private void stopGenerating() {
        generation = null;
        if (generationDialog != null) {
            generationDialog.close();
            generationDialog = null;
        }
    }

    /** A lesson written after the user stopped the writing is of no use to anybody. */
    private void discard(Lesson lesson) {
        try {
            lessonService.delete(lesson, true);
        } catch (Exception e) {
            log.warn("The lesson of the stopped writing could not be deleted", e);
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
            log.warn("The UI is gone, the written lesson is not shown");
        }
    }

    /** Only for the tests: the texts of the buttons of today's lesson. */
    List<String> todayButtonTexts() {
        return todayButtons.stream().map(Button::getText).toList();
    }

    /** Only for the tests: the lessons in the grid. */
    List<Lesson> shownLessons() {
        return grid.getListDataView().getItems().toList();
    }
}
