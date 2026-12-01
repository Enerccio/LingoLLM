package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.dependency.JsModule;

/**
 * Kana input for learners without a Japanese keyboard: a text field marked by {@link #apply} turns typed romaji into
 * kana as it is typed ({@code kana-input.js}, with the table of {@link RomajiKana}). On in a Japanese profile unless its
 * settings turn it off ({@code Language.kanaInput}, for learners with a Japanese IME).
 */
@JsModule("./kana-input.js")
public final class KanaInput {

    /** The attribute that marks a field for the script. */
    public static final String ATTRIBUTE = "kana-input";

    private static final String TABLE = RomajiKana.tableJson().toString();

    private KanaInput() {
    }

    /** Whether the answers of the profile are typed with kana input. */
    public static boolean isOn(Language profile) {
        return profile != null && profile.getLanguage() == Languages.JAPANESE
                && !Boolean.FALSE.equals(profile.getKanaInput());
    }

    /** Turns kana input on for the field ({@code vaadin-text-field} or {@code vaadin-text-area}). */
    public static void apply(Component field) {
        field.getElement().setAttribute(ATTRIBUTE, true);
        field.getElement().setProperty("kanaTable", TABLE);
    }

    /** Applies kana input to the field when the profile has it on. */
    public static void apply(Component field, Language profile) {
        if (isOn(profile)) {
            apply(field);
        }
    }
}
