package com.github.enerccio.lingollm.domain.collections;

import com.github.enerccio.lingollm.loc.LL_L;

/**
 * The writing system a {@code Glyph} belongs to. A language has the scripts it writes with (Japanese: hiragana,
 * katakana and kanji); the others are there for languages to come.
 */
public enum GlyphScript {
    HIRAGANA,
    KATAKANA,
    KANJI,
    HANJA,
    GREEK;

    /** The key of the name of the script on the screen. */
    public LL_L getLabel() {
        return switch (this) {
            case HIRAGANA -> LL_L.ENUM_GLYPH_SCRIPT_HIRAGANA;
            case KATAKANA -> LL_L.ENUM_GLYPH_SCRIPT_KATAKANA;
            case KANJI -> LL_L.ENUM_GLYPH_SCRIPT_KANJI;
            case HANJA -> LL_L.ENUM_GLYPH_SCRIPT_HANJA;
            case GREEK -> LL_L.ENUM_GLYPH_SCRIPT_GREEK;
        };
    }
}
