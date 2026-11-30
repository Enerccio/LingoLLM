package com.github.enerccio.lingollm.ui.components;

import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.llm.commons.loc.Localization;
import com.vaadin.flow.component.html.Span;

/**
 * The SRS level of a glyph or a word as a small coloured badge: one colour per group of stages, as WaniKani colours
 * them.
 */
public class SrsBadge extends Span {

    public SrsBadge(Localization loc, SrsLevel level) {
        super(loc.getValue(level.getLabel()));
        addClassNames(LingoLLMCssStyles.SRS_BADGE, badgeClass(level));
    }

    /** The class of the colour of the level. */
    public static String badgeClass(SrsLevel level) {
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
