package com.github.enerccio.lingollm.domain.collections;

import com.github.enerccio.lingollm.loc.LL_L;

/** What a {@code UserNote} is about. */
public enum NoteCategory {
    /** A grammar point, a pattern, a rule. */
    GRAMMAR,
    /** Words, expressions, vocabulary. */
    WORDS,
    /** Anything else. */
    OTHER;

    /** The key of the name of the category on the screen. */
    public LL_L getLabel() {
        return switch (this) {
            case GRAMMAR -> LL_L.LABEL_GRAMMAR;
            case WORDS -> LL_L.LABEL_WORDS;
            case OTHER -> LL_L.ENUM_NOTE_CATEGORY_OTHER;
        };
    }

    /** The name of the category for the model, in English. */
    public String getPromptName() {
        return switch (this) {
            case GRAMMAR -> "grammar";
            case WORDS -> "words";
            case OTHER -> "other";
        };
    }
}
