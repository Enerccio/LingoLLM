package com.github.enerccio.lingollm.ui.dialogs;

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
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.lang.languages.common.TestQuestionGroupHandler;
import com.github.enerccio.lingollm.ui.lang.languages.common.TestQuestionHandler;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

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
 * explanation of the model.
 */
@Configurable
public class TestResultDialog extends Dialog {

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
    private TestQuestionGroupFactoryRegistry groupFactories;

    private final Test test;
    private final TestResult result;
    private final GradeEvaluation evaluation;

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

        VerticalLayout content = new VerticalLayout();
        content.setPadding(false);
        content.setSpacing(true);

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
        add(content);

        Button close = new Button(loc.getValue(L.LABEL_CLOSE), event -> close());
        close.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        getFooter().add(close);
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

    /** For the tests: the texts of the items, one per question. */
    public List<String> itemTexts() {
        return items.stream().map(item -> item.getElement().getTextRecursively()).toList();
    }
}
