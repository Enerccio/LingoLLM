package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.languages.German;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Grammar tab lists the grammar points of the profile, easiest first, and filters them.
 */
class GrammarComponentTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private GrammarService grammarService;

    private Language language;

    @BeforeEach
    void profile() throws Exception {
        login();
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        language = languageService.save(l);
    }

    private void grammar(String name, String meaning, CEFR level, Language in) throws Exception {
        Grammar grammar = new Grammar();
        grammar.setName(name);
        grammar.setMeaning(meaning);
        grammar.setLevel(level);
        grammar.setLanguage(in);
        grammarService.save(grammar);
    }

    @Test
    void listsAndFiltersTheGrammarOfTheProfile() throws Exception {
        grammar("Konjunktiv II", "unreal conditions", CEFR.B1, language);
        grammar("Perfekt", "past, spoken", CEFR.A2, language);
        grammar("Plusquamperfekt", "past before the past", null, language);
        grammar("Passiv", "passive voice", CEFR.B1, languageService.save(new Language()));

        German german = new German(Languages.GERMAN, null);
        german.setLanguage(language);
        GrammarComponent tab = new GrammarComponent(german);
        tab.create();

        assertThat(tab.shown()).extracting(Grammar::getName)
                .containsExactly("Perfekt", "Konjunktiv II", "Plusquamperfekt");
        tab.filter("PAST");
        assertThat(tab.shown()).extracting(Grammar::getName).containsExactly("Perfekt", "Plusquamperfekt");

        // a new one shows after a refresh, still filtered
        grammar("Präteritum", "past, written", CEFR.A2, language);
        tab.refresh();
        assertThat(tab.shown()).extracting(Grammar::getName).containsExactly("Perfekt", "Präteritum", "Plusquamperfekt");
    }

    @Test
    void theGrammarWithoutADefinitionIsFilteredAndWrittenByTheRun() throws Exception {
        grammar("Perfekt", "past, spoken", CEFR.A2, language);
        grammar("Passiv", "passive voice", CEFR.B1, language);
        Grammar defined = grammarService.findByName(language, "Perfekt").orElseThrow();
        defined.setExplanation("## Perfekt\n\nhaben/sein + Partizip II");
        grammarService.save(defined);

        German german = new German(Languages.GERMAN, null);
        german.setLanguage(language);
        GrammarComponent tab = new GrammarComponent(german);
        tab.create();
        tab.setNoDefinition(true);
        assertThat(tab.shown()).extracting(Grammar::getName).containsExactly("Passiv");
        // the run for the definitions takes the same ones
        assertThat(tab.lacking(GrammarComponent.Missing.DEFINITIONS)).extracting(Grammar::getName)
                .containsExactly("Passiv");
        tab.setNoDefinition(false);
        assertThat(tab.shown()).hasSize(2);
    }

    @Test
    void deletingTheProfileDeletesItsGrammar() throws Exception {
        grammar("Perfekt", "past, spoken", CEFR.A2, language);
        Grammar perfekt = grammarService.findByName(language, " Perfekt ").orElseThrow();

        languageService.delete(languageService.find(language.getId()), false);

        assertThat(grammarService.find(perfekt.getId()).isDeleted()).isTrue();
    }
}
