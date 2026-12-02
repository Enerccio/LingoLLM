package com.github.enerccio.lingollm.ui.workspace;

import com.vaadin.flow.component.Component;

/**
 * Controls a language adds to the toolbar of a tab of the base (e.g. an import into the Grammar tab,
 * {@link LanguageUIBase#createGrammarTools(Runnable)}).
 */
public interface ToolbarPart {

    /** Makes the controls, once. */
    Component create();

    /** Shows the controls for the profile of the UI again (it may have changed). */
    void refresh();
}
