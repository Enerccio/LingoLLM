package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.factories.TestQuestionFactory;
import com.github.enerccio.lingollm.domain.factories.TestQuestionGroupFactory;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionGroup;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionResult;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.service.GradeTestService.GradeEvaluation;
import com.github.enerccio.lingollm.domain.service.TestQuestionFactoryRegistry;
import com.github.enerccio.lingollm.domain.service.TestQuestionGroupFactoryRegistry;
import com.github.enerccio.lingollm.domain.service.TestQuestionGroupService;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgeCallback;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgedQuestion;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.lang.languages.common.TestQuestionGroupHandler;
import com.github.enerccio.lingollm.ui.lang.languages.common.TestQuestionHandler;
import com.github.enerccio.lingollm.ui.workspace.ModelChooser;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.server.VaadinSession;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The result of a judged attempt at a test: for a grade test the level it shows with the points by level, for another
 * test the score; the impressions of the model when it wrote them; then every question as the learner answered it
 * (rendered by its handler, read only), the learner's answer next to the correct one, the verdict and the feedback or
 * explanation of the model. An attempt that is not a grade test and was not graded by the model yet can be: <i>Grade
 * with AI</i> has the model grade every answer and shows the attempt again with its verdicts and its summary.
 */
@Configurable
public class TestResultDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(TestResultDialog.class);

    @Autowired
    private Localization loc;

    @Autowired
    private TestQuestionService questionService;

    @Autowired
    private TestQuestionGroupService groupService;

    @Autowired
    private TestQuestionResultService answerService;

    @Autowired
    private TestQuestionFactoryRegistry questionFactories;

    @Autowired
    private TestJudgingService judgingService;

    @Autowired
    private TestResultService resultService;

    @Autowired
    private TestQuestionGroupFactoryRegistry groupFactories;

    private final Test test;
    private TestResult result;
    private final GradeEvaluation evaluation;
    private final VerticalLayout content = new VerticalLayout();
    private Button aiButton;
    private Runnable onGraded;
    private CancellationToken grading;
    private TestGenerationDialog gradingDialog;

    // for the tests: the items shown
    private final List<Div> items = new java.util.ArrayList<>();

    /**
     * @param evaluation the evaluation of a grade test, null for another test
     */
    public TestResultDialog(Test test, TestResult result, GradeEvaluation evaluation) {
        this.test = test;
        this.result = result;
        this.evaluation = evaluation;
    }

    public void create() throws Exception {
        TestDialog.sizeForScreen(this);
        setHeaderTitle(evaluation != null || test.getName() == null ? loc.getValue(LL_L.LABEL_GRADE_TEST_RESULT)
                : test.getName());
        Button closeButton = new Button(VaadinIcon.CLOSE.create(), event -> close());
        closeButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        closeButton.setTooltipText(loc.getValue(L.LABEL_CLOSE));
        getHeader().add(closeButton);

        content.setPadding(false);
        content.setSpacing(true);
        add(content);
        fill();

        aiButton = new Button(loc.getValue(LL_L.LABEL_GRADE_WITH_AI), VaadinIcon.MAGIC.create(),
                event -> gradeWithAi());
        updateAiButton();
        Button close = new Button(loc.getValue(L.LABEL_CLOSE), event -> close());
        close.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        getFooter().add(aiButton, close);
    }

    /** Called after the model graded the attempt (the attempt is saved with its new verdicts). */
    public void setOnGraded(Runnable onGraded) {
        this.onGraded = onGraded;
    }

    /** Whether the model can grade the attempt: a finished attempt, not at a grade test, not graded by it yet. */
    boolean canGradeWithAi() {
        return result.isFinished() && !result.isAiGraded() && test.getType() != TestType.GRADE;
    }

    private void updateAiButton() {
        aiButton.setVisible(canGradeWithAi());
        aiButton.setEnabled(grading == null);
    }

    /** The score, the impressions or the summary of the model, then every question. */
    private void fill() throws Exception {
        content.removeAll();
        items.clear();
        Span summary;
        if (evaluation != null) {
            String points = evaluation.levels().stream()
                    .map(level -> level.level().name() + " " + level.score() + "/" + level.maxScore())
                    .collect(Collectors.joining(", "));
            summary = new Span(String.format(loc.getValue(LL_L.MSG_GRADE_TEST_RESULT_LEVEL),
                    loc.getValue(evaluation.level().getLabel()), points));
        } else {
            summary = new Span(String.format(loc.getValue(LL_L.MSG_LESSON_SCORE),
                    result.getScore() == null ? 0 : result.getScore(),
                    result.getMaxScore() == null ? 0 : result.getMaxScore()));
        }
        summary.addClassNames(CssStyles.TEXT_SEMIBOLD, CssStyles.WHITE_SPACE_NORMAL);
        content.add(summary);
        String impressions = evaluation != null ? evaluation.impressions() : result.getImpressions();
        if (StringUtils.isNotBlank(result.getAiSummary())) {
            impressions = result.getAiSummary();
        }
        if (StringUtils.isNotBlank(impressions)) {
            Div box = new Div(impressions);
            box.addClassNames(LingoLLMCssStyles.TEST_RESULT_EXPLANATION, CssStyles.FULL_WIDTH);
            content.add(box);
        }

        Map<Long, TestQuestionResult> answers = new HashMap<>();
        for (TestQuestionResult answer : answerService.findByTestResult(result)) {
            if (answer.getQuestion() != null) {
                answers.put(answer.getQuestion().getId(), answer);
            }
        }
        Map<Long, TestQuestionGroup> groups = new HashMap<>();
        for (TestQuestionGroup group : groupService.findByTest(test)) {
            groups.put(group.getId(), group);
        }
        Set<Long> groupsShown = new HashSet<>();
        int number = 0;
        for (TestQuestion question : questionService.findByTest(test)) {
            number++;
            Long groupId = question.getQuestionGroup() == null ? null : question.getQuestionGroup().getId();
            if (groupId != null && groups.containsKey(groupId) && groupsShown.add(groupId)) {
                Component group = renderGroup(groups.get(groupId));
                if (group != null) {
                    content.add(group);
                }
            }
            Div item = item(number, question, answers.get(question.getId()));
            items.add(item);
            content.add(item);
        }
    }

    /** Has the model grade every answer; the model is chosen first. */
    void gradeWithAi() {
        if (grading != null || !canGradeWithAi()) {
            return;
        }
        try {
            new ModelChooser().choose(ModelTask.GRADING, loc.getValue(LL_L.LABEL_GRADE_WITH_AI),
                    LL_L.MSG_JUDGING_NO_MODEL, this::startGrading);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void startGrading(AI ai) {
        UI ui = UI.getCurrent();
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        try {
            gradingDialog = new TestGenerationDialog(LL_L.LABEL_JUDGING_ANSWERS, this::stopGrading);
            gradingDialog.create();
            gradingDialog.setStatus(loc.getValue(LL_L.MSG_JUDGING_ANSWERS));
            gradingDialog.open();
            grading = new CancellationToken();
            updateAiButton();
            CancellationToken token = judgingService.judgeWithModel(test.getLanguage(), result, ai,
                    new JudgeCallback() {
                        @Override
                        public void onJudged(List<JudgedQuestion> judged) {
                            access(ui, attributes, () -> {
                                if (grading == null) {
                                    return;
                                }
                                stopGrading();
                                graded();
                            });
                        }

                        @Override
                        public void onError(Throwable error) {
                            access(ui, attributes, () -> {
                                if (grading == null) {
                                    return;
                                }
                                stopGrading();
                                Notification.error(String.format(loc.getValue(LL_L.MSG_ANSWERS_NOT_JUDGED),
                                        InferenceErrors.messageOf(loc, error)), Notification.DURATION_INFINITE);
                            });
                        }

                        @Override
                        public void onCancel() {
                            access(ui, attributes, () -> stopGrading());
                        }
                    });
            if (grading != null) {
                grading = token;
            }
        } catch (Exception e) {
            stopGrading();
            UIUtils.internalServerError(loc, e);
        }
    }

    private void stopGrading() {
        CancellationToken token = grading;
        grading = null;
        if (gradingDialog != null) {
            gradingDialog.close();
            gradingDialog = null;
            if (token != null) {
                token.cancel();
            }
        }
        if (aiButton != null) {
            updateAiButton();
        }
    }

    /** The attempt is graded: it is shown again with the new verdicts. */
    private void graded() {
        try {
            TestResult reloaded = resultService.findForUser(result.getUuid());
            if (reloaded != null) {
                result = reloaded;
            }
            fill();
            updateAiButton();
            if (onGraded != null) {
                onGraded.run();
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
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
            log.warn("The UI is gone, the graded answers are not shown");
        }
    }

    /** One question: the verdict, the question as answered, the correct answer and the learner's, the explanation. */
    private Div item(int number, TestQuestion question, TestQuestionResult answer) {
        TestQuestionFactory factory = questionFactories.getFactory(question);
        TestQuestionHandler<?> handler = factory == null ? null : factory.createHandler(test, question);
        TestVerdict verdict = answer == null || answer.getVerdict() == null ? TestVerdict.WRONG : answer.getVerdict();
        boolean dontKnow = answer == null || answer.isDontKnow() || answer.getAnswer() == null;

        Div item = new Div();
        item.addClassName(LingoLLMCssStyles.TEST_RESULT_ITEM);
        Span title = new Span(number + ". " + (question.getLevel() == null ? "" : question.getLevel().name() + " · ")
                + loc.getValue(verdict.getLabel()));
        title.addClassName(CssStyles.TEXT_SEMIBOLD);
        if (verdict == TestVerdict.CORRECT) {
            title.addClassName(CssStyles.TEXT_SUCCESS);
        } else if (verdict == TestVerdict.WRONG) {
            title.addClassName(CssStyles.TEXT_ERROR);
        }
        item.add(title);
        if (handler == null) {
            return item;
        }

        // the question as the learner answered it, nothing can be changed
        Component view = handler.render();
        if (!dontKnow) {
            handler.setAnswer(answer.getAnswer());
        }
        view.getElement().setEnabled(false);
        item.add(view);

        String yours = dontKnow ? null : handler.describeAnswer(answer.getAnswer());
        item.add(line(LL_L.LABEL_YOUR_ANSWER, yours == null ? loc.getValue(LL_L.LABEL_DONT_KNOW) : yours));
        String correct = handler.getCorrectAnswerText();
        if (correct != null) {
            item.add(line(LL_L.LABEL_CORRECT_ANSWER, correct));
        }
        if (answer != null && StringUtils.isNotBlank(answer.getFeedback())) {
            Div explanation = new Div(answer.getFeedback());
            explanation.addClassName(LingoLLMCssStyles.TEST_RESULT_EXPLANATION);
            item.add(explanation);
        }
        return item;
    }

    private Div line(LL_L label, String text) {
        Span name = new Span(loc.getValue(label) + ": ");
        name.addClassName(CssStyles.TEXT_SEMIBOLD);
        Div line = new Div(name, new Span(text));
        line.addClassName(CssStyles.WHITE_SPACE_NORMAL);
        return line;
    }

    private Component renderGroup(TestQuestionGroup group) {
        TestQuestionGroupFactory factory = groupFactories.getFactory(group);
        TestQuestionGroupHandler<?> handler = factory == null ? null : factory.createHandler(test, group);
        return handler == null ? null : handler.render();
    }

    /** For the tests: clicks <i>Grade with AI</i>. */
    public void gradeWithAiForTest() {
        gradeWithAi();
    }

    /** For the tests: whether <i>Grade with AI</i> is offered. */
    public boolean isGradeWithAiShown() {
        return aiButton != null && aiButton.isVisible();
    }

    /** For the tests: the attempt shown. */
    public TestResult getResult() {
        return result;
    }

    /** For the tests: the texts of the items, one per question. */
    public List<String> itemTexts() {
        return items.stream().map(item -> item.getElement().getTextRecursively()).toList();
    }
}
