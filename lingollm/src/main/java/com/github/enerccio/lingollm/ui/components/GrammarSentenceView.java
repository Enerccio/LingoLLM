package com.github.enerccio.lingollm.ui.components;

import com.github.enerccio.lingollm.domain.model.GrammarSentence;
import com.github.enerccio.lingollm.domain.model.GrammarSentence.Segment;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.llm.commons.CssStyles;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import org.apache.commons.lang3.StringUtils;

import java.util.List;

/**
 * Shows a {@link GrammarSentence} as Bunpro does: the question (the target blanked, the cue in the blank, the hint in
 * brackets after the sentence), the sentence with its target highlighted, and the translation with the words that
 * translate the target highlighted.
 */
public final class GrammarSentenceView {

    private GrammarSentenceView() {
    }

    /**
     * The question: the sentence with each part of the target a blank, the cue in the first one, and the hint in
     * brackets after the sentence. With {@code filled} the first blank shows that (a checked answer) in the class
     * {@code filledClass} and the cue is shown above the sentence instead.
     */
    public static Div question(GrammarSentence sentence, String filled, String filledClass) {
        Div question = new Div();
        if (filled != null && StringUtils.isNotBlank(sentence.cue())) {
            Div cue = new Div(new Span(sentence.cue()));
            cue.addClassName(CssStyles.TEXT_SECONDARY);
            question.add(cue);
        }
        Div text = new Div();
        List<Segment> segments = sentence.segments();
        if (segments == null) {
            text.add(new Span(StringUtils.defaultString(sentence.sentence())));
            question.add(text);
            return question;
        }
        boolean first = true;
        for (Segment segment : segments) {
            if (!segment.blank()) {
                text.add(new Span(segment.text()));
                continue;
            }
            Span blank = new Span();
            blank.addClassName(LingoLLMCssStyles.STUDY_BLANK);
            if (first && filled != null) {
                blank.setText(filled);
                blank.addClassName(LingoLLMCssStyles.STUDY_BLANK_FILLED);
                if (filledClass != null) {
                    blank.addClassName(filledClass);
                }
            } else if (first && StringUtils.isNotBlank(sentence.cue())) {
                blank.setText(sentence.cue());
            }
            first = false;
            text.add(blank);
        }
        if (StringUtils.isNotBlank(sentence.hint())) {
            text.add(new Span(" (" + sentence.hint() + ")"));
        }
        question.add(text);
        return question;
    }

    /** The sentence with the parts of the target highlighted. */
    public static Div sentence(GrammarSentence sentence) {
        Div text = new Div();
        List<Segment> segments = sentence.segments();
        if (segments == null) {
            text.add(new Span(StringUtils.defaultString(sentence.sentence())));
            return text;
        }
        for (Segment segment : segments) {
            Span piece = new Span(segment.text());
            if (segment.blank()) {
                piece.addClassNames(CssStyles.TEXT_SEMIBOLD, CssStyles.TEXT_PRIMARY);
            }
            text.add(piece);
        }
        return text;
    }

    /** The translation, its {@code **bold**} parts highlighted. */
    public static Div translation(GrammarSentence sentence) {
        return highlighted(sentence.translation());
    }

    /** Only the highlighted words of the translation (the first hint), null when it marks none. */
    public static Div translationHint(GrammarSentence sentence) {
        List<String> pieces = sentence.translationPieces();
        List<String> bold = new java.util.ArrayList<>();
        for (int i = 1; i < pieces.size(); i += 2) {
            if (StringUtils.isNotBlank(pieces.get(i))) {
                bold.add(pieces.get(i).trim());
            }
        }
        if (bold.isEmpty()) {
            return null;
        }
        Span words = new Span(String.join(" … ", bold));
        words.addClassNames(CssStyles.TEXT_SEMIBOLD, CssStyles.TEXT_PRIMARY);
        return new Div(words);
    }

    /** A text with its {@code **bold**} parts highlighted. */
    public static Div highlighted(String markdown) {
        Div text = new Div();
        List<String> pieces = GrammarSentence.boldPieces(markdown);
        for (int i = 0; i < pieces.size(); i++) {
            if (pieces.get(i).isEmpty()) {
                continue;
            }
            Span piece = new Span(pieces.get(i));
            if (i % 2 == 1) {
                piece.addClassNames(CssStyles.TEXT_SEMIBOLD, CssStyles.TEXT_PRIMARY);
            }
            text.add(piece);
        }
        return text;
    }
}
