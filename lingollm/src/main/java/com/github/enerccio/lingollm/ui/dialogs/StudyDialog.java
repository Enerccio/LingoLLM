package com.github.enerccio.lingollm.ui.dialogs;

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
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.KeyModifier;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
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
 */
@Configurable
public class StudyDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private StudyService studyService;

    private final Language language;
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
    private boolean changed;
    // a practice session (the random test): the answers move no level, the failed cards go to onFinished at the end
    private Consumer<List<SrsReview>> onFinished;
    private final Button failedButton = new Button();

    /**
     * @param onClose called when the dialog closes (the levels may have changed)
     */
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

        VerticalLayout layout = new VerticalLayout(leftText, card, showButton, grades, lastText);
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
        for (String line : front(current)) {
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
        if (current == null || answerShown) {
            return;
        }
        answerShown = true;
        Div back = new Div();
        back.addClassName(LingoLLMCssStyles.STUDY_BACK);
        List<String> lines = back(current);
        for (int i = 0; i < lines.size(); i++) {
            Span text = new Span(lines.get(i));
            if (i == 0) {
                text.addClassName(LingoLLMCssStyles.DECK_CARD_TEXT);
            }
            back.add(text);
        }
        if (current.item() instanceof Grammar grammar && StringUtils.isNotBlank(grammar.getExplanation())) {
            back.add(new Markdown(grammar.getExplanation()));
        }
        card.add(back);
        showButton.setVisible(false);
        grades.setVisible(true);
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
                SrsEntity saved = studyService.grade(language, current, grade);
                session.replace(current.item(), saved);
                changed = true;
                lastText.setText(name(current) + ": " + String.format(loc.getValue(LL_L.MSG_SRS_CHANGE),
                        loc.getValue(before.getLabel()), loc.getValue(saved.getSrsLevel(current.direction()).getLabel())));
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
                SrsEntity saved = studyService.undo(language, undone.card(), undone.before());
                session.replace(undone.card().item(), saved);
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

    private static LL_L prompt(SrsReview card) {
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

    private static String reading(SrsEntity item) {
        String reading = switch (item) {
            case Word word -> word.getReading();
            case Glyph glyph -> glyph.getReading();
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

    /** The question: the writing, or for the reverse way the reading and meanings; the first line is big. */
    static List<String> front(SrsReview card) {
        List<String> lines = new ArrayList<>();
        if (card.direction() == SrsDirection.REVERSE && card.item().isReversible()) {
            String reading = reading(card.item());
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
    static List<String> back(SrsReview card) {
        List<String> lines = new ArrayList<>();
        if (card.direction() == SrsDirection.REVERSE && card.item().isReversible()) {
            lines.add(name(card));
            String reading = reading(card.item());
            if (reading != null && front(card).isEmpty()) {
                lines.add(reading);
            }
        } else {
            String reading = reading(card.item());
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

    /** Only for the tests: the session. */
    public StudySession getSession() {
        return session;
    }

    /** Only for the tests: whether the grades are shown (the answer is). */
    public boolean isAnswerShown() {
        return answerShown;
    }
}
