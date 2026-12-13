package com.github.enerccio.lingollm.ui.dialogs;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.GradedBy;
import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.factories.TestQuestionFactory;
import com.github.enerccio.lingollm.domain.factories.TestQuestionGroupFactory;
import com.github.enerccio.lingollm.domain.model.LessonSection;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionGroup;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionResult;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.ComplexTopicService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.domain.service.TestQuestionFactoryRegistry;
import com.github.enerccio.lingollm.domain.service.TestQuestionGroupFactoryRegistry;
import com.github.enerccio.lingollm.domain.service.TestQuestionGroupService;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService;
import com.github.enerccio.lingollm.domain.service.TopicReportService;
import com.github.enerccio.lingollm.domain.service.TranslationService;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.dto.StudySession;
import com.github.enerccio.lingollm.domain.service.dto.TopicStep;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.components.LingoAvatar;
import com.github.enerccio.lingollm.ui.lang.languages.common.TestQuestionGroupHandler;
import com.github.enerccio.lingollm.ui.lang.languages.common.TestQuestionHandler;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Furigana;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ModalityMode;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.markdown.Markdown;
import com.vaadin.flow.component.progressbar.ProgressBar;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.Random;

/**
 * A topic, guided one step at a time with the tutor ({@link LingoAvatar}), on the whole screen: the step the learner is
 * at ({@link ComplexTopicService#steps}, the same place as in the classic {@link TopicDialog}) and nothing else, with
 * one big button at the bottom.
 * <ul>
 *     <li>a section of a lesson: the tutor says it, a paragraph per bubble;</li>
 *     <li>its exercises: a question per screen, <i>Check</i> records the answer in the attempt that goes on (the same
 *     one the classic window uses) and says at once whether it is right, for the questions the server judges itself
 *     ({@link TestQuestionHandler#judge}); what the learner wrote is judged by the model when the lesson ends. After
 *     the last exercises of a lesson the attempt is finished and judged ({@link LessonJudging}), then the score;</li>
 *     <li>the review of earlier cards and the sentences to translate: the tutor says what comes, the button opens the
 *     {@link StudyDialog} / {@link TranslationDialog};</li>
 *     <li>a lesson not written yet: <i>Write it now</i>; the end of the topic: the scores and the report.</li>
 * </ul>
 * <i>Classic view</i> switches to the {@link TopicDialog} at the same place.
 */
@Configurable
public class GuidedTopicDialog extends Dialog {

    /** How long the tutor talks for a bubble: a second per this many characters, within the bounds below. */
    private static final double CHARACTERS_PER_SECOND = 15;
    private static final double MIN_TALK = 1.5;
    private static final double MAX_TALK = 8;
    /** A paragraph shorter than this goes into the bubble of the next one. */
    private static final int SHORT_PARAGRAPH = 60;
    /** The share of the points from which the end of a lesson is celebrated. */
    private static final double CELEBRATE = 0.8;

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
    private TestQuestionService questionService;

    @Autowired
    private TestQuestionGroupService groupService;

    @Autowired
    private TestQuestionResultService answerService;

    @Autowired
    private TestQuestionFactoryRegistry questionFactories;

    @Autowired
    private TestQuestionGroupFactoryRegistry groupFactories;

    @Autowired
    private TopicGenerationService topicGenerationService;

    @Autowired
    private TopicReportService topicReportService;

    @Autowired
    private StudyService studyService;

    @Autowired
    private TranslationService translationService;

    private ComplexTopic topic;
    private final List<Word> defaultWords;
    private final Runnable onChanged;
    private Runnable onClassicView;
    private Consumer<String> onPlanNext;
    private List<Lesson> lessons = List.of();
    private List<TopicStep> steps = List.of();
    // the step shown: always the topic's step
    private int shown;

    private final LingoAvatar tutor = new LingoAvatar();
    private final Div bubble = new Div();
    private final Div stage = new Div();
    private final Div feedback = new Div();
    private final ProgressBar progress = new ProgressBar();
    private Button mainButton;
    private Button secondButton;
    private Runnable mainAction = () -> {
    };
    private Runnable secondAction = () -> {
    };

    // a section: its bubbles and the one shown
    private List<String> bubbles = List.of();
    private int bubbleIndex;

    // exercises: the questions of the section, their handlers, the one shown, and the attempt
    private Lesson exerciseLesson;
    private TestResult attempt;
    private final List<TestQuestion> questions = new ArrayList<>();
    private final List<TestQuestionHandler<?>> handlers = new ArrayList<>();
    private Test test;
    private int questionIndex;
    private Component questionView;

