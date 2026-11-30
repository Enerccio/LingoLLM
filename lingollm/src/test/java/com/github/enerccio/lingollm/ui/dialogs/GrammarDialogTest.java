package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The grammar dialog makes and edits grammar points; the pattern is required and unique in the profile.
 */
class GrammarDialogTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private GrammarService grammarService;

    private Language language;

    @BeforeEach
    void profile() throws Exception {
        login();
        Language l = new Language();
        l.setLanguage(Languages.JAPANESE);
        language = languageService.save(l);
    }

    @Test
    void makesAndEditsAGrammarPoint() throws Exception {
        AtomicInteger changes = new AtomicInteger();
        GrammarDialog dialog = new GrammarDialog(null, language, changes::incrementAndGet);
        dialog.create();
        dialog.patternField.setValue("  〜ている ");
        dialog.meaningField.setValue("ongoing action, state");
        dialog.levelCombo.setValue(CEFR.A2);
        dialog.examplesField.setValue("食べている\n\n  雨が降っている  \n");
        dialog.save();

        Grammar saved = grammarService.findByName(language, "〜ている").orElseThrow();
        assertThat(changes).hasValue(1);
        assertThat(saved.getLanguage().getId()).isEqualTo(language.getId());
        assertThat(saved.getMeaning()).isEqualTo("ongoing action, state");
        assertThat(saved.getReading()).isNull();
        assertThat(saved.getLevel()).isEqualTo(CEFR.A2);
        assertThat(saved.getSrsLevel()).isEqualTo(SrsLevel.NONE);
        assertThat(saved.getExamples()).containsExactly("食べている", "雨が降っている");

        GrammarDialog edit = new GrammarDialog(saved, language, changes::incrementAndGet);
        edit.create();
        assertThat(edit.examplesField.getValue()).isEqualTo("食べている\n雨が降っている");
        edit.srsCombo.setValue(SrsLevel.GURU_1);
        edit.save();
        assertThat(grammarService.find(saved.getId()).getSrsLevel()).isEqualTo(SrsLevel.GURU_1);
        assertThat(grammarService.findAllForUser(language)).hasSize(1);
    }

    @Test
    void thePatternIsRequiredAndUnique() throws Exception {
        Grammar existing = new Grammar();
        existing.setName("だ");
        existing.setLanguage(language);
        grammarService.save(existing);
        AtomicInteger changes = new AtomicInteger();

        GrammarDialog empty = new GrammarDialog(null, language, changes::incrementAndGet);
        empty.create();
        empty.save();
        assertThat(empty.patternField.isInvalid()).isTrue();

        GrammarDialog duplicate = new GrammarDialog(null, language, changes::incrementAndGet);
        duplicate.create();
        duplicate.patternField.setValue("だ");
        duplicate.save();
        assertThat(duplicate.patternField.isInvalid()).isTrue();
        assertThat(changes).hasValue(0);
        assertThat(grammarService.findAllForUser(language)).hasSize(1);

        // the same pattern in another profile is fine, and saving one under its own pattern too
        Language other = languageService.save(new Language());
        GrammarDialog elsewhere = new GrammarDialog(null, other, changes::incrementAndGet);
        elsewhere.create();
        elsewhere.patternField.setValue("だ");
        elsewhere.save();
        GrammarDialog same = new GrammarDialog(existing, language, changes::incrementAndGet);
        same.create();
        same.save();
        assertThat(changes).hasValue(2);
        assertThat(grammarService.isDuplicate(language, existing)).isFalse();
    }
}
