package com.github.enerccio.lingollm.ui.dialogs;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.model.TranslationHelp;
import com.github.enerccio.lingollm.domain.model.TranslationSentence;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.TranslationExerciseService;
import com.github.enerccio.lingollm.domain.service.TranslationExerciseService.TranslationCallback;
import com.github.enerccio.lingollm.domain.service.TranslationService;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.components.LanguageStringComponent;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Furigana;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.KanaInput;
import com.github.enerccio.lingollm.ui.workspace.ModelChooser;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.util.ArrayList;
import java.util.List;

/**
 * A translation exercise of the Translations tab. While it is not graded: one English sentence at a time with a field
 * for its translation, **Previous** and **Next** (each keeps the answers), **Save and close** to stop and come back
 * later (closing the dialog any other way keeps the answers too), and **Finish**, which has the model grade the
 * translations once all are written. It opens at the first sentence without an answer. A graded exercise shows the
 * score, the summary and every sentence with the learner's translation, the verdict, the correction and the
 * explanation.
 * <p>
 * **Help with the selection** has the model say how the part of the English sentence the learner selected is
 * translated. The help stays with the sentence, is listed under it and is told to the model that grades, so the grading
 * knows which parts the learner did not know.
 * <p>
 * A graded sentence has **Ask about it**, a temporary chat with the model about it ({@link TranslationChatDialog}).
 */
