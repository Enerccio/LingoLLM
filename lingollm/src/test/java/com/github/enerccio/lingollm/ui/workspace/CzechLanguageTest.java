package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.LanguageDefaults;
import com.github.enerccio.lingollm.ui.lang.languages.Czech;
import com.github.enerccio.llm.commons.loc.Localization;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** Czech is a learnable language: its template makes the Czech screens with their own definition and prompts. */
class CzechLanguageTest extends LingoLLMTestBase {

    @Autowired
    private Localization loc;

    @Test
    void czechHasItsScreensDefinitionAndPrompts() {
        assertThat(loc.getValue(Languages.CZECH.getLabel())).isEqualTo("Czech");
        assertThat(Languages.CZECH.getLabel()).isEqualTo(LL_L.ENUM_LANGUAGE_CZECH);
        assertThat(Languages.CZECH.icon).contains("flag-icons-cz");

        LanguageUI ui = Languages.CZECH.create(null);
        assertThat(ui).isInstanceOf(Czech.class);
        LanguageDefinitionService definition = ((LanguageUIBase) ui).getDefinition();
        assertThat(definition.getLanguage()).isEqualTo(Languages.CZECH);
        // the same level test as the other languages without a writing system of their own
        assertThat(definition.getGaugeTestLevels()).isNotEmpty();

        LanguageDefaults defaults = Languages.CZECH.defaults;
        assertThat(defaults).isSameAs(LanguageDefaults.CZECH);
        assertThat(defaults.getFreeChatPrompt()).contains("diacritics").contains("\"ty\"");
        assertThat(defaults.getCreateTestPrompt()).contains("cases");
        assertThat(defaults.getCreateLessonPrompt()).contains("diacritics");
        assertThat(defaults.getLessonChatPrompt()).contains("diacritics");
        assertThat(defaults.getJudgeAnswersPrompt()).isNotBlank();
        assertThat(defaults.getEvaluateGradeTestPrompt()).isNotBlank();
    }
}