    private LessonJudging judging;
    private final TopicWriting writing = new TopicWriting();

    /**
     * @param defaultWords the words of the static data of the language, for the new words of the lessons
     * @param onChanged    called when the topic changed (a step done, a lesson written)
     */
    public GuidedTopicDialog(ComplexTopic topic, List<Word> defaultWords, Runnable onChanged) {
        this.topic = topic;
        this.defaultWords = defaultWords == null ? List.of() : defaultWords;
        this.onChanged = onChanged;
    }

    /**
     * Offers <i>Classic view</i>, which closes the dialog and runs this (opens the topic in a {@link TopicDialog}).
     * Call before {@link #create()}.
     */
    public void setOnClassicView(Runnable onClassicView) {
        this.onClassicView = onClassicView;
    }

    /**
     * Offers <i>Plan this topic</i> at the end of the report, which closes the dialog and gives this the topic the
     * report suggests (to fill the field of a new topic).
     */
    public void setOnPlanNext(Consumer<String> onPlanNext) {
        this.onPlanNext = onPlanNext;
    }

    public void create() throws Exception {
        addClassName(CssStyles.PHONE_DIALOG);
        setWidth("100%");
        setHeight("100%");
        setModality(ModalityMode.STRICT);
        setCloseOnOutsideClick(false);
        setDraggable(false);
        setResizable(false);

        Button closeButton = new Button(VaadinIcon.CLOSE.create(), event -> close());
        closeButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        closeButton.setTooltipText(loc.getValue(L.LABEL_CLOSE));
        progress.setMin(0);
        progress.setMax(1);
        progress.addClassName(CssStyles.FULL_WIDTH);
        Div header = new Div(closeButton, progress);
        header.addClassName(LingoLLMCssStyles.GUIDED_HEADER);
        if (onClassicView != null) {
            Button classicButton = new Button(VaadinIcon.LIST.create(), event -> {
                close();
                onClassicView.run();
            });
            classicButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            classicButton.setTooltipText(loc.getValue(LL_L.LABEL_CLASSIC_VIEW));
            classicButton.setAriaLabel(loc.getValue(LL_L.LABEL_CLASSIC_VIEW));
            header.add(classicButton);
        }
        getHeader().add(header);

        tutor.addClassName(LingoLLMCssStyles.GUIDED_AVATAR);
        bubble.addClassName(LingoLLMCssStyles.GUIDED_BUBBLE);
        Div tutorRow = new Div(tutor, bubble);
        tutorRow.addClassName(LingoLLMCssStyles.GUIDED_TUTOR);
        stage.addClassName(LingoLLMCssStyles.GUIDED_STAGE);
        Div column = new Div(tutorRow, stage);
        column.addClassName(LingoLLMCssStyles.GUIDED);
        add(column);

        feedback.addClassName(LingoLLMCssStyles.GUIDED_FEEDBACK);
        feedback.setVisible(false);
        secondButton = new Button("", event -> secondAction.run());
        secondButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        mainButton = new Button("", event -> mainAction.run());
        mainButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_LARGE);
        Div buttons = new Div(secondButton, mainButton);
        buttons.addClassName(LingoLLMCssStyles.GUIDED_BUTTONS);
        Div footer = new Div(feedback, buttons);
        footer.addClassName(LingoLLMCssStyles.GUIDED_FOOTER);
        getFooter().add(footer);

        addOpenedChangeListener(event -> {
            if (!event.isOpened() && judging != null && judging.isRunning()) {
                judging.stop();
            }
        });

