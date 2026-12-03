package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.KanaInput;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.KanjiGlyph;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.RomajiKana;
import java.util.Random;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.github.enerccio.lingollm.domain.model.GrammarSentence;
import com.github.enerccio.lingollm.domain.model.GrammarSentence.NearMiss;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.StudyGrade;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.dto.StudySession;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.components.GrammarSentenceView;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.KeyModifier;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.popover.Popover;
import com.vaadin.flow.component.popover.PopoverPosition;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Furigana;
import com.vaadin.flow.component.markdown.Markdown;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * A study session of the Study tab, as Anki does it: a card shows its question (the writing; the reading and meaning
 * for a card the reverse way; the pattern of a grammar point), **Show answer** (space) shows the rest, and the learner
 * grades it **Fail**, **Hard**, **Normal** or **Easy** (keys 1-4, {@link StudyGrade}), which moves its SRS level of that
 * way at once. With repeating failed cards on, a failed card comes again later in the session until it passes; those
 * answers move nothing ({@link StudySession}). **Undo** (Ctrl+Z) takes the answers back, the newest first, and puts
 * the levels back. The dialog ends with how many cards were studied and failed.
 * <p>
 * A grammar point with marked example sentences ({@code Grammar.getSentences()}) is reviewed as Bunpro does it: one of
 * its sentences at random with the grammar blanked, its translation and the meaning of the point; the learner types the
 * missing part (Enter checks it, {@link GrammarSentence#matches}). A wrong answer can be typed once more (a typo is
 * forgiven); the second wrong one fails. In a Japanese profile the field has kana input ({@link KanaInput}). Then the answer is shown and **Next** (Enter) grades the card Normal or Fail.
 */
@Configurable
public class StudyDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private StudyService studyService;

    @Autowired
    private LanguageService languageService;


    private final Language language;
    // whether the on readings of kanji are shown in hiragana (the setting of the profile)
    private boolean onHiragana;
    private final String title;
    private final StudySession session;
    private final Runnable onClose;

    private final Span leftText = new Span();
    private final Span lastText = new Span();
    private final Div card = new Div();
    private final Button showButton = new Button();
    private final Div grades = new Div();
    private final Map<StudyGrade, Button> gradeButtons = new EnumMap<>(StudyGrade.class);
    private final Button closeButton = new Button();
    private final Button undoButton = new Button();
    private boolean answerShown;
    /** The popover with the article of the grammar point shown last, for the tests. */
    private Popover definition;
    private boolean changed;
    // a practice session (the random test): the answers move no level, the failed cards go to onFinished at the end
    private Consumer<List<SrsReview>> onFinished;
    private final Button failedButton = new Button();
    // the typed review of a grammar point: its sentence, the answer field, how often it was tried, the grade it got
    private Random random = new Random();
    private GrammarSentence sentence;
    private final TextField typedField = new TextField();
    private final Button checkButton = new Button();
    private final Button nextButton = new Button();
    private final Span typedMessage = new Span();
    // the last wrong answer typed, null before any; whether the card had a wrong one
    private String lastWrong;
    private boolean wasWrong;
    // the sentence of a typed grammar review, filled with a checked answer
    private final Div question = new Div();
    // the hints of a typed grammar review under the sentence, how many are shown (Space in the empty field, Hint)
    private final Div hintArea = new Div();
    private final Button hintButton = new Button();
    private int hintLevel = DEFAULT_HINT_LEVEL;
    private StudyGrade typedGrade;

    /**
     * @param onClose called when the dialog closes (the levels may have changed)
     */
    /**
     * The hints of a grammar review, one more for each level: 1 the English words of the blank, 2 the whole
     * translation, 3 also the clue of the grammar point (its meaning when it has none); 0 none.
     */
    static final int HINT_LEVELS = 4;

    /** The hint level a grammar review starts at: the translation. */
    static final int DEFAULT_HINT_LEVEL = 2;

    public StudyDialog(Language language, String title, StudySession session, Runnable onClose) {
        this.language = language;
        this.title = title;
        this.session = session;
        this.onClose = onClose;
    }

    /**
     * Makes this a practice session, as the random test of the Writing tab is: no answer moves a level, and when the
     * last card is answered {@code onFinished} gets the cards whose first answer was fail (also **Failed cards**, the
     * button of the end).
     */
    public void setPractice(Consumer<List<SrsReview>> onFinished) {
        this.onFinished = onFinished;
    }

    public void create() {
        setHeaderTitle(title);
        setWidth("640px");
        setMaxWidth("100%");
        addOpenedChangeListener(event -> {
            if (!event.isOpened()) {
                onClose.run();
            }
        });

        card.addClassName(LingoLLMCssStyles.STUDY_CARD);
        leftText.addClassName(CssStyles.TEXT_SECONDARY);
        lastText.addClassName(CssStyles.TEXT_SECONDARY);

        showButton.setText(loc.getValue(LL_L.LABEL_SHOW_ANSWER));
        showButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        showButton.addClickListener(event -> showAnswer());
        showButton.addClickShortcut(Key.SPACE);

        grades.addClassName(LingoLLMCssStyles.STUDY_GRADES);
        Key[] keys = {Key.DIGIT_1, Key.DIGIT_2, Key.DIGIT_3, Key.DIGIT_4};
        for (StudyGrade grade : StudyGrade.values()) {
            Button button = new Button(loc.getValue(grade.getLabel()) + " (" + (grade.ordinal() + 1) + ")",
                    event -> answer(grade));
            button.addThemeVariants(switch (grade) {
                case FAIL -> ButtonVariant.LUMO_ERROR;
                case HARD -> ButtonVariant.LUMO_CONTRAST;
                case NORMAL -> ButtonVariant.LUMO_PRIMARY;
                case EASY -> ButtonVariant.LUMO_SUCCESS;
            });
            button.addClickShortcut(keys[grade.ordinal()]);
            gradeButtons.put(grade, button);
            grades.add(button);
        }

        try {
            Language profile = language == null || language.getId() == null ? null
                    : languageService.find(language.getId());
            KanaInput.apply(typedField, profile);
            onHiragana = profile != null && profile.isOnyomiInHiragana();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        typedField.setPlaceholder(loc.getValue(LL_L.MSG_STUDY_TYPE_GRAMMAR));
        typedField.setWidthFull();
        typedField.addKeyDownListener(Key.ENTER, event -> check());
        // Space in the empty field shows the next hint instead of typing a space
        typedField.getElement().addEventListener("keydown", event -> nextHint())
                .setFilter("event.key === ' ' && !event.target.value")
                .preventDefault();
        hintButton.setIcon(Solid.LIGHTBULB.create());
        hintButton.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        hintButton.addClickListener(event -> nextHint());
        checkButton.setText(loc.getValue(LL_L.LABEL_CHECK));
        checkButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        checkButton.addClickListener(event -> check());
        nextButton.setText(loc.getValue(LL_L.LABEL_NEXT));
        nextButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        nextButton.addClickListener(event -> next());
        nextButton.addClickShortcut(Key.ENTER);
        HorizontalLayout typed = new HorizontalLayout(hintButton, typedField, checkButton);
        typed.setWidthFull();
        typed.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        VerticalLayout layout = new VerticalLayout(leftText, card, typed, typedMessage, showButton, nextButton, grades,
                lastText);
        layout.setPadding(false);
        layout.setAlignItems(VerticalLayout.Alignment.CENTER);
        add(layout);

        undoButton.setText(loc.getValue(LL_L.LABEL_UNDO));
        undoButton.setIcon(Solid.ROTATE_LEFT.create());
        undoButton.setTooltipText("Ctrl+Z");
        undoButton.addClickListener(event -> undo());
        undoButton.addClickShortcut(Key.KEY_Z, KeyModifier.CONTROL);
        closeButton.setText(loc.getValue(L.LABEL_CLOSE));
        closeButton.addClickListener(event -> close());
        failedButton.setText(loc.getValue(LL_L.LABEL_FAILED_CARDS));
        failedButton.addClickListener(event -> onFinished.accept(session.failedCards()));
        failedButton.setVisible(false);
        getFooter().add(undoButton, failedButton, closeButton);
        showCard();
    }

    /** Shows the question of the current card, or the end of the session. */
    private void showCard() {
        card.removeAll();
        answerShown = false;
        sentence = null;
        lastWrong = null;
        wasWrong = false;
        gradeButtons.values().forEach(button -> button.setVisible(true));
        typedGrade = null;
        typedMessage.setText("");
        typedMessage.removeClassNames(CssStyles.TEXT_DANGER, CssStyles.TEXT_SUCCESS);
        setTyped(false);
        nextButton.setVisible(false);
        undoButton.setEnabled(session.canUndo());
        SrsReview current = session.current();
        closeButton.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
        failedButton.setVisible(false);
        if (current == null) {
            leftText.setText("");
            card.add(new Span(String.format(loc.getValue(LL_L.MSG_STUDY_DONE), session.getStudied(),
                    session.getFailed())));
            showButton.setVisible(false);
            grades.setVisible(false);
            if (onFinished != null && session.getFailed() > 0) {
                failedButton.setVisible(true);
                failedButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            } else {
                closeButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            }
            return;
        }
        leftText.setText(String.format(loc.getValue(LL_L.MSG_STUDY_LEFT), session.remaining()));
        Span kind = new Span(kind(current));
        kind.addClassName(CssStyles.TEXT_SECONDARY);
        card.add(kind);
        if (current.item() instanceof Grammar grammar && !grammar.getSentences().isEmpty()) {
            showSentence(grammar);
            return;
        }
        for (String line : front(current, onHiragana)) {
            Span text = new Span(line);
            text.addClassName(card.getComponentCount() == 1 ? LingoLLMCssStyles.STUDY_FRONT : LingoLLMCssStyles.DECK_CARD_TEXT);
            card.add(text);
        }
        Span prompt = new Span(loc.getValue(prompt(current)));
        prompt.addClassName(CssStyles.TEXT_SECONDARY);
        card.add(prompt);
        if (session.isRepeat()) {
            Span again = new Span(loc.getValue(LL_L.MSG_STUDY_AGAIN));
            again.addClassName(CssStyles.TEXT_DANGER);
            card.add(again);
        }
        showButton.setVisible(true);
        grades.setVisible(false);
    }

    /** Shows the answer and the grades (also the button and the space key). */
    public void showAnswer() {
        SrsReview current = session.current();
        // a typed grammar review shows its answer when it is checked
        if (current == null || answerShown || sentence != null) {
            return;
        }
        answerShown = true;
        Div back = new Div();
        back.addClassName(LingoLLMCssStyles.STUDY_BACK);
        List<String> lines = back(current, onHiragana);
        for (int i = 0; i < lines.size(); i++) {
            Span text = new Span(lines.get(i));
            if (i == 0) {
                text.addClassName(LingoLLMCssStyles.DECK_CARD_TEXT);
            }
            back.add(text);
        }
        if (current.item() instanceof Grammar grammar && StringUtils.isNotBlank(grammar.getExplanation())) {
            back.add(definition(grammar));
        }
        card.add(back);
        showButton.setVisible(false);
        grades.setVisible(true);
    }

    /**
     * The article of a grammar point behind a **Definition** button: a popover opened by a click, so the answer stays
     * short.
     */
    private Component definition(Grammar grammar) {
        Button button = new Button(loc.getValue(LL_L.LABEL_DEFINITION), Solid.BOOK_OPEN.create());
        button.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        Popover popover = new Popover();
        popover.setTarget(button);
        popover.setPosition(PopoverPosition.BOTTOM);
        popover.addClassName(LingoLLMCssStyles.GRAMMAR_DEFINITION_POPOVER);
        popover.add(new Markdown(Furigana.bracketsToRuby(grammar.getExplanation())));
        definition = popover;
        return new Div(button, popover);
    }

    /** The question of a typed grammar review: a sentence with the grammar blanked. */
    private void showSentence(Grammar grammar) {
        List<GrammarSentence> sentences = grammar.getSentences();
        sentence = sentences.get(random.nextInt(sentences.size()));
        question.removeAll();
        question.addClassNames(LingoLLMCssStyles.DECK_CARD_TEXT, CssStyles.WHITE_SPACE_NORMAL);
        question.add(GrammarSentenceView.question(sentence, null, null));
        card.add(question);
        hintArea.addClassName(CssStyles.WHITE_SPACE_NORMAL);
        card.add(hintArea);
        renderHints();
        if (sentence.parts().size() > 1) {
            Span parts = new Span(String.format(loc.getValue(LL_L.MSG_STUDY_TYPE_PARTS), sentence.parts().size()));
            parts.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.WHITE_SPACE_NORMAL);
            card.add(parts);
        }
        if (session.isRepeat()) {
            Span again = new Span(loc.getValue(LL_L.MSG_STUDY_AGAIN));
            again.addClassName(CssStyles.TEXT_DANGER);
            card.add(again);
        }
        showButton.setVisible(false);
        grades.setVisible(false);
        setTyped(true);
        typedField.clear();
        typedField.focus();
    }

    private void setTyped(boolean typed) {
        typedField.setVisible(typed);
        hintButton.setVisible(typed);
        checkButton.setVisible(typed);
        typedField.setEnabled(typed);
    }

    /**
     * Checks the typed answer of a grammar review (also Enter). Right shows the answer (graded Normal, Hard after a
     * wrong try). Wrong says so and keeps the answer to be corrected; the same wrong answer checked again (Enter twice)
     * fails the card and shows the answer.
     */
    public void check() {
        if (sentence == null || answerShown) {
            return;
        }
        String answer = typedField.getValue();
        if (StringUtils.isBlank(answer)) {
            return;
        }
        // romaji the browser didn't turn into kana (the script not loaded, a trailing n) are converted here
        // as the field is now: its button turns kana input off and on
        boolean kanaInput = KanaInput.isActive(typedField);
        String typed = kanaInput ? RomajiKana.toKana(answer, false) : answer;
        NearMiss nearMiss = sentence.nearMiss(answer) != null ? sentence.nearMiss(answer)
                : kanaInput ? sentence.nearMiss(typed) : null;
        typedMessage.removeClassNames(CssStyles.TEXT_DANGER, CssStyles.TEXT_SUCCESS, LingoLLMCssStyles.TEXT_WARNING);
        if (sentence.matches(answer) || kanaInput && sentence.matches(typed)) {
            typedGrade = wasWrong ? StudyGrade.HARD : StudyGrade.NORMAL;
            typedMessage.setText(loc.getValue(LL_L.ENUM_VERDICT_CORRECT));
            typedMessage.addClassName(CssStyles.TEXT_SUCCESS);
            fillQuestion(typed.trim(), CssStyles.TEXT_SUCCESS);
        } else if (nearMiss != null) {
            // good language, another grammar point: neither right nor wrong, the learner tries again
            typedMessage.setText(StringUtils.defaultIfBlank(nearMiss.nudge(), loc.getValue(LL_L.MSG_STUDY_NEAR_MISS)));
            typedMessage.addClassName(LingoLLMCssStyles.TEXT_WARNING);
            fillQuestion(typed.trim(), LingoLLMCssStyles.TEXT_WARNING);
            lastWrong = null;
            typedField.focus();
            return;
        } else if (!typed.trim().equals(lastWrong)) {
            lastWrong = typed.trim();
            wasWrong = true;
            typedMessage.setText(loc.getValue(LL_L.MSG_STUDY_WRONG_RETRY));
            typedMessage.addClassName(CssStyles.TEXT_DANGER);
            fillQuestion(typed.trim(), CssStyles.TEXT_DANGER);
            typedField.focus();
            return;
        } else {
            typedGrade = StudyGrade.FAIL;
            typedMessage.setText(loc.getValue(LL_L.ENUM_VERDICT_WRONG) + " · " + loc.getValue(LL_L.LABEL_YOUR_ANSWER)
                    + ": " + answer.trim());
            typedMessage.addClassName(CssStyles.TEXT_DANGER);
        }
        answerShown = true;
        typedField.setEnabled(false);
        checkButton.setVisible(false);
        Div back = new Div();
        back.addClassName(LingoLLMCssStyles.STUDY_BACK);
        Div full = GrammarSentenceView.sentence(sentence);
        full.addClassNames(LingoLLMCssStyles.DECK_CARD_TEXT, CssStyles.WHITE_SPACE_NORMAL);
        back.add(full);
        if (StringUtils.isNotBlank(sentence.reading())) {
            Span reading = new Span(sentence.reading());
            reading.addClassName(CssStyles.TEXT_SECONDARY);
            back.add(reading);
        }
        Grammar grammar = (Grammar) session.current().item();
        Span name = new Span(grammar.getName() + (reading(grammar, false) == null ? "" : " (" + reading(grammar, false) + ")"));
        name.addClassName(CssStyles.TEXT_SEMIBOLD);
        back.add(name);
        if (StringUtils.isNotBlank(grammar.getExplanation())) {
            back.add(definition(grammar));
        }
        card.add(back);
        if (typedGrade == StudyGrade.FAIL) {
            // a failed answer is graded Fail, nothing to choose
            nextButton.setVisible(true);
            nextButton.focus();
        } else {
            // a right answer: the learner chooses how well they knew it; the suggested grade has the focus (Enter)
            gradeButtons.get(StudyGrade.FAIL).setVisible(false);
            grades.setVisible(true);
            gradeButtons.get(typedGrade).focus();
        }
    }

    /** Shows the next hint level, after the last one none again (Space in the empty answer field, Hint). */
    public void nextHint() {
        if (sentence == null) {
            return;
        }
        hintLevel = (hintLevel + 1) % HINT_LEVELS;
        renderHints();
    }

    /** The hints of the current level under the sentence, and the level on the Hint button. */
    private void renderHints() {
        hintArea.removeAll();
        hintButton.setText(loc.getValue(LL_L.LABEL_HINT) + " " + "●".repeat(hintLevel) + "○".repeat(HINT_LEVELS - 1
                - hintLevel));
        if (sentence == null) {
            return;
        }
        if (hintLevel == 1) {
            Div words = GrammarSentenceView.translationHint(sentence);
            hintArea.add(words != null ? words : GrammarSentenceView.translation(sentence));
        } else if (hintLevel >= 2 && StringUtils.isNotBlank(sentence.translation())) {
            hintArea.add(GrammarSentenceView.translation(sentence));
        }
        if (hintLevel >= 3 && session.current() != null && session.current().item() instanceof Grammar grammar) {
            String clue = StringUtils.isNotBlank(grammar.getClue()) ? grammar.getClue() : grammar.getMeaning();
            if (StringUtils.isNotBlank(clue)) {
                Div line = GrammarSentenceView.highlighted(clue);
                line.addComponentAsFirst(Solid.LIGHTBULB.create());
                line.addClassName(CssStyles.TEXT_SECONDARY);
                hintArea.add(line);
            }
        }
    }

    /** Shows the checked answer in the blank, in the class of its verdict (the cue moves above the sentence). */
    private void fillQuestion(String answer, String verdictClass) {
        question.removeAll();
        question.add(GrammarSentenceView.question(sentence, answer, verdictClass));
    }

    /**
     * Grades a checked grammar review (also Enter): a failed one Fail, a right one with the suggested grade (Normal,
     * Hard after a wrong try) when no grade button was clicked.
     */
    public void next() {
        if (typedGrade != null) {
            answer(typedGrade);
        }
    }

    /** Grades the current card (its answer must be shown) and shows the next one (also the buttons and keys 1-4). */
    public void answer(StudyGrade grade) {
        if (!answerShown) {
            return;
        }
        SrsReview current = session.current();
        StudySession.Answer answer = session.answer(grade);
        if (answer.graded() && onFinished == null) {
            try {
                SrsLevel before = answer.before().level();
                SrsReview saved = studyService.grade(language, current, grade);
                session.replace(current, saved);
                changed = true;
                lastText.setText(name(current) + ": " + String.format(loc.getValue(LL_L.MSG_SRS_CHANGE),
                        loc.getValue(before.getLabel()), loc.getValue(saved.level().getLabel())));
            } catch (Exception e) {
                UIUtils.internalServerError(loc, e);
            }
        } else {
            lastText.setText(name(current) + ": " + loc.getValue(grade.getLabel()));
        }
        showCard();
        if (onFinished != null && session.isFinished()) {
            onFinished.accept(session.failedCards());
        }
    }

    /**
     * Takes the newest answer back (also Ctrl+Z): its card is shown again and, when the answer moved its level, the
     * level and the schedule are put back as they were.
     */
    public void undo() {
        if (!session.canUndo()) {
            return;
        }
        StudySession.Undone undone = session.undo();
        if (undone.graded() && onFinished == null) {
            try {
                SrsReview saved = studyService.undo(language, undone.card(), undone.before());
                session.replace(undone.card(), saved);
            } catch (Exception e) {
                UIUtils.internalServerError(loc, e);
            }
        }
        lastText.setText(String.format(loc.getValue(LL_L.MSG_STUDY_UNDONE), name(undone.card()),
                loc.getValue(undone.grade().getLabel())));
        showCard();
    }

    private String kind(SrsReview card) {
        String what = switch (card.item()) {
            case Glyph glyph -> glyph.getScript() == null ? loc.getValue(LL_L.ENUM_DOMAIN_GLYPH)
                    : loc.getValue(glyph.getScript().getLabel());
            case Word _ -> loc.getValue(LL_L.ENUM_DOMAIN_WORD);
            default -> loc.getValue(LL_L.ENUM_DOMAIN_GRAMMAR);
        };
        return card.item().isReversible() ? what + " · " + loc.getValue(card.direction().getLabel()) : what;
    }

    public static LL_L prompt(SrsReview card) {
        if (card.item() instanceof Grammar) {
            return LL_L.MSG_STUDY_GRAMMAR;
        }
        return card.direction() == SrsDirection.REVERSE ? LL_L.MSG_STUDY_REVERSE : LL_L.MSG_STUDY_FORWARD;
    }

    private static String name(SrsReview card) {
        return switch (card.item()) {
            case Word word -> word.getName();
            case Glyph glyph -> glyph.getName();
            case Grammar grammar -> grammar.getName();
            default -> "";
        };
    }

    /** The reading of the item; the on reading of a kanji in hiragana when {@code onHiragana}. */
    public static String reading(SrsEntity item, boolean onHiragana) {
        String reading = switch (item) {
            case Word word -> word.getReading();
            case Glyph glyph -> KanjiGlyph.shownReading(glyph, onHiragana);
            case Grammar grammar -> grammar.getReading();
            default -> null;
        };
        return Objects.equals(reading, name(new SrsReview(item, SrsDirection.FORWARD))) ? null
                : StringUtils.trimToNull(reading);
    }

    private static String meanings(SrsEntity item) {
        return StringUtils.trimToNull(switch (item) {
            case Word word -> String.join(", ", word.getMeanings());
            case Glyph glyph -> String.join(", ", glyph.getMeanings());
            case Grammar grammar -> grammar.getMeaning();
            default -> null;
        });
    }

    /**
     * The question: the writing, or for the reverse way the reading and meanings; the first line is big. The on reading
     * of a kanji in hiragana when {@code onHiragana}.
     */
    public static List<String> front(SrsReview card, boolean onHiragana) {
        List<String> lines = new ArrayList<>();
        if (card.direction() == SrsDirection.REVERSE && card.item().isReversible()) {
            String reading = reading(card.item(), onHiragana);
            String meanings = meanings(card.item());
            if (reading != null) {
                lines.add(reading);
            }
            if (meanings != null) {
                lines.add(meanings);
            }
        } else {
            lines.add(name(card));
        }
        return lines;
    }

    /** The answer: the writing for the reverse way, else the reading and the meanings; then the examples of grammar. */
    public static List<String> back(SrsReview card, boolean onHiragana) {
        List<String> lines = new ArrayList<>();
        if (card.direction() == SrsDirection.REVERSE && card.item().isReversible()) {
            lines.add(name(card));
            String reading = reading(card.item(), onHiragana);
            if (reading != null && front(card, onHiragana).isEmpty()) {
                lines.add(reading);
            }
        } else {
            String reading = reading(card.item(), onHiragana);
            String meanings = meanings(card.item());
            if (reading != null) {
                lines.add(reading);
            }
            if (meanings != null) {
                lines.add(meanings);
            }
            if (card.item() instanceof Grammar grammar) {
                lines.addAll(grammar.getExamples());
            }
        }
        return lines;
    }

    /** Whether a level was saved in this dialog. */
    public boolean isChanged() {
        return changed;
    }

    /** Only for the tests: the popover with the article of the grammar point last answered, null when none. */
    public Popover getDefinition() {
        return definition;
    }

    /** Only for the tests: the session. */
    public StudySession getSession() {
        return session;
    }

    /** Only for the tests: types an answer of a grammar review and checks it. */
    public void typeAnswer(String answer) {
        typedField.setValue(answer);
        check();
    }

    /** Only for the tests: the sentence of the grammar review shown, {@code null} for another card. */
    public GrammarSentence getSentence() {
        return sentence;
    }

    /** Only for the tests: the grade a checked grammar review gets. */
    public StudyGrade getTypedGrade() {
        return typedGrade;
    }

    /** Only for the tests: which sentence a grammar review takes. */
    public void setRandom(Random random) {
        this.random = random;
    }

    /** Only for the tests: whether the grades are shown (the answer is). */
    public boolean isAnswerShown() {
        return answerShown;
    }

    /** Only for the tests: the grades the learner can choose (none while they are hidden). */
    public List<StudyGrade> shownGrades() {
        if (!grades.isVisible()) {
            return List.of();
        }
        return gradeButtons.entrySet().stream().filter(entry -> entry.getValue().isVisible()).map(Map.Entry::getKey)
                .toList();
    }

    /** Only for the tests: the message under the answer field. */
    public String typedMessageText() {
        return typedMessage.getText();
    }

    /** Only for the tests: the hint level and the texts of the hints shown. */
    public int getHintLevel() {
        return hintLevel;
    }

    public List<String> hintTexts() {
        return hintArea.getChildren().map(child -> child.getElement().getTextRecursively()).toList();
    }
}
