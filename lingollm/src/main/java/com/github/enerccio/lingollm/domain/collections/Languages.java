package com.github.enerccio.lingollm.domain.collections;

import com.github.enerccio.lingollm.loc.LL_L;

import com.github.enerccio.lingollm.ui.lang.LanguageDefaults;
import com.github.enerccio.lingollm.ui.lang.languages.Czech;
import com.github.enerccio.lingollm.ui.lang.languages.German;
import com.github.enerccio.lingollm.ui.lang.languages.Japanese;
import com.github.enerccio.lingollm.ui.lang.LanguageIcons;
import com.github.enerccio.lingollm.ui.workspace.LanguageUI;
import com.github.enerccio.lingollm.ui.workspace.LanguageUI.LanguageConstructor;
import com.github.enerccio.lingollm.ui.workspace.Workspace;

/**
 * The languages a user can learn: each one has the flag, the defaults of a new language profile and the UI that is
 * shown for it in the workspace. Not to be confused with {@link com.github.enerccio.llm.commons.loc.Language}, the
 * language of the interface.
 */
public enum Languages {

    JAPANESE(Japanese::new, LanguageIcons.JAPANESE, LanguageDefaults.JAPANESE),
    GERMAN(German::new, LanguageIcons.GERMAN, LanguageDefaults.GERMAN),
    CZECH(Czech::new, LanguageIcons.CZECH, LanguageDefaults.CZECH),

    ;

    private final LanguageConstructor constructor;
    public final String icon;
    public final LanguageDefaults defaults;

    Languages(LanguageConstructor constructor, String icon, LanguageDefaults defaults) {
        this.constructor = constructor;
        this.icon = icon;
        this.defaults = defaults;
    }

    public LanguageUI create(Workspace workspace) {
        return constructor.createLanguage(this, workspace);
    }

    /** The key of the name of the language on the screen. */
    public LL_L getLabel() {
        return switch (this) {
            case JAPANESE -> LL_L.ENUM_LANGUAGE_JAPANESE;
            case GERMAN -> LL_L.ENUM_LANGUAGE_GERMAN;
            case CZECH -> LL_L.ENUM_LANGUAGE_CZECH;
        };
    }
}
