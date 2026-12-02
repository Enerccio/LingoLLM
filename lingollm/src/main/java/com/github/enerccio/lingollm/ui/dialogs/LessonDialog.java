package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.model.LessonItemOutcome;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionResult;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.LessonChatService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgeCallback;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgedQuestion;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.workspace.ModelChooser;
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
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Furigana;
import com.vaadin.flow.component.markdown.Markdown;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.server.VaadinSession;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * A lesson: its explanation (Markdown), what it is about (new items and reviews), and the button that starts or
 * continues its exercises in a {@link TestDialog}. Finishing the exercises has the answers judged
 * ({@link TestJudgingService}; the model judges what the learner wrote, in a modal {@link TestGenerationDialog}), then
 * the lesson is completed ({@link LessonService#complete}): the SRS levels of its items move. A finished lesson shows
 * the score, what happened to each item and the model's feedback. When the judging fails the button judges again.
 * A finished lesson can be done again: <i>Repeat the exercises</i> is a new attempt at the same exercises (judged and
 * scored, but the lesson stays as it was finished: no SRS level moves), <i>New exercises</i> has the owner write a
 * practice lesson of the same items. A lesson of a kind that doesn't {@linkplain LessonKind#movesSrs() move the SRS
 * levels} says so and shows only right or wrong for its items. <i>Talk about it</i> opens the {@link ChatDialog}
 * of a finished lesson.
 */
@Configurable
public class LessonDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(LessonDialog.class);

    @Autowired
    private Localization loc;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private TestResultService testResultService;

    @Autowired
    private TestQuestionResultService answerService;

    @Autowired
    private TestJudgingService judgingService;

    @Autowired
    private LessonChatService lessonChatService;

    private Lesson lesson;
    private final List<Word> defaultWords;
    private final Runnable onChanged;
    private final Consumer<Lesson> onPractise;
    private Button exercisesButton;
    private Button practiseButton;
    private Button chatButton;
    private final VerticalLayout items = new VerticalLayout();
    private final VerticalLayout results = new VerticalLayout();

    private CancellationToken judging;
    private TestGenerationDialog judgingDialog;

    /**
     * @param defaultWords the words of the static data of the language, for the new words of the lesson
     * @param onChanged    called when the lesson was finished
     * @param onPractise   writes new exercises for the items of the (finished) lesson; null for no such button
     */
    public LessonDialog(Lesson lesson, List<Word> defaultWords, Runnable onChanged, Consumer<Lesson> onPractise) {
        this.lesson = lesson;
        this.defaultWords = defaultWords == null ? List.of() : defaultWords;
        this.onChanged = onChanged;
        this.onPractise = onPractise;
    }

    public void create() {
        setHeaderTitle(StringUtils.defaultString(lesson.getTitle()));
        setWidth("760px");
        setResizable(true);

        Markdown explanation = new Markdown(
                Furigana.bracketsToRuby(StringUtils.defaultString(lesson.getExplanation())));
        explanation.addClassName(CssStyles.FULL_WIDTH);

        items.setPadding(false);
        items.setSpacing(false);
        Div itemsBox = new Div(items);
        itemsBox.addClassName(CssStyles.SUBTLE_BOX);
        results.setPadding(false);
        results.setSpacing(false);

        VerticalLayout content = new VerticalLayout(explanation, itemsBox, results);
        content.setPadding(false);
        if (!lesson.getKind().movesSrs()) {
            Span practice = new Span(loc.getValue(LL_L.MSG_PRACTICE_KEEPS_SRS));
            practice.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.WHITE_SPACE_NORMAL);
            content.addComponentAtIndex(1, practice);
        }
        add(content);

        exercisesButton = new Button("", event -> exercisesClicked());
        exercisesButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button closeButton = new Button(loc.getValue(L.LABEL_CLOSE), event -> close());
        practiseButton = new Button(loc.getValue(LL_L.LABEL_NEW_EXERCISES), Solid.ROBOT.create(), event -> {
            close();
            onPractise.accept(lesson);
        });
        chatButton = new Button(loc.getValue(LL_L.LABEL_LESSON_CHAT), Solid.COMMENTS.create(), event -> openChat());
        getFooter().add(closeButton, chatButton, practiseButton, exercisesButton);
        showLesson();
    }

    /** The items (with what happened to them once finished), the results and the button. */
    private void showLesson() {
        items.removeAll();
        List<LessonItemRef> refs = lesson.getItems();
        List<LessonItemOutcome> outcomes = lesson.getOutcomes();
        for (int i = 0; i < refs.size(); i++) {
            items.add(itemRow(refs.get(i), i < outcomes.size() ? outcomes.get(i) : null));
        }
        showResults();
        updateExercisesButton();
    }

    private HorizontalLayout itemRow(LessonItemRef item, LessonItemOutcome outcome) {
        Span role = new Span(loc.getValue(item.role() == LessonItemRef.Role.NEW
                ? LL_L.LABEL_LESSON_ITEM_NEW : LL_L.LABEL_LESSON_ITEM_REVIEW));
        role.addClassNames(LingoLLMCssStyles.SRS_BADGE, item.role() == LessonItemRef.Role.NEW
                ? LingoLLMCssStyles.SRS_GURU : LingoLLMCssStyles.SRS_APPRENTICE);
        StringBuilder text = new StringBuilder(item.name());
        if (StringUtils.isNotBlank(item.reading()) && !Objects.equals(item.reading(), item.name())) {
            text.append(" (").append(item.reading()).append(")");
        }
        if (StringUtils.isNotBlank(item.meaning())) {
            text.append(" – ").append(item.meaning());
        }
        if (item.isReverse()) {
            text.append(" · ").append(loc.getValue(item.direction().getLabel()));
        }
        HorizontalLayout row = new HorizontalLayout(role, new Span(text.toString()));
        row.addClassName(CssStyles.FLEX_WRAP);
        row.setAlignItems(FlexComponent.Alignment.BASELINE);
        if (outcome != null) {
            Span verdict = new Span(loc.getValue(outcome.correct() ? TestVerdict.CORRECT.getLabel() : TestVerdict.WRONG.getLabel()));
            verdict.addClassName(outcome.correct() ? CssStyles.TEXT_SUCCESS : CssStyles.TEXT_DANGER);
            Span change = new Span(String.format(loc.getValue(LL_L.MSG_SRS_CHANGE),
                    loc.getValue(outcome.before().getLabel()), loc.getValue(outcome.after().getLabel())));
            change.addClassName(CssStyles.TEXT_SECONDARY);
            row.add(verdict);
            if (lesson.getKind().movesSrs()) {
                row.add(change);
            }
        }
        return row;
    }

    /**
     * The score of the newest judged attempt and the feedback of the model, for a finished lesson; when the exercises
     * were repeated, with the number of the attempt.
     */
    private void showResults() {
        results.removeAll();
        if (!lesson.isFinished()) {
            return;
        }
        try {
            List<TestResult> judged = results().stream().filter(result -> result.getScore() != null).toList();
            if (judged.isEmpty()) {
                return;
            }
            TestResult attempt = judged.getLast();
            Span score = new Span(judged.size() == 1
                    ? String.format(loc.getValue(LL_L.MSG_LESSON_SCORE), attempt.getScore(), attempt.getMaxScore())
                    : String.format(loc.getValue(LL_L.MSG_ATTEMPT_SCORE), judged.size(), attempt.getScore(),
                    attempt.getMaxScore()));
            score.addClassName(CssStyles.TEXT_SEMIBOLD);
            results.add(score);
            if (StringUtils.isNotBlank(attempt.getAiSummary())) {
                Span summary = new Span(attempt.getAiSummary());
                summary.addClassName(CssStyles.WHITE_SPACE_NORMAL);
                results.add(summary);
            }
            int number = 0;
            for (TestQuestionResult answer : answerService.findByTestResult(attempt)) {
                number++;
                if (StringUtils.isBlank(answer.getFeedback()) || answer.getVerdict() == null) {
                    continue;
                }
                Span feedback = new Span(number + ". " + loc.getValue(answer.getVerdict().getLabel()) + ": "
                        + answer.getFeedback());
                feedback.addClassName(CssStyles.WHITE_SPACE_NORMAL);
                results.add(feedback);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /**
     * Start for a lesson not started, continue for an attempt left unfinished, judge for an attempt whose exercises are
     * done but not judged (or that did not finish the lesson), repeat for a finished lesson. New exercises only for a
     * finished lesson.
     */
    private void updateExercisesButton() {
        practiseButton.setVisible(lesson.isFinished() && onPractise != null);
        chatButton.setVisible(lesson.isFinished());
        LL_L label = lesson.isFinished() ? LL_L.LABEL_REPEAT_EXERCISES : LL_L.LABEL_START_EXERCISES;
        try {
            TestResult latest = latestResult();
            if (latest != null && !latest.isFinished()) {
                label = LL_L.LABEL_CONTINUE_EXERCISES;
            } else if (needsJudging(latest)) {
                label = LL_L.LABEL_JUDGE_ANSWERS;
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        exercisesButton.setText(loc.getValue(label));
        exercisesButton.setVisible(true);
    }

    /** The attempt is done and its answers are still to be judged, or they are judged but did not finish the lesson. */
    private boolean needsJudging(TestResult attempt) {
        return attempt != null && attempt.isFinished() && (attempt.getScore() == null || !lesson.isFinished());
    }

    /** The attempts at the exercises, oldest first. */
    private List<TestResult> results() throws Exception {
        Test test = lessonService.findTest(lesson);
        return test == null ? List.of() : testResultService.findByTest(test);
    }

    /** The newest attempt at the exercises, null when there is none. */
    private TestResult latestResult() throws Exception {
        List<TestResult> results = results();
        return results.isEmpty() ? null : results.getLast();
    }

    private void exercisesClicked() {
        try {
            TestResult latest = latestResult();
            if (needsJudging(latest)) {
                judge(latest);
            } else {
                openExercises();
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Opens the chat with the tutor about the lesson, after choosing its model. */
    private void openChat() {
        try {
            new ModelChooser().choose(ModelTask.CHAT, loc.getValue(LL_L.LABEL_LESSON_CHAT),
                    LL_L.MSG_LESSON_NO_MODEL, this::openChat);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void openChat(AI ai) {
        try {
            ChatDialog chat = new ChatDialog(lessonChatService.chatFor(lesson), ai,
                    loc.getValue(LL_L.LABEL_LESSON_CHAT) + ": " + StringUtils.defaultString(lesson.getTitle()),
                    LL_L.LABEL_TUTOR);
            chat.create();
            chat.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Opens the exercises, continuing the attempt that was left unfinished, else as a new attempt. */
    void openExercises() {
        try {
            Test test = lessonService.findTest(lesson);
            if (test == null) {
                return;
            }
            TestResult latest = latestResult();
            TestResult result = latest != null && !latest.isFinished() ? latest : testResultService.start(test);
            TestDialog dialog = new TestDialog(test, result);
            dialog.setOnFinish(answers -> judge(result));
            dialog.setOnGradeWithAi(answers -> gradeWithAi(result));
            dialog.setOnClose(this::updateExercisesButton);
            dialog.create();
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Has the answers judged: by the model when some need it (the model is chosen first), else at once. */
    void judge(TestResult result) {
        if (judging != null) {
            return;
        }
        try {
            if (judgingService.needsModel(result)) {
                new ModelChooser().choose(ModelTask.GRADING, loc.getValue(LL_L.LABEL_JUDGING_ANSWERS),
                        LL_L.MSG_LESSON_NO_MODEL, ai -> startJudging(result, ai));
            } else {
                startJudging(result, null);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Has every answer graded by the model, which is chosen first (<i>Grade with AI</i>). */
    void gradeWithAi(TestResult result) {
        if (judging != null) {
            return;
        }
        try {
            new ModelChooser().choose(ModelTask.GRADING, loc.getValue(LL_L.LABEL_GRADE_WITH_AI),
                    LL_L.MSG_JUDGING_NO_MODEL, ai -> startJudging(result, ai, true));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void startJudging(TestResult result, AI ai) {
        startJudging(result, ai, false);
    }

    private void startJudging(TestResult result, AI ai, boolean withAi) {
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
            JudgeCallback callback = new JudgeCallback() {
                @Override
                public void onJudged(List<JudgedQuestion> judged) {
                    access(ui, attributes, () -> {
                        if (judging == null) {
                            return;
                        }
                        stopJudging();
                        completeLesson(judged);
                    });
                }

                @Override
                public void onError(Throwable error) {
                    access(ui, attributes, () -> {
                        if (judging == null) {
                            return;
                        }
                        stopJudging();
                        updateExercisesButton();
                        Notification.error(String.format(loc.getValue(LL_L.MSG_ANSWERS_NOT_JUDGED),
                                InferenceErrors.messageOf(loc, error)), Notification.DURATION_INFINITE);
                    });
                }

                @Override
                public void onCancel() {
                    access(ui, attributes, () -> {
                        stopJudging();
                        updateExercisesButton();
                    });
                }
            };
            CancellationToken token = withAi
                    ? judgingService.judgeWithModel(lesson.getLanguage(), result, ai, callback)
                    : judgingService.judge(lesson.getLanguage(), result, ai, callback);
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

    /**
     * The answers are judged: the lesson is finished and its items reviewed. A repeated attempt at a finished lesson
     * only shows its score.
     */
    void completeLesson(List<JudgedQuestion> judged) {
        try {
            if (lesson.isFinished()) {
                showLesson();
                return;
            }
            lesson = lessonService.complete(lesson, judged, defaultWords);
            Notification.success(loc.getValue(LL_L.MSG_LESSON_FINISHED));
            showLesson();
            onChanged.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /**
     * Runs the change in the session of the user: at once when this thread holds the session (the judging needed no
     * model), else from the thread of the inference through {@code ui.access}.
     */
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

    /** Only for the tests: the text of the exercises button, null when it is hidden. */
    String exercisesButtonText() {
        return exercisesButton.isVisible() ? exercisesButton.getText() : null;
    }

    /** Only for the tests: whether the button of the chat is shown. */
    boolean chatButtonShown() {
        return chatButton.isVisible();
    }

    /** Only for the tests: whether the button of new exercises is shown. */
    boolean practiseButtonShown() {
        return practiseButton.isVisible();
    }

    /** Only for the tests: the texts of the results (score and feedback). */
    List<String> resultTexts() {
        return results.getChildren().map(child -> ((Span) child).getText()).toList();
    }
}
