package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.loc.LocalizationKey;
import com.vaadin.flow.component.ModalityMode;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.progressbar.ProgressBar;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/**
 * Shown while a long task of several steps runs on another thread (e.g. a WaniKani synchronization): a progress bar over
 * the steps, which step runs and what it does. It is modal and can't be closed by the user; whoever opened it updates it
 * (in the session of the user) and closes it when the task ends.
 */
@Configurable
public class StepProgressDialog extends Dialog {

    @Autowired
    private Localization loc;

    private final LocalizationKey title;

    private ProgressBar progress;
    private Span step;
    private Span status;

    /**
     * @param title the title of the dialog
     */
    public StepProgressDialog(LocalizationKey title) {
        this.title = title;
    }

    public void create() {
        setHeaderTitle(loc.getValue(title));
        setModality(ModalityMode.STRICT);
        setCloseOnEsc(false);
        setCloseOnOutsideClick(false);
        setDraggable(false);
        setResizable(false);
        // never wider than the screen, a phone gets all of its width
        setWidth("420px");

        progress = new ProgressBar();
        progress.setIndeterminate(true);
        progress.addClassName(CssStyles.FULL_WIDTH);

        step = new Span();
        step.addClassNames(CssStyles.TEXT_CENTER, CssStyles.WHITE_SPACE_NORMAL);
        status = new Span();
        status.addClassNames(CssStyles.TEXT_CENTER, CssStyles.WHITE_SPACE_NORMAL);

        VerticalLayout content = new VerticalLayout(progress, step, status);
        content.setPadding(false);
        content.setSpacing(true);
        content.setAlignItems(Alignment.STRETCH);
        add(content);
    }

    /**
     * @param index  the step that runs, from 0
     * @param total  how many steps the task has
     * @param status what the step does
     */
    public void setStep(int index, int total, String status) {
        progress.setIndeterminate(false);
        progress.setMin(0);
        progress.setMax(Math.max(1, total));
        progress.setValue(index);
        step.setText(String.format(loc.getValue(LL_L.MSG_STEP_OF), index + 1, total));
        this.status.setText(status);
    }
}
