package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.dependency.JsModule;
import com.vaadin.flow.component.shared.HasSuffix;

/**
 * Kana input for learners without a Japanese keyboard: a text field marked by {@link #apply} turns typed romaji into
 * kana as it is typed ({@code kana-input.js}, with the table of {@link RomajiKana}). On in a Japanese profile unless its
 * settings turn it off ({@code Language.kanaInput}, for learners with a Japanese IME), which the button at the end of the
 * field ({@link KanaInputToggle}) does too.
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
        field.getElement().setProperty("kanaTable", TABLE);
        setActive(field, true);
    }

    /**
     * In a Japanese profile: kana input for the field, on as the profile says, with a {@link KanaInputToggle} at its end
     * (a field with a suffix) to turn it off for typing with an IME and on again. Nothing in other profiles.
     */
    public static void apply(Component field, Language profile) {
        if (profile == null || profile.getLanguage() != Languages.JAPANESE) {
            return;
        }
        field.getElement().setProperty("kanaTable", TABLE);
        setActive(field, isOn(profile));
        if (field instanceof HasSuffix withSuffix) {
            withSuffix.setSuffixComponent(new KanaInputToggle(field, profile));
        }
    }

    /** Whether romaji typed into the field become kana now. */
    public static boolean isActive(Component field) {
        return field.getElement().hasAttribute(ATTRIBUTE);
    }

    /** Turns kana input of the field on or off (the script follows the attribute). */
    static void setActive(Component field, boolean active) {
        if (active) {
            field.getElement().setAttribute(ATTRIBUTE, true);
        } else {
            field.getElement().removeAttribute(ATTRIBUTE);
        }
    }
}
