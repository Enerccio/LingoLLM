package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The button at the end of a field with kana input turns it off (typing with an IME) and on, and the profile keeps it.
 */
class KanaInputToggleTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @BeforeEach
    void ui() throws Exception {
        login();
        UI.setCurrent(new UI());
    }

    @AfterEach
    void noUi() {
        UI.setCurrent(null);
    }

    @Test
    void theButtonTurnsKanaInputOffAndOnAndTheProfileKeepsIt() throws Exception {
        Language japanese = new Language();
        japanese.setLanguage(Languages.JAPANESE);
        japanese = languageService.save(japanese);

        TextField field = new TextField();
        KanaInput.apply(field, japanese);
        assertThat(KanaInput.isActive(field)).isTrue();
        KanaInputToggle toggle = (KanaInputToggle) field.getSuffixComponent();
        assertThat(toggle.getText()).isEqualTo("あ");

        toggle.toggle();
        assertThat(KanaInput.isActive(field)).isFalse();
        assertThat(toggle.getText()).isEqualTo("A");
        assertThat(languageService.find(japanese.getId()).getKanaInput()).isFalse();

        // the next field starts off, as the profile now says
        TextArea next = new TextArea();
        KanaInput.apply(next, languageService.find(japanese.getId()));
        assertThat(KanaInput.isActive(next)).isFalse();
        assertThat(((KanaInputToggle) next.getSuffixComponent()).getText()).isEqualTo("A");

        toggle.toggle();
        assertThat(KanaInput.isActive(field)).isTrue();
        assertThat(languageService.find(japanese.getId()).getKanaInput()).as("on is stored as null").isNull();
    }

    @Test
    void otherLanguagesHaveNoKanaInput() throws Exception {
        Language german = new Language();
        german.setLanguage(Languages.GERMAN);
        german = languageService.save(german);
        TextField field = new TextField();
        KanaInput.apply(field, german);
        assertThat(KanaInput.isActive(field)).isFalse();
        assertThat(field.getSuffixComponent()).isNull();
    }
}
