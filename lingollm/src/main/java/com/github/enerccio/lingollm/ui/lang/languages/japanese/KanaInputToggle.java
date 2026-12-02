package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/**
 * The button at the end of a field with kana input ({@link KanaInput#apply(Component, Language)}): あ while romaji
 * become kana, A while they don't (for typing with a Japanese IME). A click turns kana input of the field on or off and
 * keeps the choice as the setting of the profile ({@code Language.kanaInput}), so the next field starts the same.
 */
// injected before the constructor, which reads the texts
@Configurable(preConstruction = true)
public class KanaInputToggle extends Button {

    @Autowired
    private Localization loc;

    @Autowired
    private LanguageService languageService;

    private final Component field;
    private final Long profileId;

    KanaInputToggle(Component field, Language profile) {
        this.field = field;
        this.profileId = profile == null ? null : profile.getId();
        addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_SMALL);
        setTooltipText(loc.getValue(LL_L.LABEL_KANA_INPUT));
        addClickListener(event -> toggle());
        show();
    }

    /** Turns kana input of the field around and keeps it in the profile. */
    void toggle() {
        boolean on = !KanaInput.isActive(field);
        KanaInput.setActive(field, on);
        show();
        if (profileId == null) {
            return;
        }
        try {
            Language profile = languageService.find(profileId);
            if (profile != null) {
                // on is stored as null, as the profile settings do
                profile.setKanaInput(on ? null : Boolean.FALSE);
                languageService.save(profile);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void show() {
        setText(KanaInput.isActive(field) ? "あ" : "A");
    }
}
