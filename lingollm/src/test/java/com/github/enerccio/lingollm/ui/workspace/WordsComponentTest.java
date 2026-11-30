package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.languages.Japanese;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The Words tab shows the default words with the stored ones and the learner's own, and filters them. */
class WordsComponentTest extends LingoLLMTestBase {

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
        l.setLanguage(Languages.JAPANESE);
        l.setUserGrade(CEFR.A1);
        language = languageService.save(l);
    }

    @AfterEach
    void noUi() {
        UI.setCurrent(null);
    }

    @Test
    void wordsAreListedAndFiltered() throws Exception {
        Japanese japanese = new Japanese(Languages.JAPANESE, null);
        japanese.setLanguage(language);
        Word neko = japanese.getDefaultWords().stream()
                .filter(word -> word.getName().equals("猫") && word.getReading().equals("ねこ")).findFirst().orElseThrow();
        neko.setLanguage(language);
        neko.setSrsLevel(SrsLevel.GURU_1);
        wordService.save(neko);
        Word own = new Word();
        own.setLanguage(language);
        own.setName("ニャンコ");
        own.setReading("");
        own.setMeanings(List.of("kitty"));
        own.setSrsLevel(SrsLevel.APPRENTICE_1);
        wordService.save(own);

        WordsComponent tab = new WordsComponent(japanese);
        tab.create();
        List<Word> all = tab.shown();
        assertThat(all).hasSize(japanese.getDefaultWords().stream().map(Word::getKey).distinct().toList().size() + 1);
        // easiest first, the learner's own word without a level last
        assertThat(all.getFirst().getLevel()).isEqualTo(CEFR.A1);
        assertThat(all.getLast().getName()).isEqualTo("ニャンコ");

        tab.filter("", null, true);
        assertThat(tab.shown()).extracting(Word::getName).containsExactlyInAnyOrder("猫", "ニャンコ");
        assertThat(tab.shown()).filteredOn(word -> word.getName().equals("猫"))
                .allSatisfy(word -> assertThat(word.isStored()).isTrue());

        tab.filter("kitty", null, false);
        assertThat(tab.shown()).extracting(Word::getName).containsExactly("ニャンコ");
        tab.filter("ねこ", CEFR.A1, false);
        assertThat(tab.shown()).extracting(Word::getName).contains("猫").allMatch(name -> !name.equals("ニャンコ"));
    }
}
