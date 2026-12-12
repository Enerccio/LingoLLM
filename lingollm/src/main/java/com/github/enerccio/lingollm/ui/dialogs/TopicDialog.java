package com.github.enerccio.lingollm.ui.dialogs;

import java.util.Set;
import java.util.HashSet;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import java.util.function.Consumer;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.html.ListItem;
import com.github.enerccio.lingollm.domain.service.TopicReportService;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.model.LessonSection;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.ComplexTopicService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgeCallback;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgedQuestion;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService;
import com.github.enerccio.lingollm.domain.service.TranslationService;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.dto.StudySession;
import com.github.enerccio.lingollm.domain.service.dto.TopicStep;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Furigana;
import com.github.enerccio.lingollm.ui.workspace.ModelChooser;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.markdown.Markdown;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.progressbar.ProgressBar;
import com.vaadin.flow.server.VaadinSession;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.util.Date;
import java.util.List;
import java.util.Random;

/**
 * A topic, gone through step by step ({@link ComplexTopicService#steps}): a section of a lesson to read, then its
 * exercises in a {@link TestDialog} that shows only the questions of the section (one attempt of the lesson's
 * exercises goes on over its sections). The last exercises of a lesson finish the attempt: the answers are judged and
 * the lesson completed ({@link LessonService#complete}, its items reviewed). A lesson not written yet can be written at
 * once; at the end the scores of the lessons. <i>Previous</i> goes back to read what was done; where the learner is is
 * kept on the topic, so the dialog opens there.
 */
