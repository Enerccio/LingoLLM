package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.BunproService;
import com.github.enerccio.lingollm.domain.service.BunproService.BunproException;
import com.github.enerccio.lingollm.domain.service.BunproService.SyncResult;
import com.github.enerccio.lingollm.domain.service.BunproService.SyncStep;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.dialogs.StepProgressDialog;
import com.github.enerccio.lingollm.ui.workspace.LanguageUIBase;
import com.github.enerccio.lingollm.ui.workspace.ToolbarPart;
import com.github.enerccio.llm.commons.Configuration;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.PasswordField;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

/**
 * The Bunpro API key of a Japanese profile and **Synchronize with Bunpro** ({@link BunproService}), in the toolbar of
 * the Grammar tab. The key is stored encrypted in the profile ({@link JapaneseSettings#getBunproApiKey}) and never sent
 * back to the browser: the field only says that one is stored.
 */
@Configurable
public class BunproSyncPart implements ToolbarPart {

    private static final Logger log = LoggerFactory.getLogger(BunproSyncPart.class);

    @Autowired
    private Localization loc;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private BunproService bunproService;

    @Autowired
    private Configuration configuration;

    private final LanguageUIBase owner;
    private final Runnable onSynced;

    private PasswordField apiKeyField;
    private Button syncButton;

    /**
     * @param onSynced run in the session of the user after a synchronization that worked (e.g. the grid is loaded again)
     */
    public BunproSyncPart(LanguageUIBase owner, Runnable onSynced) {
        this.owner = owner;
        this.onSynced = onSynced;
    }

    @Override
    public Component create() {
        apiKeyField = new PasswordField();
        apiKeyField.setPlaceholder(loc.getValue(LL_L.LABEL_BUNPRO_API_KEY));
        apiKeyField.setRevealButtonVisible(false);
        syncButton = new Button(loc.getValue(LL_L.LABEL_SYNC_BUNPRO), Solid.ROTATE.create(), event -> synchronize());
        syncButton.setDisableOnClick(true);
        HorizontalLayout layout = new HorizontalLayout(apiKeyField, syncButton);
        layout.setPadding(false);
        layout.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        refresh();
        return layout;
    }

    /** Shows whether the profile has a key (the profile may have changed). */
    @Override
    public void refresh() {
        if (apiKeyField == null) {
            return;
        }
        Language language = owner.getLanguage();
        boolean hasProfile = language != null && language.getId() != null;
        apiKeyField.clear();
        apiKeyField.setPlaceholder(loc.getValue(hasProfile && JapaneseSettings.getBunproApiKey(language, configuration)
                != null ? LL_L.MSG_WANIKANI_KEY_STORED : LL_L.LABEL_BUNPRO_API_KEY));
        apiKeyField.setEnabled(hasProfile);
        syncButton.setEnabled(hasProfile);
    }

    private void synchronize() {
        try {
            String typed = StringUtils.trimToNull(apiKeyField.getValue());
            if (typed != null) {
                // the profile is loaded again, so a stale copy does not overwrite what changed meanwhile
                Language language = languageService.find(owner.getLanguage());
                JapaneseSettings.setBunproApiKey(language, typed, configuration);
                owner.profileSaved(languageService.save(language));
                refresh();
            }
            Language language = owner.getLanguage();
            String apiKey = JapaneseSettings.getBunproApiKey(language, configuration);
            if (apiKey == null) {
                Notification.warning(loc.getValue(LL_L.MSG_BUNPRO_NO_KEY));
                syncButton.setEnabled(true);
                return;
            }

            UI ui = UI.getCurrent();
            RequestAttributes attributes = ThreadCopyRequestAttributes.create();
            StepProgressDialog progress = new StepProgressDialog(LL_L.LABEL_BUNPRO_SYNCING);
            progress.create();
            progress.open();
            Thread.ofVirtual().name("bunpro-sync").start(() -> {
                SyncResult result = null;
                Exception error = null;
                try (InRequestScope _ = new InRequestScope(attributes)) {
                    result = bunproService.synchronize(language, apiKey, (step, items) ->
                            access(ui, attributes, () -> showStep(progress, step, items)));
                } catch (Exception e) {
                    error = e;
                }
                SyncResult finalResult = result;
                Exception finalError = error;
                access(ui, attributes, () -> {
                    progress.close();
                    showResult(finalResult, finalError);
                });
            });
        } catch (Exception e) {
            syncButton.setEnabled(true);
            UIUtils.internalServerError(loc, e);
        }
    }

    private void showStep(StepProgressDialog progress, SyncStep step, int items) {
        progress.setStep(step.ordinal(), SyncStep.values().length, String.format(loc.getValue(step.getLabel()), items));
    }

    private void showResult(SyncResult result, Exception error) {
        syncButton.setEnabled(true);
        if (error instanceof BunproException bp) {
            log.warn("Bunpro synchronization failed: {}", bp.getMessage());
            Notification.error(bp.isUnauthorized() ? loc.getValue(LL_L.ERROR_BUNPRO_UNAUTHORIZED)
                    : String.format(loc.getValue(LL_L.ERROR_BUNPRO_FAILED), bp.getMessage()), Notification.DURATION_LONGER);
            return;
        }
        if (error != null) {
            UIUtils.internalServerError(loc, error);
            return;
        }
        Notification.success(String.format(loc.getValue(LL_L.MSG_BUNPRO_SYNCED), result.grammarReviews(),
                result.grammarUpdated(), result.vocabularyReviews(), result.wordsUpdated(), result.practice()));
        onSynced.run();
    }

    private void access(UI ui, RequestAttributes attributes, Runnable change) {
        try {
            ui.access(() -> {
                try (InRequestScope _ = new InRequestScope(attributes)) {
                    change.run();
                } catch (Exception e) {
                    UIUtils.internalServerError(loc, e);
                }
            });
        } catch (UIDetachedException e) {
            log.warn("The UI is gone, the result of the Bunpro synchronization is not shown");
        }
    }
}
