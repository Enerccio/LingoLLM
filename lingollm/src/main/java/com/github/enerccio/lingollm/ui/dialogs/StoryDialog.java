package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.model.impl.Story;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.service.StoryService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgeCallback;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgedQuestion;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Furigana;
import com.github.enerccio.lingollm.ui.workspace.ModelChooser;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.markdown.Markdown;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.util.List;
import java.util.function.Consumer;

/**
 * A story of the Fiction tab: its text (readings in brackets as furigana), the plot it was written from and the
 * English translation (folded), and its questions: **Answer the questions** opens the {@link TestDialog} with the story
 * above the questions, a finished attempt is judged (by a model when written answers need one) and shown in the
 * {@link TestResultDialog}; **Results** shows the newest judged attempt again. A story without questions offers
 * **Write the questions** instead (given to the caller, which runs the writing).
 */
@Configurable
public class StoryDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(StoryDialog.class);

    @Autowired
    private Localization loc;

    @Autowired
    private StoryService storyService;

    @Autowired
    private TestResultService testResultService;

    @Autowired
    private TestJudgingService judgingService;

    private final Story story;
    private final Runnable onChanged;
    private final Consumer<Story> onWriteQuestions;

    private final Span score = new Span();
    private Button questionsButton;
    private Button resultsButton;
    private CancellationToken judging;
    private TestGenerationDialog judgingDialog;

    /**
     * @param onChanged        run when the story was deleted or an attempt was finished
     * @param onWriteQuestions has the questions of the story written (the dialog is closed first)
     */
    public StoryDialog(Story story, Runnable onChanged, Consumer<Story> onWriteQuestions) {
        this.story = story;
        this.onChanged = onChanged;
        this.onWriteQuestions = onWriteQuestions;
    }

    public void create() {
        setHeaderTitle(StringUtils.defaultString(story.getTitle()));
        setWidth("760px");
        setResizable(true);

        Markdown text = new Markdown(Furigana.bracketsToRuby(StringUtils.defaultString(story.getText())));
        text.addClassName(CssStyles.FULL_WIDTH);
        Span plot = new Span(loc.getValue(LL_L.LABEL_PLOT) + ": " + StringUtils.defaultString(story.getPlot()));
        plot.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.WHITE_SPACE_NORMAL);
        Details translation = new Details(loc.getValue(LL_L.LABEL_TRANSLATION),
                new Markdown(StringUtils.defaultString(story.getTranslation())));
        translation.addClassName(CssStyles.FULL_WIDTH);
        score.addClassName(CssStyles.TEXT_SEMIBOLD);

        VerticalLayout content = new VerticalLayout(plot, text, translation, score);
        content.setPadding(false);
        add(content);

        Button deleteButton = new Button(loc.getValue(L.LABEL_DELETE), Solid.TRASH.create(), event -> delete());
        deleteButton.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_TERTIARY);
        Button closeButton = new Button(loc.getValue(L.LABEL_CLOSE), event -> close());
        resultsButton = new Button(loc.getValue(LL_L.LABEL_RESULT), Solid.SQUARE_POLL_VERTICAL.create(),
                event -> showResults());
        questionsButton = new Button("", event -> questionsClicked());
        questionsButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        getFooter().add(deleteButton, closeButton, resultsButton, questionsButton);
        update();
    }

    /** The score of the newest judged attempt and the buttons for the state of the questions. */
    private void update() {
        try {
            Test test = storyService.findTest(story);
            TestResult judged = latestJudged(test);
            score.setVisible(judged != null);
            if (judged != null) {
                score.setText(String.format(loc.getValue(LL_L.MSG_LESSON_SCORE), judged.getScore(),
                        judged.getMaxScore()));
            }
            resultsButton.setVisible(judged != null);
            questionsButton.setText(loc.getValue(test == null ? LL_L.LABEL_WRITE_QUESTIONS : LL_L.LABEL_ANSWER_QUESTIONS));
            questionsButton.setIcon(test == null ? Solid.ROBOT.create() : Solid.PEN.create());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private TestResult latestJudged(Test test) throws Exception {
        if (test == null) {
            return null;
        }
        List<TestResult> results = testResultService.findByTest(test);
        for (int i = results.size() - 1; i >= 0; i--) {
            TestResult result = results.get(i);
            if (result.isFinished() && result.getScore() != null) {
                return result;
            }
        }
        return null;
    }

    private void questionsClicked() {
        try {
            Test test = storyService.findTest(story);
            if (test == null) {
                close();
                onWriteQuestions.accept(story);
                return;
            }
            List<TestResult> results = testResultService.findByTest(test);
            TestResult latest = results.isEmpty() ? null : results.getLast();
            if (latest != null && latest.isFinished() && latest.getScore() == null) {
                // answered, but the judging did not end
                judge(test, latest);
                return;
            }
            TestResult result = latest != null && !latest.isFinished() ? latest : testResultService.start(test);
            TestDialog dialog = new TestDialog(test, result);
            dialog.setPassage(loc.getValue(LL_L.LABEL_STORY), story.getText());
            dialog.setOnFinish(answers -> judge(test, result));
            dialog.setOnClose(this::update);
            dialog.create();
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Has the answers judged: by a model when some need one (it is chosen first), else at once. */
    void judge(Test test, TestResult result) {
        if (judging != null) {
            return;
        }
        try {
            if (judgingService.needsModel(result)) {
                new ModelChooser().choose(ModelTask.GRADING, loc.getValue(LL_L.LABEL_JUDGING_ANSWERS),
                        LL_L.MSG_JUDGING_NO_MODEL, ai -> startJudging(test, result, ai));
            } else {
                startJudging(test, result, null);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void startJudging(Test test, TestResult result, AI ai) {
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
            CancellationToken token = judgingService.judge(story.getLanguage(), result, ai, new JudgeCallback() {
                @Override
                public void onJudged(List<JudgedQuestion> judged) {
                    access(ui, attributes, () -> {
                        if (judging == null) {
                            return;
                        }
                        stopJudging();
                        update();
                        onChanged.run();
                        openResult(test, result);
                    });
                }

                @Override
                public void onError(Throwable error) {
                    access(ui, attributes, () -> {
                        if (judging == null) {
                            return;
                        }
                        stopJudging();
                        update();
                        Notification.error(String.format(loc.getValue(LL_L.MSG_ANSWERS_NOT_JUDGED),
                                InferenceErrors.messageOf(loc, error)), Notification.DURATION_INFINITE);
                    });
                }

                @Override
                public void onCancel() {
                    access(ui, attributes, () -> {
                        stopJudging();
                        update();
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
        }
        if (token != null && !token.isCancelled()) {
            token.cancel();
        }
    }

    /** Shows the newest judged attempt again. */
    private void showResults() {
        try {
            Test test = storyService.findTest(story);
            TestResult judged = latestJudged(test);
            if (judged != null) {
                openResult(test, judged);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void openResult(Test test, TestResult result) {
        try {
            TestResult loaded = testResultService.find(result.getId());
            TestResultDialog dialog = new TestResultDialog(test, loaded != null ? loaded : result, null);
            dialog.create();
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void delete() {
        ConfirmDialog.show(String.format(loc.getValue(LL_L.MSG_CONFIRM_DELETE_STORY),
                StringUtils.defaultString(story.getTitle())), () -> {
            try {
                storyService.delete(story, false);
                close();
                onChanged.run();
            } catch (Exception e) {
                UIUtils.internalServerError(loc, e);
            }
        });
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
            log.warn("The UI is gone, the judged story questions are not shown");
        }
    }

    /** Only for the tests: the text of the questions button. */
    public String questionsButtonText() {
        return questionsButton.getText();
    }
}