@Configurable
public class TopicDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(TopicDialog.class);

    @Autowired
    private Localization loc;

    @Autowired
    private ComplexTopicService topicService;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private TestResultService testResultService;

    @Autowired
    private TestJudgingService judgingService;

    @Autowired
    private TestQuestionResultService answerService;

    @Autowired
    private TopicGenerationService topicGenerationService;

    @Autowired
    private TopicReportService topicReportService;

    @Autowired
    private TestQuestionService questionService;

    @Autowired
    private StudyService studyService;

    @Autowired
    private TranslationService translationService;

    private ComplexTopic topic;
    private final List<Word> defaultWords;
    private final Runnable onChanged;
    private List<Lesson> lessons = List.of();
    private List<TopicStep> steps = List.of();
    // the step shown, never after the topic's step
    private int shown;

    private final Span position = new Span();
    private final ProgressBar progress = new ProgressBar();
    private final Div body = new Div();
    private final VerticalLayout plan = new VerticalLayout();
    private Button previousButton;
    private Button nextButton;

    private CancellationToken judging;
    private TestGenerationDialog judgingDialog;
    private final TopicWriting writing = new TopicWriting();
    private Consumer<String> onPlanNext;

    /**
     * @param defaultWords the words of the static data of the language, for the new words of the lessons
     * @param onChanged    called when the topic changed (a step done, a lesson written, the topic deleted)
     */
    public TopicDialog(ComplexTopic topic, List<Word> defaultWords, Runnable onChanged) {
        this.topic = topic;
        this.defaultWords = defaultWords == null ? List.of() : defaultWords;
        this.onChanged = onChanged;
    }

    public void create() throws Exception {
        TestDialog.sizeForScreen(this);
        setHeaderTitle(StringUtils.defaultString(topic.getTitle()));
        setResizable(true);

        progress.setMin(0);
        progress.addClassName(CssStyles.FULL_WIDTH);
        position.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.WHITE_SPACE_NORMAL);
        body.addClassName(CssStyles.FULL_WIDTH);
        plan.setPadding(false);
        plan.setSpacing(false);
        Details planPanel = new Details(loc.getValue(LL_L.LABEL_TOPIC_PLAN), plan);
        planPanel.addClassName(CssStyles.FULL_WIDTH);

        VerticalLayout content = new VerticalLayout(position, progress, planPanel, body);
        content.setPadding(false);
        add(content);

        Button deleteButton = new Button(loc.getValue(LL_L.LABEL_DELETE_TOPIC), event -> ConfirmDialog.show(
                String.format(loc.getValue(LL_L.MSG_CONFIRM_DELETE_TOPIC), topic.getTitle()), this::delete));
        deleteButton.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_TERTIARY);
        Button closeButton = new Button(loc.getValue(L.LABEL_CLOSE), event -> close());
        previousButton = new Button(loc.getValue(LL_L.LABEL_PREVIOUS), VaadinIcon.ARROW_LEFT.create(),
                event -> show(shown - 1));
        nextButton = new Button(loc.getValue(LL_L.LABEL_NEXT), VaadinIcon.ARROW_RIGHT.create(), event -> show(shown + 1));
        nextButton.setIconAfterText(true);
        getFooter().add(deleteButton, closeButton, previousButton, nextButton);

        reload();
        show(topic.getStep());
    }

    /** Reads the topic, its lessons and its steps again. */
    private void reload() throws Exception {
        ComplexTopic loaded = topicService.find(topic.getId());
        if (loaded != null) {
            topic = loaded;
        }
        lessons = topicService.findLessons(topic);
        steps = ComplexTopicService.steps(topic, lessons);
        showPlan();
    }

    private void showPlan() {
        plan.removeAll();
        List<ComplexTopic.Part> parts = topic.getParts();
        for (int i = 0; i < parts.size(); i++) {
            Lesson lesson = i < lessons.size() ? lessons.get(i) : null;
            StringBuilder text = new StringBuilder().append(i + 1).append(". ").append(parts.get(i).title());
            Span line = new Span();
            if (lesson != null && lesson.isFinished()) {
                text.append(" ✓");
                line.addClassName(CssStyles.TEXT_SUCCESS);
            }
            line.setText(text.toString());
            Span goal = new Span(parts.get(i).goal());
            goal.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.WHITE_SPACE_NORMAL);
            plan.add(line, goal);
        }
    }

    /** Shows the step (within the steps done and the one to do). */
    void show(int index) {
        shown = Math.max(0, Math.min(index, Math.min(topic.getStep(), steps.size() - 1)));
        TopicStep step = steps.get(shown);
        progress.setMax(1);
        progress.setValue(ComplexTopicService.progress(steps, topic.getParts().size(), topic.getStep()));
        body.removeAll();
        boolean current = shown == topic.getStep();
        previousButton.setEnabled(shown > 0);
        nextButton.setVisible(!current);
        switch (step.kind()) {
            case PART -> showPart(step, current);
            case EXERCISES -> showExercises(step, current);
            case REVIEW -> showReview(step, current);
            case TRANSLATE -> showTranslate(step, current);
            case WAITING -> showWaiting(step);
            case DONE -> showDone();
        }
    }

    private void showPosition(TopicStep step) {
        Lesson lesson = lessons.get(step.lesson());
        int sections = ComplexTopicService.sectionsOf(lesson).size();
        position.setText(String.format(loc.getValue(LL_L.MSG_TOPIC_POSITION), step.lesson() + 1,
                topic.getParts().size(), StringUtils.defaultString(lesson.getTitle()), step.section() + 1, sections));
    }

    private void showPart(TopicStep step, boolean current) {
        showPosition(step);
        LessonSection section = ComplexTopicService.sectionsOf(lessons.get(step.lesson())).get(step.section());
        Span title = new Span(StringUtils.defaultString(section.title()));
        title.addClassName(CssStyles.SECTION_TITLE);
        Markdown text = new Markdown(Furigana.bracketsToRuby(StringUtils.defaultString(section.text())));
        text.addClassName(CssStyles.FULL_WIDTH);
        body.add(title, text);
        if (current) {
            Button next = new Button(loc.getValue(LL_L.LABEL_CONTINUE_TEST), VaadinIcon.ARROW_RIGHT.create(),
                    event -> advance());
            next.setIconAfterText(true);
            next.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            body.add(new Div(next));
        }
    }

    private void showExercises(TopicStep step, boolean current) {
        showPosition(step);
        Lesson lesson = lessons.get(step.lesson());
        List<Integer> questions = ComplexTopicService.questionsOf(lesson, step.section());
        Span text = new Span(String.format(loc.getValue(LL_L.MSG_TOPIC_EXERCISES), questions.size()));
        text.addClassName(CssStyles.WHITE_SPACE_NORMAL);
        body.add(text);
        try {
            if (lesson.isFinished()) {
                showScore(lesson);
                if (current) {
                    // finished elsewhere (the tab Lessons): nothing left to do here
                    Button next = new Button(loc.getValue(LL_L.LABEL_CONTINUE_TEST), VaadinIcon.ARROW_RIGHT.create(),
                            event -> advance());
                    next.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
                    body.add(new Div(next));
                }
                return;
            }
            if (!current) {
                Span done = new Span(loc.getValue(LL_L.MSG_TOPIC_EXERCISES_DONE));
                done.addClassName(CssStyles.TEXT_SUCCESS);
                body.add(done);
                return;
            }
            boolean last = ComplexTopicService.finishesLesson(steps, shown);
            TestResult latest = latestResult(lesson);
            boolean judge = last && latest != null && latest.isFinished();
            LL_L label = judge ? LL_L.LABEL_JUDGE_ANSWERS
                    : latest != null && !latest.isFinished() && answeredAny(lesson, latest, questions)
                    ? LL_L.LABEL_CONTINUE_EXERCISES
                    : LL_L.LABEL_START_EXERCISES;
            Button start = new Button(loc.getValue(label), Solid.PEN.create(), event -> {
                if (judge) {
                    judge(lesson, latest);
                } else {
                    openExercises(lesson, step, last);
                }
            });
            start.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            body.add(new Div(start));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /**
     * Whether the attempt has an answer to one of the questions (of these ordinals). The question of an answer is a lazy
     * reference: only its id is read.
     */
    private boolean answeredAny(Lesson lesson, TestResult result, List<Integer> ordinals) throws Exception {
        Set<Long> ids = new HashSet<>();
        for (TestQuestion question : questionService.findByTest(lessonService.findTest(lesson))) {
            if (ordinals.contains(question.getOrdinal())) {
                ids.add(question.getId());
            }
        }
        return answerService.findByTestResult(result).stream()
                .anyMatch(answer -> answer.getQuestion() != null && ids.contains(answer.getQuestion().getId()));
    }

    private void showScore(Lesson lesson) throws Exception {
        TestResult judged = judgedResult(lesson);
        if (judged == null) {
            return;
        }
        Span score = new Span(String.format(loc.getValue(LL_L.MSG_LESSON_SCORE), judged.getScore(), judged.getMaxScore()));
        score.addClassName(CssStyles.TEXT_SEMIBOLD);
        body.add(new Div(score));
        if (StringUtils.isNotBlank(judged.getAiSummary())) {
            Span summary = new Span(judged.getAiSummary());
            summary.addClassName(CssStyles.WHITE_SPACE_NORMAL);
            body.add(new Div(summary));
        }
    }

    /** The position of a step after the sections of a lesson (the review, the translation). */
    private void showPosition(TopicStep step, LL_L what) {
        Lesson lesson = lessons.get(step.lesson());
        position.setText(String.format(loc.getValue(LL_L.MSG_TOPIC_POSITION_AFTER), step.lesson() + 1,
                topic.getParts().size(), StringUtils.defaultString(lesson.getTitle()), loc.getValue(what)));
    }

    /** A primary button that moves the learner on. */
    private Button continueButton() {
        Button next = new Button(loc.getValue(LL_L.LABEL_CONTINUE_TEST), VaadinIcon.ARROW_RIGHT.create(),
                event -> advance());
        next.setIconAfterText(true);
        next.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        return next;
    }

    /** A few due cards of earlier lessons and topics, studied in a {@link StudyDialog}; closing it moves on. */
    private void showReview(TopicStep step, boolean current) {
        showPosition(step, LL_L.LABEL_TOPIC_REVIEW);
        if (!current) {
            Span done = new Span(loc.getValue(LL_L.MSG_TOPIC_EXERCISES_DONE));
            done.addClassName(CssStyles.TEXT_SUCCESS);
            body.add(new Div(done));
            return;
        }
        try {
            Lesson lesson = lessons.get(step.lesson());
            List<SrsReview> cards = topicService.reviewCards(lesson, new Date());
            if (cards.isEmpty()) {
                Span text = new Span(loc.getValue(LL_L.MSG_TOPIC_NOTHING_DUE));
                text.addClassName(CssStyles.WHITE_SPACE_NORMAL);
                body.add(new Div(text), new Div(continueButton()));
                return;
            }
            Span text = new Span(String.format(loc.getValue(LL_L.MSG_TOPIC_REVIEW), cards.size()));
            text.addClassName(CssStyles.WHITE_SPACE_NORMAL);
            Button start = new Button(loc.getValue(LL_L.LABEL_TOPIC_REVIEW), Solid.GRADUATION_CAP.create(),
                    event -> openReview(lesson, cards));
            start.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            body.add(new Div(text), new Div(start));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private StudyDialog openReview(Lesson lesson, List<SrsReview> cards) {
        try {
            Language profile = languageService.find(lesson.getLanguage().getId());
            StudySession session = new StudySession(cards, studyService.isRepeatFailedByDefault(profile), new Random());
            StudyDialog dialog = new StudyDialog(profile, topic.getTitle() + " · " + loc.getValue(LL_L.LABEL_TOPIC_REVIEW),
                    session, this::advance);
            dialog.create();
            dialog.open();
            return dialog;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return null;
        }
    }

    /** The sentences about the lesson to translate, in a {@link TranslationDialog}; graded, the learner moves on. */
    private void showTranslate(TopicStep step, boolean current) {
        showPosition(step, LL_L.LABEL_TOPIC_TRANSLATION);
        try {
            Translation translation = translationOf(lessons.get(step.lesson()));
            if (translation == null) {
                Span gone = new Span(loc.getValue(LL_L.MSG_TOPIC_TRANSLATION_GONE));
                gone.addClassName(CssStyles.WHITE_SPACE_NORMAL);
                body.add(new Div(gone));
                if (current) {
                    body.add(new Div(continueButton()));
                }
                return;
            }
            Span text = new Span(String.format(loc.getValue(LL_L.MSG_TOPIC_TRANSLATE),
                    translation.getSentences().size()));
            text.addClassName(CssStyles.WHITE_SPACE_NORMAL);
            body.add(new Div(text));
            if (translation.isGraded()) {
                Span score = new Span(String.format(loc.getValue(LL_L.MSG_POINTS), translation.getScore(),
                        translation.getMaxScore()));
                score.addClassName(CssStyles.TEXT_SEMIBOLD);
                body.add(new Div(score));
                if (StringUtils.isNotBlank(translation.getSummary())) {
                    Span summary = new Span(translation.getSummary());
                    summary.addClassName(CssStyles.WHITE_SPACE_NORMAL);
                    body.add(new Div(summary));
                }
            }
            Button open = new Button(loc.getValue(translation.isGraded() ? L.LABEL_OPEN : LL_L.LABEL_TOPIC_TRANSLATE),
                    Solid.LANGUAGE.create(), event -> openTranslation(translation));
            if (current && translation.isGraded()) {
                body.add(new Div(open, continueButton()));
            } else {
                if (current) {
                    open.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
                }
                body.add(new Div(open));
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private Translation translationOf(Lesson lesson) throws Exception {
        String uuid = lesson.getTopicTranslation();
        Translation translation = uuid == null ? null : translationService.findForUser(uuid);
        return translation == null || translation.isDeleted() ? null : translation;
    }

    private TranslationDialog openTranslation(Translation translation) {
        try {
            Translation loaded = translationService.find(translation.getId());
            TranslationDialog dialog = new TranslationDialog(loaded, () -> show(shown));
            dialog.create();
            dialog.open();
            return dialog;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return null;
        }
    }

    private void showWaiting(TopicStep step) {
        ComplexTopic.Part part = topic.getParts().get(step.lesson());
        position.setText(String.format(loc.getValue(LL_L.MSG_TOPIC_POSITION_WAITING), step.lesson() + 1,
                topic.getParts().size(), part.title()));
        Span text = new Span(String.format(loc.getValue(LL_L.MSG_TOPIC_LESSON_NOT_WRITTEN), step.lesson() + 1,
                part.title()));
        text.addClassName(CssStyles.WHITE_SPACE_NORMAL);
        body.add(new Div(text));
        try {
            Language profile = languageService.find(topic.getLanguage().getId());
            Span overnight = new Span(Boolean.FALSE.equals(profile.getTopicsOvernight())
                    ? loc.getValue(LL_L.MSG_TOPIC_OVERNIGHT_OFF)
                    : String.format(loc.getValue(LL_L.MSG_TOPIC_WRITTEN_OVERNIGHT),
                    profile.getTopicHour() == null ? TopicGenerationService.DEFAULT_HOUR : profile.getTopicHour()));
            overnight.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.WHITE_SPACE_NORMAL);
            body.add(new Div(overnight));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        if (StringUtils.isNotBlank(topic.getError())) {
            Span error = new Span(String.format(loc.getValue(LL_L.MSG_TOPIC_LESSON_FAILED), topic.getError()));
            error.addClassNames(CssStyles.TEXT_DANGER, CssStyles.WHITE_SPACE_NORMAL);
            body.add(new Div(error));
        }
        Button write = new Button(loc.getValue(LL_L.LABEL_WRITE_NOW), Solid.ROBOT.create(), event -> writeNext(step));
        write.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        body.add(new Div(write));
    }

    private void showDone() {
        position.setText(loc.getValue(LL_L.MSG_TOPIC_FINISHED));
        showReport();
        try {
            for (int i = 0; i < lessons.size(); i++) {
                Lesson lesson = lessons.get(i);
                Span title = new Span((i + 1) + ". " + StringUtils.defaultString(lesson.getTitle()));
                title.addClassName(CssStyles.SECTION_TITLE);
                body.add(new Div(title));
                showScore(lesson);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /**
     * The model's evaluation of the topic: the summary, what went well, what to work on, what to repeat and the topic
     * to learn next (with **Plan this topic** when the dialog was given where to plan it); **Write the report** while
     * there is none, **Write it again** once there is.
     */
    private void showReport() {
        ComplexTopic.Report report = topic.getReport();
        Button write = new Button(loc.getValue(report == null ? LL_L.LABEL_WRITE_REPORT : LL_L.LABEL_WRITE_REPORT_AGAIN),
                Solid.ROBOT.create(), event -> writeReport());
        if (report == null) {
            Span text = new Span(loc.getValue(LL_L.MSG_TOPIC_NO_REPORT));
            text.addClassName(CssStyles.WHITE_SPACE_NORMAL);
            write.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            body.add(new Div(text), new Div(write));
            return;
        }
        Span heading = new Span(loc.getValue(LL_L.LABEL_TOPIC_REPORT));
        heading.addClassName(CssStyles.SECTION_TITLE);
        Span summary = new Span(StringUtils.defaultString(report.summary()));
        summary.addClassName(CssStyles.WHITE_SPACE_NORMAL);
        body.add(new Div(heading), new Div(summary));
        reportList(LL_L.LABEL_TOPIC_STRENGTHS, report.strengths());
        reportList(LL_L.LABEL_TOPIC_WEAKNESSES, report.weaknesses());
        if (!report.repeat().isEmpty()) {
            Span label = new Span(loc.getValue(LL_L.LABEL_TOPIC_REPEAT) + ": ");
            label.addClassName(CssStyles.TEXT_SEMIBOLD);
            Span items = new Span(String.join(", ", report.repeat()));
            items.addClassName(CssStyles.WHITE_SPACE_NORMAL);
            body.add(new Div(label, items));
        }
        Div buttons = new Div();
        if (StringUtils.isNotBlank(report.nextTopic())) {
            Span label = new Span(loc.getValue(LL_L.LABEL_NEXT) + ": ");
            label.addClassName(CssStyles.TEXT_SEMIBOLD);
            Span next = new Span(report.nextTopic());
            next.addClassName(CssStyles.WHITE_SPACE_NORMAL);
            body.add(new Div(label, next));
            if (onPlanNext != null) {
                Button plan = new Button(loc.getValue(LL_L.LABEL_PLAN_THIS_TOPIC), Solid.LAYER_GROUP.create(),
                        event -> planNext(report.nextTopic()));
                plan.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
                buttons.add(plan);
            }
        }
        buttons.add(write);
        body.add(buttons);
    }

    private void reportList(LL_L title, List<String> points) {
        if (points.isEmpty()) {
            return;
        }
        Span label = new Span(loc.getValue(title));
        label.addClassName(CssStyles.TEXT_SEMIBOLD);
        UnorderedList list = new UnorderedList();
        for (String point : points) {
            ListItem item = new ListItem(point);
            item.addClassName(CssStyles.WHITE_SPACE_NORMAL);
            list.add(item);
        }
        body.add(new Div(label), list);
    }

    /** Has the model of grading write the report, then shows it. */
    private void writeReport() {
        writing.start(ModelTask.GRADING, LL_L.LABEL_WRITING_REPORT, loc.getValue(LL_L.MSG_WRITING_REPORT),
                (ai, callback) -> topicReportService.report(topic, ai, callback),
                written -> {
                    try {
                        reload();
                        show(shown);
                        onChanged.run();
                    } catch (Exception e) {
                        UIUtils.internalServerError(loc, e);
                    }
                });
    }

    private void planNext(String focus) {
        close();
        onPlanNext.accept(focus);
    }

    /** Where **Plan this topic** of the report plans the topic it suggests (the field of a new topic). */
    public void setOnPlanNext(Consumer<String> onPlanNext) {
        this.onPlanNext = onPlanNext;
    }

    /** The learner did the step that is shown: the next one is to be done. */
    private void advance() {
        try {
            topic = topicService.advance(topic, shown + 1);
            reload();
            show(topic.getStep());
            onChanged.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The attempts at the lesson's exercises, the newest; null when there is none. */
    private TestResult latestResult(Lesson lesson) throws Exception {
        Test test = lessonService.findTest(lesson);
        if (test == null) {
            return null;
        }
        List<TestResult> results = testResultService.findByTest(test);
        return results.isEmpty() ? null : results.getLast();
    }

    /** The newest attempt with a score, null when none is judged. */
    private TestResult judgedResult(Lesson lesson) throws Exception {
        Test test = lessonService.findTest(lesson);
        if (test == null) {
            return null;
        }
        List<TestResult> judged = testResultService.findByTest(test).stream()
                .filter(result -> result.getScore() != null).toList();
        return judged.isEmpty() ? null : judged.getLast();
    }

    /**
     * The exercises of the section, in the attempt that goes on (a new one when there is none); the last exercises of
     * the lesson finish the attempt and have it judged.
     */
    private TestDialog openExercises(Lesson lesson, TopicStep step, boolean last) {
        try {
            Test test = lessonService.findTest(lesson);
            if (test == null) {
                advance();
                return null;
            }
            TestResult latest = latestResult(lesson);
            TestResult result = latest != null && !latest.isFinished() ? latest : testResultService.start(test);
            LessonSection section = ComplexTopicService.sectionsOf(lesson).get(step.section());
            TestDialog dialog = new TestDialog(test, result);
            dialog.setQuestions(ComplexTopicService.questionsOf(lesson, step.section()));
            dialog.setFinishesAttempt(last);
            // the learner has just read it: folded, the question first
            dialog.setPassage(section.title(), section.text(), false);
            dialog.setOnFinish(answers -> {
                if (last) {
                    judge(lesson, result);
                } else {
                    advance();
                }
            });
            dialog.setOnClose(() -> show(shown));
            dialog.create();
            dialog.open();
            return dialog;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return null;
        }
    }

    /** Has the answers judged (the model chosen first when some need it), then completes the lesson. */
    private void judge(Lesson lesson, TestResult result) {
        if (judging != null) {
            return;
        }
        try {
            if (judgingService.needsModel(result)) {
                new ModelChooser().choose(ModelTask.GRADING, loc.getValue(LL_L.LABEL_JUDGING_ANSWERS),
                        LL_L.MSG_LESSON_NO_MODEL, ai -> startJudging(lesson, result, ai));
            } else {
                startJudging(lesson, result, null);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void startJudging(Lesson lesson, TestResult result, AI ai) {
        UI ui = UI.getCurrent();
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        try {
            if (ai != null) {
                judgingDialog = new TestGenerationDialog(LL_L.LABEL_JUDGING_ANSWERS, this::stopJudging);
                judgingDialog.create();
                judgingDialog.setStatus(loc.getValue(LL_L.MSG_JUDGING_ANSWERS));
                judgingDialog.open();
            }
            judging = new CancellationToken();
            CancellationToken token = judgingService.judge(lesson.getLanguage(), result, ai, new JudgeCallback() {
                @Override
                public void onJudged(List<JudgedQuestion> judged) {
                    access(ui, attributes, () -> {
                        if (judging == null) {
                            return;
                        }
                        stopJudging();
                        complete(lesson, judged);
                    });
                }

                @Override
                public void onError(Throwable error) {
                    access(ui, attributes, () -> {
                        if (judging == null) {
                            return;
                        }
                        stopJudging();
                        show(shown);
                        Notification.error(String.format(loc.getValue(LL_L.MSG_ANSWERS_NOT_JUDGED),
                                InferenceErrors.messageOf(loc, error)), Notification.DURATION_INFINITE);
                    });
                }

                @Override
                public void onCancel() {
                    access(ui, attributes, () -> {
                        stopJudging();
                        show(shown);
                    });
                }
            });
            if (judging != null) {
                judging = token;
            }
        } catch (Exception e) {
            stopJudging();
            UIUtils.internalServerError(loc, e);
        }
    }

    private void stopJudging() {
        CancellationToken token = judging;
        judging = null;
        if (judgingDialog != null) {
            judgingDialog.close();
            judgingDialog = null;
            if (token != null) {
                token.cancel();
            }
        }
    }

    /** The answers are judged: the lesson is finished, its items reviewed, and the learner goes on. */
    private void complete(Lesson lesson, List<JudgedQuestion> judged) {
        try {
            lessonService.complete(lesson, judged, defaultWords);
            Notification.success(loc.getValue(LL_L.MSG_LESSON_FINISHED));
            advance();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Has the model write the lesson that is waiting. */
    private void writeNext(TopicStep step) {
        writing.start(String.format(loc.getValue(LL_L.MSG_WRITING_TOPIC_LESSON), step.lesson() + 1,
                        topic.getParts().size()),
                (ai, callback) -> topicGenerationService.writeNext(topic, ai, defaultWords, callback),
                written -> {
                    try {
                        reload();
                        show(topic.getStep());
                        onChanged.run();
                    } catch (Exception e) {
                        UIUtils.internalServerError(loc, e);
                    }
                });
    }

    /** Deletes the topic with its lessons (to the trash). */
    private void delete() {
        try {
            topicService.delete(topic, false);
            close();
            onChanged.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Runs the change in the session of the user: at once when this thread holds the session, else through access. */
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
            log.warn("The UI is gone, the judged answers are not shown");
        }
    }

    /**
     * Only for the tests: what the main button of the step shown does (continue a section; open the exercises, the
     * review or the translation, whose dialog it returns).
     */
    Dialog continueForTest() throws Exception {
        TopicStep step = steps.get(shown);
        if (step.kind() == TopicStep.Kind.REVIEW) {
            List<SrsReview> cards = topicService.reviewCards(lessons.get(step.lesson()), new Date());
            if (!cards.isEmpty()) {
                return openReview(lessons.get(step.lesson()), cards);
            }
        }
        if (step.kind() == TopicStep.Kind.TRANSLATE) {
            Translation translation = translationOf(lessons.get(step.lesson()));
            if (translation != null && !translation.isGraded()) {
                return openTranslation(translation);
            }
        }
        if (step.kind() == TopicStep.Kind.EXERCISES) {
            Lesson lesson = lessons.get(step.lesson());
            return openExercises(lesson, step, ComplexTopicService.finishesLesson(steps, shown));
        }
        advance();
        return null;
    }

    /** Only for the tests: the text of the step shown. */
    String bodyText() {
        return body.getElement().getTextRecursively();
    }

    /** Only for the tests: plans the topic the report suggests, as its button does. */
    void planNextForTest() {
        planNext(topic.getReport().nextTopic());
    }

    /** Only for the tests: the position text. */
    String positionText() {
        return position.getText();
    }

    /** Only for the tests: the step shown. */
    int shownStep() {
        return shown;
    }

    /** Only for the tests: the steps of the topic. */
    List<TopicStep> steps() {
        return steps;
    }
}
