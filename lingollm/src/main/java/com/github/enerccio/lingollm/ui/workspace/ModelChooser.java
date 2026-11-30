package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.model.impl.settings.UserSetting;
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

import java.util.List;
import java.util.function.Consumer;

/**
 * Chooses the model that writes something (a test, a lesson): the default model of the user when they can use it, the
 * only one when there is one, else the user picks one in a list. Without any model the user is told to add one.
 */
@Configurable
public class ModelChooser {

    @Autowired
    private Localization loc;

    @Autowired
    private AIService aiService;

    @Autowired
    private SettingService settingService;

    /**
     * @param title     the title of the list to pick from
     * @param noModel   the warning when the user has no model
     * @param onChosen  gets the model (at once, or when the user picks it)
     */
    public void choose(String title, LocalizationKey noModel, Consumer<AI> onChosen) throws Exception {
        List<AI> models = aiService.findAllForUser();
        if (models.isEmpty()) {
            Notification.warning(loc.getValue(noModel));
            return;
        }
        AI preferred = findDefaultModel(models);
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
     * The default model of the user, null when they have none or it is not among the models they can use.
     */
    private AI findDefaultModel(List<AI> models) throws Exception {
        Long id = settingService.getOrCreate(UserSetting.class).getDefaultModel();
        return id == null ? null : models.stream().filter(model -> id.equals(model.getId())).findFirst().orElse(null);
    }
}