        reload();
        showStep();
    }

    /** Reads the topic, its lessons and its steps again. */
    private void reload() throws Exception {
        ComplexTopic loaded = topicService.find(topic.getId());
        if (loaded != null) {
            topic = loaded;
        }
        lessons = topicService.findLessons(topic);
        steps = ComplexTopicService.steps(topic, lessons);
        shown = Math.max(0, Math.min(topic.getStep(), steps.size() - 1));
    }

    /** Shows the step the learner is at, from its start. */
    private void showStep() {
        TopicStep step = steps.get(shown);
        clearScreen();
        tutor.setState(LingoAvatar.State.IDLE);
        tutor.look(0, 0);
        showProgress(0);
        try {
            switch (step.kind()) {
                case PART -> startSection(step);
                case EXERCISES -> startExercises(step);
                case REVIEW -> showReview(step);
                case TRANSLATE -> showTranslate(step);
                case WAITING -> showWaiting(step);
                case DONE -> showDone();
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void clearScreen() {
        stage.removeAll();
        feedback.setVisible(false);
        feedback.removeClassNames(LingoLLMCssStyles.GUIDED_FEEDBACK_RIGHT, LingoLLMCssStyles.GUIDED_FEEDBACK_WRONG);
        secondButton.setVisible(false);
        mainButton.setEnabled(true);
    }

    /** The progress of the topic, with {@code within} (0 to 1) of the step shown done. */
    private void showProgress(double within) {
        int parts = topic.getParts().size();
        double from = ComplexTopicService.progress(steps, parts, shown);
        double to = shown + 1 < steps.size() ? ComplexTopicService.progress(steps, parts, shown + 1) : 1;
        progress.setValue(Math.max(0, Math.min(1, from + (to - from) * within)));
    }

    /** The tutor says the text (Markdown, readings in brackets as furigana). */
    private void say(String markdown) {
        bubble.removeAll();
        Markdown text = new Markdown(Furigana.bracketsToRuby(StringUtils.defaultString(markdown)));
        bubble.add(text);
        bubble.setVisible(StringUtils.isNotBlank(markdown));
        String plain = StringUtils.defaultString(markdown);
        tutor.talk(Math.max(MIN_TALK, Math.min(MAX_TALK, plain.length() / CHARACTERS_PER_SECOND)));
    }

    private void main(String label, Runnable action) {
        mainButton.setText(label);
        mainAction = action;
    }

    private void second(String label, Runnable action) {
        secondButton.setText(label);
        secondButton.setVisible(true);
        secondAction = action;
    }

    // --- a section ---

    private void startSection(TopicStep step) {
        LessonSection section = ComplexTopicService.sectionsOf(lessons.get(step.lesson())).get(step.section());
        bubbles = bubbles(section.title(), section.text());
        bubbleIndex = 0;
        showBubble();
    }

    private void showBubble() {
        say(bubbles.get(bubbleIndex));
        showProgress((double) bubbleIndex / bubbles.size());
        main(loc.getValue(LL_L.LABEL_CONTINUE_TEST), () -> {
            if (bubbleIndex < bubbles.size() - 1) {
                bubbleIndex++;
                showBubble();
            } else {
                advance();
            }
        });
    }

    /**
     * The text of a section as bubbles: a paragraph each (split at empty lines), a heading or a short paragraph
     * together with the next one, the title of the section in bold in the first.
     */
    static List<String> bubbles(String title, String text) {
        List<String> result = new ArrayList<>();
        StringBuilder pending = new StringBuilder();
        if (StringUtils.isNotBlank(title)) {
            pending.append("**").append(title.strip()).append("**");
        }
        for (String paragraph : StringUtils.defaultString(text).split("\\n\\s*\\n")) {
            String part = paragraph.strip();
            if (part.isEmpty()) {
                continue;
            }
            if (!pending.isEmpty()) {
                pending.append("\n\n");
            }
            pending.append(part);
            boolean heading = part.startsWith("#") && !part.contains("\n");
            if (!heading && pending.length() >= SHORT_PARAGRAPH) {
                result.add(pending.toString());
                pending.setLength(0);
            }
        }
        if (!pending.isEmpty()) {
            if (result.isEmpty() || pending.length() >= SHORT_PARAGRAPH) {
                result.add(pending.toString());
            } else {
                result.set(result.size() - 1, result.getLast() + "\n\n" + pending);
            }
        }
        return result.isEmpty() ? List.of("") : result;
    }

    // --- exercises ---

    private void startExercises(TopicStep step) throws Exception {
        Lesson lesson = lessons.get(step.lesson());
        if (lesson.isFinished()) {
            showLessonResult(lesson);
            return;
        }
        test = lessonService.findTest(lesson);
        if (test == null) {
            advance();
            return;
        }
        exerciseLesson = lesson;
        TestResult latest = latestResult(lesson);
        if (ComplexTopicService.finishesLesson(steps, shown) && latest != null && latest.isFinished()) {
            // the answers were given, judging them did not finish the lesson
            attempt = latest;
            showNotJudged();
            return;
        }
        attempt = latest != null && !latest.isFinished() ? latest : testResultService.start(test);

        List<Integer> ordinals = ComplexTopicService.questionsOf(lesson, step.section());
        questions.clear();
        handlers.clear();
        for (TestQuestion question : questionService.findByTest(test)) {
            if (ordinals.contains(question.getOrdinal())) {
                questions.add(question);
                TestQuestionFactory factory = questionFactories.getFactory(question);
                handlers.add(factory == null ? null : factory.createHandler(test, question));
            }
        }
        Map<Long, TestQuestionResult> recorded = new HashMap<>();
        for (TestQuestionResult answer : answerService.findByTestResult(attempt)) {
            if (answer.getQuestion() != null) {
                recorded.put(answer.getQuestion().getId(), answer);
            }
        }
        questionIndex = 0;
        while (questionIndex < questions.size()) {
            TestQuestionResult answer = recorded.get(questions.get(questionIndex).getId());
            if (answer == null || answer.getAnswer() == null && !answer.isDontKnow()) {
                break;
            }
            questionIndex++;
        }
        if (questionIndex >= questions.size()) {
            sectionDone();
        } else {
            showQuestion();
        }
    }

    private void showQuestion() {
        clearScreen();
        tutor.setState(LingoAvatar.State.IDLE);
        tutor.look(0, -0.5);
        showProgress((double) questionIndex / questions.size());
        say(questionIndex == 0 && questions.size() > 1
                ? String.format(loc.getValue(LL_L.MSG_TOPIC_EXERCISES), questions.size())
                : String.format(loc.getValue(LL_L.MSG_QUESTION_OF), questionIndex + 1, questions.size()));
        TestQuestion question = questions.get(questionIndex);
        TestQuestionHandler<?> handler = handlers.get(questionIndex);
        Component group = renderGroup(question);
        if (group != null) {
            stage.add(group);
        }
        questionView = handler == null ? unavailable() : handler.render();
        stage.add(questionView);
        main(loc.getValue(LL_L.LABEL_CHECK), () -> check(false));
        second(loc.getValue(LL_L.LABEL_DONT_KNOW), () -> check(true));
    }

    private Component renderGroup(TestQuestion question) {
        if (question.getQuestionGroup() == null) {
            return null;
        }
        try {
            TestQuestionGroup group = groupService.find(question.getQuestionGroup().getId());
            TestQuestionGroupFactory factory = group == null ? null : groupFactories.getFactory(group);
            TestQuestionGroupHandler<?> handler = factory == null ? null : factory.createHandler(test, group);
            return handler == null ? null : handler.render();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return null;
        }
    }

    private Component unavailable() {
        Div notice = new Div(loc.getValue(LL_L.MSG_TEST_QUESTION_UNAVAILABLE));
        notice.addClassNames(CssStyles.NOTICE_WARNING, CssStyles.WHITE_SPACE_NORMAL);
        return notice;
    }

    /**
     * Records the answer of the question shown (or that the learner doesn't know it) and says whether it is right, when
     * the server can tell.
     */
    private void check(boolean dontKnow) {
        TestQuestion question = questions.get(questionIndex);
        TestQuestionHandler<?> handler = handlers.get(questionIndex);
        String answer = dontKnow || handler == null ? null : handler.getAnswer();
        if (!dontKnow && handler != null && StringUtils.isBlank(answer)) {
            showFeedback(null, loc.getValue(LL_L.MSG_GUIDED_NO_ANSWER));
            return;
        }
        try {
            answerService.record(attempt, question, answer, dontKnow || handler == null);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        questionView.getElement().setEnabled(false);
        secondButton.setVisible(false);
        String expected = handler == null ? null : handler.getCorrectAnswerText();
        TestVerdict verdict = dontKnow || handler == null ? TestVerdict.WRONG : handler.judge(answer);
        if (verdict == TestVerdict.CORRECT) {
            tutor.react(LingoAvatar.Reaction.CORRECT);
            showFeedback(true, loc.getValue(LL_L.ENUM_VERDICT_CORRECT));
        } else if (verdict == null) {
            String text = loc.getValue(LL_L.MSG_GUIDED_JUDGED_LATER);
            if (StringUtils.isNotBlank(expected)) {
                text += " " + String.format(loc.getValue(LL_L.MSG_GUIDED_GOOD_ANSWER), expected);
            }
            showFeedback(null, text);
        } else if (verdict == TestVerdict.WRONG && !dontKnow && handler.hasOtherCorrectAnswers()) {
            showFeedback(null, String.format(loc.getValue(LL_L.MSG_GUIDED_OTHER_ORDER), StringUtils.defaultString(expected)));
        } else if (verdict == TestVerdict.PARTIAL) {
            showFeedback(false, String.format(loc.getValue(LL_L.MSG_GUIDED_PARTIAL), StringUtils.defaultString(expected)));
        } else {
            tutor.react(LingoAvatar.Reaction.WRONG);
            showFeedback(false, String.format(loc.getValue(LL_L.MSG_GUIDED_WRONG), StringUtils.defaultString(expected)));
        }
        main(loc.getValue(LL_L.LABEL_CONTINUE_TEST), () -> {
            questionIndex++;
            if (questionIndex < questions.size()) {
                showQuestion();
            } else {
                sectionDone();
            }
        });
    }

    /** The sheet above the button: green when right, red when wrong, plain otherwise. */
    private void showFeedback(Boolean right, String text) {
        feedback.removeAll();
        feedback.removeClassNames(LingoLLMCssStyles.GUIDED_FEEDBACK_RIGHT, LingoLLMCssStyles.GUIDED_FEEDBACK_WRONG);
        if (right != null) {
            feedback.addClassName(right ? LingoLLMCssStyles.GUIDED_FEEDBACK_RIGHT : LingoLLMCssStyles.GUIDED_FEEDBACK_WRONG);
        }
        feedback.add(new Markdown(Furigana.bracketsToRuby(text)));
        feedback.setVisible(true);
    }

    /** The questions of the section are answered: on to the next step, or at the end of the lesson the judging. */
    private void sectionDone() {
        if (!ComplexTopicService.finishesLesson(steps, shown)) {
            advance();
            return;
        }
        try {
            attempt.setFinished(true);
            attempt = testResultService.save(attempt);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        judge();
    }

    private void showNotJudged() {
        say(loc.getValue(LL_L.MSG_GUIDED_NOT_JUDGED));
        main(loc.getValue(LL_L.LABEL_JUDGE_ANSWERS), this::judge);
    }

    /** Has the finished attempt judged; the tutor thinks meanwhile. */
    private void judge() {
        clearScreen();
        showProgress(1);
        tutor.setState(LingoAvatar.State.THINKING);
        say(loc.getValue(LL_L.MSG_GUIDED_JUDGING));
        mainButton.setEnabled(false);
        Lesson lesson = exerciseLesson;
        judging = new LessonJudging(lesson, defaultWords, new LessonJudging.Listener() {
            @Override
            public void judgingWithModel() {
                second(loc.getValue(L.LABEL_STOP), () -> judging.stop());
            }

            @Override
            public void completed() {
                onChanged.run();
                refreshAndShow();
            }

            @Override
            public void ended() {
                refreshAndShow();
            }
        });
        judging.judge(attempt);
    }

    /** The lesson is finished: its score; the tutor celebrates a good one. */
    /**
     * The lesson is finished: the score, then each answer the model judged (what the learner wrote; the others were
     * judged when they were checked) on a screen of its own, the question as answered, the verdict, the correct
     * answer and the model's comment.
     */
    private void showLessonResult(Lesson lesson) throws Exception {
        showProgress(1);
        TestResult judged = judgedResult(lesson);
        StringBuilder text = new StringBuilder(loc.getValue(LL_L.MSG_LESSON_FINISHED));
        List<TestQuestionResult> written = new ArrayList<>();
        Map<Long, TestQuestion> byId = new HashMap<>();
        Test lessonTest = lessonService.findTest(lesson);
        if (judged != null && judged.getScore() != null) {
            text.append(' ').append(String.format(loc.getValue(LL_L.MSG_LESSON_SCORE), judged.getScore(),
                    judged.getMaxScore()));
            double share = judged.getMaxScore() == null || judged.getMaxScore() <= 0 ? 0
                    : judged.getScore().doubleValue() / judged.getMaxScore().doubleValue();
            tutor.react(share >= CELEBRATE ? LingoAvatar.Reaction.CELEBRATE : LingoAvatar.Reaction.CORRECT);
            if (StringUtils.isNotBlank(judged.getAiSummary())) {
                text.append("\n\n").append(judged.getAiSummary());
            }
            if (lessonTest != null) {
                for (TestQuestion question : questionService.findByTest(lessonTest)) {
                    byId.put(question.getId(), question);
                }
                for (TestQuestionResult answer : answerService.findByTestResult(judged)) {
                    if (answer.getGradedBy() == GradedBy.LLM && !answer.isDontKnow() && answer.getAnswer() != null
                            && answer.getQuestion() != null && byId.containsKey(answer.getQuestion().getId())) {
                        written.add(answer);
                    }
                }
                written.sort(Comparator.comparingInt(answer -> byId.get(answer.getQuestion().getId()).getOrdinal()));
            }
        }
        if (!written.isEmpty()) {
            text.append("\n\n").append(String.format(loc.getValue(LL_L.MSG_GUIDED_WRITTEN_ANSWERS), written.size()));
        }
        say(text.toString());
        if (written.isEmpty()) {
            main(loc.getValue(LL_L.LABEL_CONTINUE_TEST), this::advance);
        } else {
            main(loc.getValue(LL_L.LABEL_CONTINUE_TEST), () -> showWrittenAnswer(lessonTest, byId, written, 0));
        }
    }

    /** One answer the model judged; Continue goes to the next one, after the last on to the next step. */
    private void showWrittenAnswer(Test lessonTest, Map<Long, TestQuestion> byId, List<TestQuestionResult> written,
                                   int index) {
        clearScreen();
        showProgress(1);
        TestQuestionResult answer = written.get(index);
        TestQuestion question = byId.get(answer.getQuestion().getId());
        TestVerdict verdict = answer.getVerdict() == null ? TestVerdict.WRONG : answer.getVerdict();
        TestQuestionFactory factory = questionFactories.getFactory(question);
        TestQuestionHandler<?> handler = factory == null ? null : factory.createHandler(lessonTest, question);

        if (handler != null) {
            Component view = handler.render();
            handler.setAnswer(answer.getAnswer());
            view.getElement().setEnabled(false);
            stage.add(view);
        }
        StringBuilder text = new StringBuilder("**")
                .append(String.format(loc.getValue(LL_L.MSG_QUESTION_OF), index + 1, written.size()))
                .append(" · ").append(loc.getValue(verdict.getLabel())).append("**");
        String yours = handler == null ? answer.getAnswer() : handler.describeAnswer(answer.getAnswer());
        text.append("\n\n**").append(loc.getValue(LL_L.LABEL_YOUR_ANSWER)).append(":** ")
                .append(StringUtils.defaultString(yours));
        String correct = handler == null ? null : handler.getCorrectAnswerText();
        if (verdict != TestVerdict.CORRECT && StringUtils.isNotBlank(correct)) {
            text.append("\n\n**").append(loc.getValue(LL_L.LABEL_CORRECT_ANSWER)).append(":** ").append(correct);
        }
        say(text.toString());
        showFeedback(verdict == TestVerdict.PARTIAL ? null : verdict == TestVerdict.CORRECT,
                StringUtils.isNotBlank(answer.getFeedback()) ? answer.getFeedback()
                        : loc.getValue(verdict.getLabel()));
        tutor.react(verdict == TestVerdict.CORRECT ? LingoAvatar.Reaction.CORRECT : LingoAvatar.Reaction.WRONG);
        if (index < written.size() - 1) {
            main(loc.getValue(LL_L.LABEL_CONTINUE_TEST), () -> showWrittenAnswer(lessonTest, byId, written, index + 1));
        } else {
            main(loc.getValue(LL_L.LABEL_CONTINUE_TEST), this::advance);
        }
    }

    // --- after the lesson ---

    private void showReview(TopicStep step) throws Exception {
        Lesson lesson = lessons.get(step.lesson());
        List<SrsReview> cards = topicService.reviewCards(lesson, new Date());
        if (cards.isEmpty()) {
            say(loc.getValue(LL_L.MSG_TOPIC_NOTHING_DUE));
            main(loc.getValue(LL_L.LABEL_CONTINUE_TEST), this::advance);
            return;
        }
        say(String.format(loc.getValue(LL_L.MSG_TOPIC_REVIEW), cards.size()));
        main(loc.getValue(LL_L.LABEL_TOPIC_REVIEW), () -> openReview(lesson, cards));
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

    private void showTranslate(TopicStep step) throws Exception {
        Translation translation = translationOf(lessons.get(step.lesson()));
        if (translation == null) {
            say(loc.getValue(LL_L.MSG_TOPIC_TRANSLATION_GONE));
            main(loc.getValue(LL_L.LABEL_CONTINUE_TEST), this::advance);
            return;
        }
        if (!translation.isGraded()) {
            say(String.format(loc.getValue(LL_L.MSG_TOPIC_TRANSLATE), translation.getSentences().size()));
            main(loc.getValue(LL_L.LABEL_TOPIC_TRANSLATE), () -> openTranslation(translation));
            return;
        }
        say(String.format(loc.getValue(LL_L.MSG_POINTS), translation.getScore(), translation.getMaxScore()));
        if (StringUtils.isNotBlank(translation.getSummary())) {
            Span summary = new Span(translation.getSummary());
            summary.addClassName(CssStyles.WHITE_SPACE_NORMAL);
            stage.add(summary);
        }
        second(loc.getValue(L.LABEL_OPEN), () -> openTranslation(translation));
        main(loc.getValue(LL_L.LABEL_CONTINUE_TEST), this::advance);
    }

    private Translation translationOf(Lesson lesson) throws Exception {
        String uuid = lesson.getTopicTranslation();
        Translation translation = uuid == null ? null : translationService.findForUser(uuid);
        return translation == null || translation.isDeleted() ? null : translation;
    }

    private TranslationDialog openTranslation(Translation translation) {
        try {
            Translation loaded = translationService.find(translation.getId());
            TranslationDialog dialog = new TranslationDialog(loaded, this::refreshAndShow);
            dialog.create();
            dialog.open();
            return dialog;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return null;
        }
    }

    // --- waiting, done ---

    private void showWaiting(TopicStep step) {
        ComplexTopic.Part part = topic.getParts().get(step.lesson());
        StringBuilder text = new StringBuilder(String.format(loc.getValue(LL_L.MSG_TOPIC_LESSON_NOT_WRITTEN),
                step.lesson() + 1, part.title()));
        if (StringUtils.isNotBlank(topic.getError())) {
            text.append("\n\n").append(String.format(loc.getValue(LL_L.MSG_TOPIC_LESSON_FAILED), topic.getError()));
        }
        say(text.toString());
        main(loc.getValue(LL_L.LABEL_WRITE_NOW), () -> writing.start(
                String.format(loc.getValue(LL_L.MSG_WRITING_TOPIC_LESSON), step.lesson() + 1, topic.getParts().size()),
                (ai, callback) -> topicGenerationService.writeNext(topic, ai, defaultWords, callback),
                written -> {
                    onChanged.run();
                    refreshAndShow();
                }));
    }

    /**
     * The end of the topic: the lessons with their scores on the stage; she says the report bubble by bubble (the
     * summary, what went well, what to work on, what to repeat, the next topic), the last with <i>Plan this topic</i>
     * and <i>Write it again</i>. Without a report she offers to write it.
     */
    private void showDone() throws Exception {
        showProgress(1);
        tutor.react(LingoAvatar.Reaction.CELEBRATE);
        for (int i = 0; i < lessons.size(); i++) {
            Lesson lesson = lessons.get(i);
            TestResult judged = judgedResult(lesson);
            String score = judged == null || judged.getScore() == null ? ""
                    : " · " + String.format(loc.getValue(LL_L.MSG_POINTS), judged.getScore(), judged.getMaxScore());
            Div line = new Div((i + 1) + ". " + StringUtils.defaultString(lesson.getTitle()) + score);
            line.addClassName(CssStyles.WHITE_SPACE_NORMAL);
            stage.add(line);
        }
        ComplexTopic.Report report = topic.getReport();
        String finished = "**" + loc.getValue(LL_L.MSG_TOPIC_FINISHED) + "**";
        if (report == null) {
            say(finished + "\n\n" + loc.getValue(LL_L.MSG_TOPIC_NO_REPORT));
            main(loc.getValue(LL_L.LABEL_WRITE_REPORT), this::writeReport);
            second(loc.getValue(L.LABEL_CLOSE), this::close);
            return;
        }
        bubbles = reportBubbles(finished, report);
        bubbleIndex = 0;
        showReportBubble(report);
    }

    /** The bubbles of a report: the summary, then each part that has something in it. */
    private List<String> reportBubbles(String finished, ComplexTopic.Report report) {
        List<String> parts = new ArrayList<>();
        parts.add(finished + (StringUtils.isBlank(report.summary()) ? "" : "\n\n" + report.summary()));
        addList(parts, LL_L.LABEL_TOPIC_STRENGTHS, report.strengths());
        addList(parts, LL_L.LABEL_TOPIC_WEAKNESSES, report.weaknesses());
        if (!report.repeat().isEmpty()) {
            parts.add("**" + loc.getValue(LL_L.LABEL_TOPIC_REPEAT) + ":** " + String.join(", ", report.repeat()));
        }
        if (StringUtils.isNotBlank(report.nextTopic())) {
            parts.add("**" + loc.getValue(LL_L.LABEL_NEXT) + ":** " + report.nextTopic());
        }
        return parts;
    }

    private void addList(List<String> parts, LL_L title, List<String> points) {
        if (points.isEmpty()) {
            return;
        }
        StringBuilder text = new StringBuilder("**").append(loc.getValue(title)).append("**\n");
        for (String point : points) {
            text.append("\n- ").append(point);
        }
        parts.add(text.toString());
    }

    private void showReportBubble(ComplexTopic.Report report) {
        say(bubbles.get(bubbleIndex));
        if (bubbleIndex < bubbles.size() - 1) {
            main(loc.getValue(LL_L.LABEL_CONTINUE_TEST), () -> {
                bubbleIndex++;
                showReportBubble(report);
            });
            secondButton.setVisible(false);
            return;
        }
        if (onPlanNext != null && StringUtils.isNotBlank(report.nextTopic())) {
            main(loc.getValue(LL_L.LABEL_PLAN_THIS_TOPIC), () -> {
                close();
                onPlanNext.accept(report.nextTopic());
            });
        } else {
            main(loc.getValue(L.LABEL_CLOSE), this::close);
        }
        second(loc.getValue(LL_L.LABEL_WRITE_REPORT_AGAIN), this::writeReport);
    }

    /** Has the model for grading write the report, then shows the end again. */
    private void writeReport() {
        writing.start(ModelTask.GRADING, LL_L.LABEL_WRITING_REPORT, loc.getValue(LL_L.MSG_WRITING_REPORT),
                (ai, callback) -> topicReportService.report(topic, ai, callback),
                written -> {
                    onChanged.run();
                    refreshAndShow();
                });
    }

    // --- moving on ---

    /** The learner did the step shown: the next one. */
    private void advance() {
        try {
            topic = topicService.advance(topic, shown + 1);
            reload();
            showStep();
            onChanged.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void refreshAndShow() {
        try {
            reload();
            showStep();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private TestResult latestResult(Lesson lesson) throws Exception {
        Test lessonTest = lessonService.findTest(lesson);
        if (lessonTest == null) {
            return null;
        }
        List<TestResult> results = testResultService.findByTest(lessonTest);
        return results.isEmpty() ? null : results.getLast();
    }

    private TestResult judgedResult(Lesson lesson) throws Exception {
        Test lessonTest = lessonService.findTest(lesson);
        if (lessonTest == null) {
            return null;
        }
        List<TestResult> judged = testResultService.findByTest(lessonTest).stream()
                .filter(result -> result.getScore() != null).toList();
        return judged.isEmpty() ? null : judged.getLast();
    }

    // --- for the tests ---

    /** Only for the tests: the step shown. */
    TopicStep stepForTest() {
        return steps.get(shown);
    }

    /** Only for the tests: what the tutor says. */
    String bubbleText() {
        return bubble.getElement().getTextRecursively() + bubble.getChildren()
                .filter(Markdown.class::isInstance).map(child -> ((Markdown) child).getContent())
                .reduce("", String::concat);
    }

    /** Only for the tests: the feedback of the checked answer, empty when none is shown. */
    String feedbackText() {
        if (!feedback.isVisible()) {
            return "";
        }
        return feedback.getChildren().filter(Markdown.class::isInstance)
                .map(child -> ((Markdown) child).getContent()).reduce("", String::concat);
    }

    /** Only for the tests: the text of the stage. */
    String stageText() {
        return stage.getElement().getTextRecursively();
    }

    /** Only for the tests: the label of the main button. */
    String mainLabel() {
        return mainButton.getText();
    }

    /** Only for the tests: clicks the main button. */
    void clickMain() {
        if (mainButton.isEnabled()) {
            mainAction.run();
        }
    }

    /** Only for the tests: clicks the second button (I don't know, Open, Stop...). */
    void clickSecond() {
        if (secondButton.isVisible()) {
            secondAction.run();
        }
    }

    /** Only for the tests: answers the question shown as the handler stores answers. */
    void answerForTest(String answer) {
        handlers.get(questionIndex).setAnswer(answer);
    }

    /** Only for the tests: the handler of the question shown. */
    TestQuestionHandler<?> handlerForTest() {
        return handlers.get(questionIndex);
    }

    /** Only for the tests: the progress bar's value. */
    double progressForTest() {
        return progress.getValue();
    }
}