@Configurable
public class TranslationDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(TranslationDialog.class);

    @Autowired
    private Localization loc;

    @Autowired
    private TranslationService translationService;

    @Autowired
    private TranslationExerciseService exerciseService;

    @Autowired
    private LanguageService languageService;

    private final Runnable onChanged;
    private Translation translation;
    /** The profile of the exercise, loaded when first needed. */
    private Language profile;
    private final List<String> answers = new ArrayList<>();
    private int index;
    private boolean saved = true;

    private final VerticalLayout content = new VerticalLayout();
    private final Span position = new Span();
    private final Div sentence = new Div();
    private final TextArea answerField = new TextArea();
    private final Button previousButton = new Button();
    private final Button nextButton = new Button();
    private final Button helpButton = new Button();
    private final VerticalLayout helpBox = new VerticalLayout();
    private CancellationToken grading;
    private TestGenerationDialog gradingDialog;
    private CancellationToken helping;
    /** The model of the grading task the learner chose for the help and the questions, for the next requests. */
    private AI gradingModel;

    /**
     * @param onChanged run when the answers were saved, the exercise was graded or deleted
     */
    public TranslationDialog(Translation translation, Runnable onChanged) {
        this.translation = translation;
        this.onChanged = onChanged;
    }

    public void create() {
        setHeaderTitle(StringUtils.defaultString(translation.getTopic()));
        setWidth("760px");
        setResizable(true);
        content.setPadding(false);
        add(content);
        // closing with Esc or a click outside keeps the answers as well
        addDialogCloseActionListener(event -> saveAndClose());
        addOpenedChangeListener(event -> {
            if (!event.isOpened()) {
                stopHelping();
            }
        });
        show();
    }

    /** Shows the exercise as it is: the translating or the graded result. */
    private void show() {
        content.removeAll();
        getFooter().removeAll();
        if (translation.isGraded()) {
            showGraded();
        } else {
            showTranslating();
        }
    }

    private void showTranslating() {
        List<TranslationSentence> sentences = translation.getSentences();
        answers.clear();
        sentences.forEach(item -> answers.add(StringUtils.defaultString(item.answer())));
        index = 0;
        while (index < sentences.size() - 1 && sentences.get(index).isAnswered()) {
            index++;
        }

        position.addClassName(CssStyles.TEXT_SECONDARY);
        sentence.addClassNames(LingoLLMCssStyles.STUDY_FRONT, CssStyles.WHITE_SPACE_NORMAL);
        Language profile = profile();
        answerField.setLabel(loc.getValue(LL_L.LABEL_YOUR_ANSWER));
        answerField.setHelperText(profile == null || profile.getLanguage() == null ? null
                : String.format(loc.getValue(LL_L.MSG_TRANSLATE_INTO),
                loc.getValue(profile.getLanguage().getLabel())));
        answerField.addClassName(CssStyles.FULL_WIDTH);
        answerField.setMaxLength(2000);
        answerField.addValueChangeListener(event -> {
            if (event.isFromClient()) {
                answers.set(index, event.getValue());
                saved = false;
            }
        });
        KanaInput.apply(answerField, profile);

        previousButton.setText(loc.getValue(LL_L.LABEL_PREVIOUS));
        previousButton.setIcon(Solid.ARROW_LEFT.create());
        previousButton.addClassName(LingoLLMCssStyles.TEST_NAV_BUTTON);
        previousButton.addClickListener(event -> move(-1));
        nextButton.setText(loc.getValue(LL_L.LABEL_NEXT));
        nextButton.setIcon(Solid.ARROW_RIGHT.create());
        nextButton.setIconAfterText(true);
        nextButton.addClassName(LingoLLMCssStyles.TEST_NAV_BUTTON);
        nextButton.addClickListener(event -> move(1));
        HorizontalLayout navigation = new HorizontalLayout(previousButton, nextButton);
        navigation.addClassName(LingoLLMCssStyles.TEST_FOOTER);

        helpButton.setText(loc.getValue(LL_L.LABEL_ASK_HELP));
        helpButton.setIcon(Solid.LIGHTBULB.create());
        helpButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        helpButton.addClickListener(event -> askHelp());
        helpBox.setPadding(false);
        helpBox.setSpacing(false);
        helpBox.addClassName(CssStyles.FULL_WIDTH);

        content.add(position, sentence, helpButton, helpBox, answerField, navigation);

        Button deleteButton = new Button(loc.getValue(L.LABEL_DELETE), Solid.TRASH.create(), event -> delete());
        deleteButton.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_TERTIARY);
        Button saveButton = new Button(loc.getValue(LL_L.LABEL_SAVE_AND_CLOSE), Solid.FLOPPY_DISK.create(),
                event -> saveAndClose());
        Button finishButton = new Button(loc.getValue(LL_L.LABEL_FINISH), Solid.CHECK.create(), event -> finish());
        finishButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        getFooter().add(deleteButton, saveButton, finishButton);
        showSentence();
    }

    private void showSentence() {
        List<TranslationSentence> sentences = translation.getSentences();
        if (sentences.isEmpty()) {
            return;
        }
        position.setText(String.format(loc.getValue(LL_L.MSG_SENTENCE_OF), index + 1, sentences.size()));
        sentence.setText(sentences.get(index).sentence());
        answerField.setValue(answers.get(index));
        showHelps();
        previousButton.setEnabled(index > 0);
        nextButton.setEnabled(index < sentences.size() - 1);
        answerField.focus();
    }

    /** Lists the help asked for with the sentence shown. */
    private void showHelps() {
        helpBox.removeAll();
        List<TranslationSentence> sentences = translation.getSentences();
        if (index >= sentences.size() || !sentences.get(index).isHelped()) {
            return;
        }
        Span title = new Span(loc.getValue(LL_L.LABEL_HELP_ASKED));
        title.addClassName(CssStyles.TEXT_SEMIBOLD);
        helpBox.add(title);
        for (TranslationHelp help : sentences.get(index).helps()) {
            Div item = new Div();
            item.addClassNames(LingoLLMCssStyles.TEST_RESULT_EXPLANATION, CssStyles.FULL_WIDTH);
            Span part = new Span(describe(help));
            part.addClassName(CssStyles.TEXT_SEMIBOLD);
            item.add(part, written(help.translation()));
            if (StringUtils.isNotBlank(help.note())) {
                item.add(written(help.note()));
            }
            helpBox.add(item);
        }
        Span noted = new Span(loc.getValue(LL_L.MSG_HELP_NOTED));
        noted.addClassName(CssStyles.TEXT_SECONDARY);
        helpBox.add(noted);
    }

    /** What the learner asked about: the part of the English sentence. */
    private static String describe(TranslationHelp help) {
        return "\"" + help.part() + "\" → ";
    }

    /**
     * A text the model wrote in the language of the profile (or a note quoting it): Japanese has its readings in
     * brackets, which are drawn as furigana, covered over the kanji the learner has burned (a click shows them).
     */
    private Component written(String text) {
        Language profile = profile();
        if (profile == null || profile.getLanguage() != Languages.JAPANESE) {
            Span plain = new Span(StringUtils.defaultString(text));
            plain.addClassName(CssStyles.WHITE_SPACE_NORMAL);
            return plain;
        }
        LanguageStringComponent furigana = new LanguageStringComponent(Furigana.fromBrackets(text));
        furigana.addClassName(CssStyles.WHITE_SPACE_NORMAL);
        return furigana;
    }

    /** Asks the model how the selected part of the sentence is translated. */
    private void askHelp() {
        if (helping != null || grading != null || translation.isGraded()) {
            return;
        }
        JavascriptLibrary.getSelectionContext(sentence.getElement(), 0).then(String.class, this::help);
    }

    /** @param selection what the browser says is selected in the sentence: JSON with the text, or an empty text */
    private void help(String selection) {
        String part = selectedText(selection);
        if (part.isEmpty()) {
            Notification.warning(loc.getValue(LL_L.MSG_SELECT_FOR_HELP));
            return;
        }
        if (helping != null || grading != null) {
            return;
        }
        try {
            if (gradingModel != null) {
                startHelp(gradingModel, part);
            } else {
                new ModelChooser().choose(ModelTask.GRADING, loc.getValue(LL_L.LABEL_ASK_HELP),
                        LL_L.MSG_TRANSLATION_NO_MODEL, ai -> {
                            gradingModel = ai;
                            startHelp(ai, part);
                        });
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The selected text of what {@code JavascriptLibrary.getSelectionContext} found, without the surplus spaces. */
    static String selectedText(String selection) {
        if (StringUtils.isBlank(selection)) {
            return "";
        }
        try {
            JsonElement text = JsonParser.parseString(selection).getAsJsonObject().get("text");
            return text == null ? "" : StringUtils.left(StringUtils.normalizeSpace(text.getAsString()),
                    TranslationExerciseService.MAX_HELP_PART);
        } catch (RuntimeException e) {
            return "";
        }
    }

    private void startHelp(AI ai, String part) {
        UI ui = UI.getCurrent();
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        helpButton.setEnabled(false);
        helpButton.setText(String.format(loc.getValue(LL_L.MSG_ASKING_HELP), part));
        try {
            helping = new CancellationToken();
            CancellationToken token = exerciseService.help(translation, index, part, ai, new TranslationCallback() {
                @Override
                public void onDone(Translation helped) {
                    access(ui, attributes, () -> {
                        if (helping == null) {
                            return;
                        }
                        helpEnded();
                        translation = helped;
                        onChanged.run();
                        showHelps();
                    });
                }

                @Override
                public void onError(Throwable error) {
                    access(ui, attributes, () -> {
                        if (helping == null) {
                            return;
                        }
                        helpEnded();
                        Notification.error(String.format(loc.getValue(LL_L.MSG_HELP_NOT_WRITTEN),
                                InferenceErrors.messageOf(loc, error)), Notification.DURATION_INFINITE);
                    });
                }

                @Override
                public void onCancel() {
                    access(ui, attributes, () -> helpEnded());
                }
            });
            if (helping != null) {
                helping = token;
            }
        } catch (Exception e) {
            helpEnded();
            UIUtils.internalServerError(loc, e);
        }
    }

    private void helpEnded() {
        helping = null;
        helpButton.setEnabled(true);
        helpButton.setText(loc.getValue(LL_L.LABEL_ASK_HELP));
    }

    /** Stops the request for help that is running, e.g. when the dialog is closed. */
    private void stopHelping() {
        CancellationToken token = helping;
        helping = null;
        if (token != null && !token.isCancelled()) {
            token.cancel();
        }
    }

    /** Goes to the previous or the next sentence; the answers are saved on the way. */
    public void move(int step) {
        int target = index + step;
        if (target < 0 || target >= answers.size()) {
            return;
        }
        if (!save()) {
            return;
        }
        index = target;
        showSentence();
    }

    /** Keeps the answers; false when that failed (the failure is shown). */
    private boolean save() {
        if (saved || translation.isGraded()) {
            return true;
        }
        try {
            translation = translationService.saveAnswers(translation, answers);
            saved = true;
            onChanged.run();
            return true;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return false;
        }
    }

    /** Keeps the answers and closes, to go on later. */
    public void saveAndClose() {
        if (grading != null) {
            return;
        }
        if (save()) {
            close();
        }
    }

    /** Has the model grade the translations, when all are written. */
    void finish() {
        if (!save() || grading != null) {
            return;
        }
        long left = answers.stream().filter(StringUtils::isBlank).count();
        if (left > 0) {
            Notification.warning(String.format(loc.getValue(LL_L.MSG_TRANSLATE_EVERY_SENTENCE), left));
            for (int i = 0; i < answers.size(); i++) {
                if (StringUtils.isBlank(answers.get(i))) {
                    index = i;
                    showSentence();
                    break;
                }
            }
            return;
        }
        try {
            new ModelChooser().choose(ModelTask.GRADING, loc.getValue(LL_L.LABEL_JUDGING_ANSWERS),
                    LL_L.MSG_TRANSLATION_NO_MODEL, this::startGrading);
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
            CancellationToken token = exerciseService.grade(translation, ai, new TranslationCallback() {
                @Override
                public void onDone(Translation graded) {
                    access(ui, attributes, () -> {
                        if (grading == null) {
                            return;
                        }
                        stopGrading();
                        translation = graded;
                        onChanged.run();
                        show();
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
        }
        if (token != null && !token.isCancelled()) {
            token.cancel();
        }
    }

    private void showGraded() {
        Span score = new Span(String.format(loc.getValue(LL_L.MSG_LESSON_SCORE), translation.getScore(),
                translation.getMaxScore()));
        score.addClassName(CssStyles.TEXT_SEMIBOLD);
        content.add(score);
        if (StringUtils.isNotBlank(translation.getSummary())) {
            Div summary = new Div(translation.getSummary());
            summary.addClassNames(LingoLLMCssStyles.TEST_RESULT_EXPLANATION, CssStyles.FULL_WIDTH);
            content.add(summary);
        }
        List<TranslationSentence> sentences = translation.getSentences();
        for (int i = 0; i < sentences.size(); i++) {
            content.add(item(i + 1, sentences.get(i)));
        }
        Button deleteButton = new Button(loc.getValue(L.LABEL_DELETE), Solid.TRASH.create(), event -> delete());
        deleteButton.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_TERTIARY);
        Button closeButton = new Button(loc.getValue(L.LABEL_CLOSE), event -> close());
        closeButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        getFooter().add(deleteButton, closeButton);
    }

    /** One graded sentence: the verdict, the English, the learner's translation, the correction, the explanation. */
    private Div item(int number, TranslationSentence graded) {
        TestVerdict verdict = graded.verdict() == null ? TestVerdict.WRONG : graded.verdict();
        Div item = new Div();
        item.addClassName(LingoLLMCssStyles.TEST_RESULT_ITEM);
        Span title = new Span(number + ". " + loc.getValue(verdict.getLabel()));
        title.addClassName(CssStyles.TEXT_SEMIBOLD);
        if (verdict == TestVerdict.CORRECT) {
            title.addClassName(CssStyles.TEXT_SUCCESS);
        } else if (verdict == TestVerdict.WRONG) {
            title.addClassName(CssStyles.TEXT_ERROR);
        }
        Div english = new Div(graded.sentence());
        english.addClassName(CssStyles.WHITE_SPACE_NORMAL);
        Button askButton = new Button(loc.getValue(LL_L.LABEL_ASK_ABOUT_IT), Solid.COMMENTS.create(),
                event -> askAbout(number - 1));
        askButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        HorizontalLayout heading = new HorizontalLayout(title, askButton);
        heading.setWidthFull();
        heading.setJustifyContentMode(FlexComponent.JustifyContentMode.BETWEEN);
        heading.setAlignItems(FlexComponent.Alignment.CENTER);
        item.add(heading, english);
        item.add(line(LL_L.LABEL_YOUR_ANSWER, StringUtils.defaultString(graded.answer())));
        if (graded.isHelped()) {
            Div helped = line(LL_L.LABEL_HELP_ASKED, "");
            for (int i = 0; i < graded.helps().size(); i++) {
                TranslationHelp help = graded.helps().get(i);
                helped.add(new Span((i > 0 ? "; " : "") + describe(help)), written(help.translation()));
            }
            item.add(helped);
        }
        if (StringUtils.isNotBlank(graded.correction())) {
            item.add(line(LL_L.LABEL_CORRECTION, written(graded.correction())));
        }
        if (StringUtils.isNotBlank(graded.sample())) {
            item.add(line(LL_L.LABEL_GOOD_TRANSLATION, written(graded.sample())));
        }
        if (StringUtils.isNotBlank(graded.explanation())) {
            Div explanation = new Div(written(graded.explanation()));
            explanation.addClassName(LingoLLMCssStyles.TEST_RESULT_EXPLANATION);
            item.add(explanation);
        }
        return item;
    }

    private Div line(LL_L label, String text) {
        return line(label, new Span(text));
    }

    private Div line(LL_L label, Component text) {
        Span name = new Span(loc.getValue(label) + ": ");
        name.addClassName(CssStyles.TEXT_SEMIBOLD);
        Div line = new Div(name, text);
        line.addClassName(CssStyles.WHITE_SPACE_NORMAL);
        return line;
    }

    private Language profile() {
        if (profile == null) {
            try {
                profile = translation.getLanguage() == null ? null
                        : languageService.find(translation.getLanguage().getId());
            } catch (Exception e) {
                log.warn("The profile of the translation exercise could not be loaded", e);
            }
        }
        return profile;
    }

    private void delete() {
        ConfirmDialog.show(String.format(loc.getValue(LL_L.MSG_CONFIRM_DELETE_TRANSLATION),
                StringUtils.defaultString(translation.getTopic())), () -> {
            try {
                translationService.delete(translation, false);
                saved = true;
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
            log.warn("The UI is gone, the graded translations are not shown");
        }
    }

    /** Only for the tests: the exercise as the dialog has it now. */
    public Translation translation() {
        return translation;
    }

    /** Only for the tests: the number of the sentence shown (from 0). */
    public int index() {
        return index;
    }

    /** Opens a temporary chat with the model about the sentence (the number from 0). */
    private void askAbout(int number) {
        try {
            if (gradingModel != null) {
                openChat(number, gradingModel);
            } else {
                new ModelChooser().choose(ModelTask.GRADING, loc.getValue(LL_L.LABEL_ASK_ABOUT_IT),
                        LL_L.MSG_TRANSLATION_NO_MODEL, ai -> {
                            gradingModel = ai;
                            openChat(number, ai);
                        });
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void openChat(int number, AI ai) {
        TranslationChatDialog chat = new TranslationChatDialog(translation, number, ai);
        chat.create();
        chat.open();
    }

    /** Only for the tests: asks for help with the part of the sentence, as if the learner had selected it. */
    public void askHelp(String part, AI ai) {
        gradingModel = ai;
        startHelp(ai, part);
    }

    /** Only for the tests: types an answer to the sentence shown, as the learner would. */
    public void type(String answer) {
        answers.set(index, answer);
        answerField.setValue(answer);
        saved = false;
    }
}
