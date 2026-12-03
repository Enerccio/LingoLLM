package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.settings.UserSetting;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.loc.LocalizationKey;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ListSelectDialog;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Chooses the model for a {@link ModelTask} (writing a test, grading answers, a chat...), the first that is set and the
 * user can use: the model of the task in the language profile of the session ({@link Language#getTaskModel}), the
 * model of the profile ({@link Language#getModel()}), the model of the task in the user's settings
 * ({@link UserSetting#getTaskModel}), the user's default model. Else the only model when there is one, else the user
 * picks one in a list. Without any model the user is told to add one.
 */
@Configurable
public class ModelChooser {

    @Autowired
    private Localization loc;

    @Autowired
    private AIService aiService;

    @Autowired
    private SettingService settingService;

    @Autowired
    private LanguageService languageService;

    /** The language profile of the session, a reference: only its id is filled in. */
    @Autowired
    private Language currentLanguage;

    /**
     * @param task      what the model is for
     * @param title     the title of the list to pick from
     * @param noModel   the warning when the user has no model
     * @param onChosen  gets the model (at once, or when the user picks it)
     */
    public void choose(ModelTask task, String title, LocalizationKey noModel, Consumer<AI> onChosen) throws Exception {
        choose(task, title, noModel, null, onChosen);
    }

    /**
     * As {@link #choose(ModelTask, String, LocalizationKey, Consumer)}, with the model to take when the settings name
     * none for the task (e.g. the model that wrote the test grades it), instead of asking.
     *
     * @param fallback the model to take when no setting names one, null to go on as without it
     */
    public void choose(ModelTask task, String title, LocalizationKey noModel, AI fallback, Consumer<AI> onChosen)
            throws Exception {
        List<AI> models = aiService.findAllForUser();
        if (models.isEmpty()) {
            Notification.warning(loc.getValue(noModel));
            return;
        }
        AI preferred = findPreferred(task, models);
        if (preferred == null && fallback != null) {
            preferred = models.stream().filter(model -> model.getId().equals(fallback.getId())).findFirst()
                    .orElse(null);
        }
        if (preferred != null) {
            onChosen.accept(preferred);
        } else if (models.size() == 1) {
            onChosen.accept(models.getFirst());
        } else {
            ListSelectDialog<AI> dialog = new ListSelectDialog<>(title, loc.getValue(LL_L.LABEL_MODELS), AI::getName,
                    onChosen);
            dialog.create();
            dialog.setItems(models);
            dialog.open();
        }
    }

    /**
     * The model for the task without asking, for a caller with no screen (the HTTP API): the one the settings name, else
     * the only model of the user; null when the user has none or would have to pick one.
     */
    public AI choose(ModelTask task) throws Exception {
        List<AI> models = aiService.findAllForUser();
        AI preferred = findPreferred(task, models);
        if (preferred != null) {
            return preferred;
        }
        return models.size() == 1 ? models.getFirst() : null;
    }

    /**
     * The model the settings name for the task (of the profile of the session, then of the user), null when none of
     * them is set or among the models the user can use.
     */
    private AI findPreferred(ModelTask task, List<AI> models) throws Exception {
        List<String> candidates = new ArrayList<>();
        if (currentLanguage != null && currentLanguage.getId() != null) {
            Language profile = languageService.find(currentLanguage.getId());
            if (profile != null) {
                candidates.add(profile.getTaskModel(task));
                candidates.add(profile.getModel());
            }
        }
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        candidates.add(setting.getTaskModel(task));
        for (String uuid : candidates) {
            AI model = uuid == null ? null
                    : models.stream().filter(ai -> uuid.equals(ai.getUuid())).findFirst().orElse(null);
            if (model != null) {
                return model;
            }
        }
        Long id = setting.getDefaultModel();
        return id == null ? null : models.stream().filter(model -> id.equals(model.getId())).findFirst().orElse(null);
    }
}
