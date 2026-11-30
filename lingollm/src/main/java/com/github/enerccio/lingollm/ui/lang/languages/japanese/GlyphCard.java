package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.llm.commons.loc.Localization;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * One glyph of the Writing tab, condensed: the character, its readings (a kana: the romanization; a kanji: the first
 * on and kun readings), for a kanji its first meanings, and the SRS level as a coloured badge. The whole of it is in
 * the tooltip. A click (or Enter) opens the editor; in the selection mode of a mass change
 * ({@link #setSelectionMode}) it ticks the check box of the card instead. The meanings of a burned kanji can be covered
 * until the learner clicks them.
 */
public class GlyphCard extends Div {

    /** How many readings of each kind and how many meanings the card shows. */
    private static final int SHOWN = 2;

    private final Glyph glyph;
    private final Checkbox selectBox = new Checkbox();
    private boolean selectionMode;

    /**
     * @param concealMeanings whether the meanings are covered until clicked (a burned kanji of a profile that hides
     *                        them)
     * @param onOpen          opens the editor of the glyph
     * @param onSelection     called when the card is selected or unselected
     */
    public GlyphCard(Localization loc, Glyph glyph, boolean concealMeanings, Runnable onOpen, Runnable onSelection) {
        this.glyph = glyph;
        addClassName(LingoLLMCssStyles.GLYPH_CARD);
        getElement().setAttribute("tabindex", "0");
        getElement().setAttribute("role", "button");
        addClickListener(event -> activate(onOpen));
        getElement().addEventListener("keydown", event -> activate(onOpen)).setFilter("event.key === 'Enter'");

        Span character = new Span(glyph.getName());
        character.addClassName(LingoLLMCssStyles.GLYPH_CARD_CHAR);
        add(character);

        Span reading = new Span(condensedReading());
        reading.addClassName(LingoLLMCssStyles.GLYPH_CARD_TEXT);
        add(reading);

        List<String> tooltip = new ArrayList<>();
        tooltip.add(glyph.getName());
        if (glyph.getScript() == GlyphScript.KANJI) {
            List<String> on = KanjiGlyph.getOn(glyph);
            List<String> kun = KanjiGlyph.getKun(glyph);
            List<String> meanings = KanjiGlyph.getMeanings(glyph);
            addIfAny(tooltip, loc.getValue(LL_L.LABEL_ON_READINGS), on);
            addIfAny(tooltip, loc.getValue(LL_L.LABEL_KUN_READINGS), kun);
            if (!concealMeanings) {
                addIfAny(tooltip, loc.getValue(LL_L.LABEL_MEANINGS), meanings);
            }
            addIfAny(tooltip, loc.getValue(LL_L.LABEL_WORDS), KanjiGlyph.getWords(glyph));
            add(meanings(loc, meanings, concealMeanings));
        } else if (glyph.getReading() != null) {
            tooltip.add(loc.getValue(LL_L.LABEL_READING) + ": " + glyph.getReading());
        }

        SrsLevel level = glyph.getSrsLevel();
        Span badge = new Span(loc.getValue(level.getLabel()));
        badge.addClassNames(LingoLLMCssStyles.SRS_BADGE, badgeClass(level));
        add(badge);
        tooltip.add(loc.getValue(LL_L.LABEL_SRS_LEVEL) + ": " + loc.getValue(level.getLabel()));

        setTitle(String.join("\n", tooltip));

        // last, so the parts above keep their places; the click on the box is not a click on the card
        selectBox.addClassName(LingoLLMCssStyles.GLYPH_CARD_SELECT);
        selectBox.setAriaLabel(glyph.getName());
        selectBox.setVisible(false);
        selectBox.getElement().addEventListener("click", event -> {
        }).stopPropagation();
        selectBox.addValueChangeListener(event -> {
            setClassName(LingoLLMCssStyles.GLYPH_CARD_SELECTED, event.getValue());
            onSelection.run();
        });
        add(selectBox);
    }

    private void activate(Runnable onOpen) {
        if (selectionMode) {
            selectBox.setValue(!selectBox.getValue());
        } else {
            onOpen.run();
        }
    }

    /**
     * Shows the check box of the card (a click selects the card instead of opening the editor), or hides it and
     * unselects the card.
     */
    public void setSelectionMode(boolean selectionMode) {
        this.selectionMode = selectionMode;
        selectBox.setVisible(selectionMode);
        if (!selectionMode) {
            setSelected(false);
        }
    }

    public boolean isSelected() {
        return selectionMode && selectBox.getValue();
    }

    public void setSelected(boolean selected) {
        selectBox.setValue(selected);
    }

    public Glyph getGlyph() {
        return glyph;
    }

    private String condensedReading() {
        if (glyph.getScript() != GlyphScript.KANJI) {
            return StringUtils.defaultString(glyph.getReading());
        }
        return String.join("・", Stream.concat(
                KanjiGlyph.getOn(glyph).stream().limit(SHOWN),
                KanjiGlyph.getKun(glyph).stream().limit(SHOWN)).toList());
    }

    private static Span meanings(Localization loc, List<String> meanings, boolean conceal) {
        String text = String.join(", ", meanings.stream().limit(SHOWN).toList());
        Span span = new Span(text);
        span.addClassName(LingoLLMCssStyles.GLYPH_CARD_TEXT);
        if (conceal) {
            span.setText(loc.getValue(LL_L.MSG_BURNED_HIDDEN));
            span.addClassName(LingoLLMCssStyles.CONCEALED);
            // reveals without opening the editor of the card
            span.getElement().addEventListener("click", event -> {
                span.removeClassName(LingoLLMCssStyles.CONCEALED);
                span.setText(text);
            }).stopPropagation();
        }
        return span;
    }

    private static void addIfAny(List<String> lines, String label, List<String> values) {
        if (!values.isEmpty()) {
            lines.add(label + ": " + String.join(", ", values));
        }
    }

    /** The colour of the badge: one per group of stages, as WaniKani colours them. */
    static String badgeClass(SrsLevel level) {
        return switch (level) {
            case NONE -> LingoLLMCssStyles.SRS_NONE;
            case APPRENTICE_1, APPRENTICE_2, APPRENTICE_3, APPRENTICE_4 -> LingoLLMCssStyles.SRS_APPRENTICE;
            case GURU_1, GURU_2 -> LingoLLMCssStyles.SRS_GURU;
            case MASTER -> LingoLLMCssStyles.SRS_MASTER;
            case ENLIGHTENED -> LingoLLMCssStyles.SRS_ENLIGHTENED;
            case BURNED -> LingoLLMCssStyles.SRS_BURNED;
        };
    }
}
