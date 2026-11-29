package com.github.enerccio.lingollm.loc;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.settings.UserSetting;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * LingoLLM's texts ({@link LL_L}) on top of the platform's ({@link L}); how bundles are picked and fall back is the
 * platform's and tested there.
 */
class LocalizationTest extends LingoLLMTestBase {

    @Autowired
    private Localization loc;

    @Autowired
    private SettingService settingService;

    @Test
    void textsOfBothLayers() {
        assertEquals("Language learning app with LLM", loc.getValue(LL_L.LABEL_APP_DESC));
        assertNotNull(loc.getValue(L.LABEL_LOGIN));
    }

    @Test
    void allKeysHaveEnglishText() {
        LingoLLMLocalizationBundleEN en = new LingoLLMLocalizationBundleEN();
        for (LL_L key : LL_L.values()) {
            assertNotNull(en.getValue(key), key.name());
        }
    }

    @Test
    void userSettingsAreLingoLLMs() throws Exception {
        login();
        assertEquals(UserSetting.class, settingService.getUserSettingClass());
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        assertNull(setting.getLanguage());
        setting.setLanguage("cs");
        settingService.save(setting);

        assertEquals("cs", settingService.getOrCreate(UserSetting.class).getLanguage());
    }

    @Test
    void everyCefrLevelHasALocalizedName() {
        for (CEFR level : CEFR.values()) {
            assertTrue(loc.getValue(level.getLabel()).startsWith(level.name()), level.name());
        }
    }

    @Test
    void everyLanguageHasALocalizedName() {
        for (Languages language : Languages.values()) {
            assertNotNull(loc.getValue(language.getLabel()), language.name());
        }
    }

    @Test
    void entitiesHaveNames() {
        assertEquals(loc.getValue(LL_L.LABEL_LANGUAGE_PROFILE), loc.localizeDomainObject(Language.class));
        assertEquals(loc.getValue(LL_L.LABEL_FREE_CHAT), loc.localizeDomainObject(FreeChat.class));
    }
}
