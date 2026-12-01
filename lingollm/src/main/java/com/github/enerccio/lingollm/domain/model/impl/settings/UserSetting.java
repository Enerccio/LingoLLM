package com.github.enerccio.lingollm.domain.model.impl.settings;

import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.llm.commons.domain.model.impl.settings.BaseUserSetting;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.Transient;

/**
 * The settings of a LingoLLM user, on top of the platform's ({@link BaseUserSetting}: default model and protocol, theme,
 * language of the interface). {@code SettingService} creates it ({@code userSettingClass} in
 * {@code services-config.xml}). Fields are extended attributes, so adding one needs no migration.
 * <p>
 * The discriminator must be the simple class name: {@code Setting} writes {@code getClass().getSimpleName()} into
 * {@code DTYPE}.
 */
@Entity
@DiscriminatorValue("UserSetting")
public class UserSetting extends BaseUserSetting {

    /**
     * The language profile the workspace was on when the user left, opened again at the next login. Null until the
     * user creates the first profile.
     */
    @ExtendedAttribute
    @Transient
    @CleanupReference(value = Policy.WEAK, target = Language.class)
    private Long lastLanguage;

    /**
     * Whether the Study tab shows a failed card again in the same session until it passes, for the decks and profiles
     * that do not say; {@code null} is yes.
     */
    @ExtendedAttribute
    @Transient
    private Boolean studyRepeatFailed;

    public Boolean getStudyRepeatFailed() {
        return studyRepeatFailed;
    }

    public void setStudyRepeatFailed(Boolean studyRepeatFailed) {
        this.studyRepeatFailed = studyRepeatFailed;
    }

    public Long getLastLanguage() {
        return lastLanguage;
    }

    public void setLastLanguage(Long lastLanguage) {
        this.lastLanguage = lastLanguage;
    }

}
