package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.model.TranslationSentence;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.TranslationService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.dialogs.TranslationDialog;
import com.github.enerccio.lingollm.ui.lang.languages.German;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Translations tab lists the exercises with their sentences and progress; the dialog keeps the answers as they are
 * written and opens again at the first sentence without one.
 */
class TranslationsComponentTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private TranslationService translationService;

    private Language language;
    // the current UI is held weakly
    private UI ui;

    @BeforeEach
    void profile() throws Exception {
        login();
        ui = new UI();
        UI.setCurrent(ui);
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        l.setUserGrade(CEFR.A2);
        language = languageService.save(l);
    }

    @AfterEach
    void noUi() {
        UI.setCurrent(null);
    }

    private Translation exercise(String topic, int count) throws Exception {
        Translation translation = new Translation();
        translation.setLanguage(language);
        translation.setTopic(topic);
        translation.setLevel(CEFR.A2);
        List<TranslationSentence> sentences = new java.util.ArrayList<>();
        for (int i = 0; i < count; i++) {
            sentences.add(TranslationSentence.of("Sentence " + i + ".", "Satz " + i + "."));
        }
        translation.setSentences(sentences);
        return translationService.save(translation);
    }

    @Test
    void exercisesAreListedWithTheirProgress() throws Exception {
        German german = new German(Languages.GERMAN, null);
        german.setLanguage(language);
        TranslationsComponent tab = new TranslationsComponent(german);
        tab.create();
        assertThat(tab.shown()).isEmpty();

        Translation first = exercise("Food", 3);
        Thread.sleep(5);
        Translation second = exercise("Travel", 2);
        tab.refresh();
        assertThat(tab.shown()).extracting(Translation::getTopic).containsExactly("Travel", "Food");
        assertThat(tab.progress(first)).isEqualTo("0 of 3 translated");

        Translation graded = translationService.find(second.getId());
        graded.setSentences(graded.getSentences().stream()
                .map(s -> s.withAnswer("x").graded(TestVerdict.CORRECT, null, "Fine")).toList());
        graded = translationService.save(graded);
        assertThat(tab.progress(graded)).isEqualTo("Score: 4 of 4 points");
    }

    @Test
    void answersAreSavedAndTheExerciseResumes() throws Exception {
        Translation translation = exercise("Food", 3);
        TranslationDialog dialog = new TranslationDialog(translation, () -> {
        });
        dialog.create();
        assertThat(dialog.index()).isZero();
        dialog.type("Satz null.");
        dialog.move(1);
        dialog.type("Satz eins.");
        // moving keeps the answers, so does closing
        assertThat(translationService.find(translation.getId()).getAnswered()).isEqualTo(1);
        dialog.saveAndClose();
        assertThat(translationService.find(translation.getId()).getAnswered()).isEqualTo(2);

        TranslationDialog again = new TranslationDialog(translationService.find(translation.getId()), () -> {
        });
        again.create();
        assertThat(again.index()).isEqualTo(2);
        assertThat(again.translation().getSentences().get(1).answer()).isEqualTo("Satz eins.");
    }
}
