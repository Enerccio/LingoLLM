package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** The word dialog stores a changed default, makes a word of the learner's own, resets and deletes. */
class WordDialogTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private WordService wordService;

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
        language = languageService.save(l);
    }

    @AfterEach
    void noUi() {
        UI.setCurrent(null);
    }

    private static Word katze() {
        Word word = new Word();
        word.setName("Katze");
        word.setReading("");
        word.setLevel(CEFR.A1);
        word.setMeanings(List.of("cat"));
        return word;
    }

    private Word stored(String name) throws Exception {
        List<Word> words = wordService.findByNames(language, List.of(name));
        return words.isEmpty() ? null : words.getFirst();
    }

    @Test
    void aDefaultIsStoredAndResetAndAnOwnWordDeleted() throws Exception {
        Set<String> defaults = Set.of(katze().getKey());
        AtomicInteger changed = new AtomicInteger();

        // a default word is stored by the first save
        WordDialog dialog = new WordDialog(katze(), language, defaults, changed::incrementAndGet);
        dialog.create();
        dialog.fill(null, null, "cat, kitty", CEFR.A1, SrsLevel.APPRENTICE_2);
        dialog.save();
        Word katze = stored("Katze");
        assertThat(katze.getMeanings()).containsExactly("cat", "kitty");
        assertThat(katze.getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_2);
        assertThat(changed.get()).isEqualTo(1);

        // a new word the profile has already (stored or default) is refused
        dialog = new WordDialog(null, language, defaults, changed::incrementAndGet);
        dialog.create();
        dialog.fill(" Katze ", "", "cat", null, SrsLevel.NONE);
        dialog.save();
        assertThat(dialog.nameError()).contains("Katze");
        assertThat(wordService.findAllForUser(language)).hasSize(1);

        // a word of the learner's own
        dialog = new WordDialog(null, language, defaults, changed::incrementAndGet);
        dialog.create();
        dialog.fill("Mieze", "", "pussycat", CEFR.B1, SrsLevel.NONE);
        dialog.save();
        Word mieze = stored("Mieze");
        assertThat(mieze.getLevel()).isEqualTo(CEFR.B1);
        assertThat(mieze.getLanguage().getId()).isEqualTo(language.getId());

        // reset goes back to the default, delete moves the own word to the trash
        new WordDialog(katze, language, defaults, changed::incrementAndGet).reset();
        assertThat(stored("Katze")).isNull();
        WordDialog own = new WordDialog(mieze, language, defaults, changed::incrementAndGet);
        own.create();
        own.delete();
        assertThat(stored("Mieze")).isNull();
        assertThat(wordService.find(mieze.getId()) == null || wordService.find(mieze.getId()).isDeleted()).isTrue();
        assertThat(changed.get()).isEqualTo(4);
    }
}
