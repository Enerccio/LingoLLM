package com.github.enerccio.lingollm.crud;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GrammarCrudTest extends ExtendableCrudContract<Grammar> {

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private LanguageService languageService;

    @Override
    protected OwnedService<Grammar, ?> service() {
        return grammarService;
    }

    @Override
    protected Grammar newEntity() throws Exception {
        Language language = new Language();
        language.setLanguage(Languages.JAPANESE);
        language.setNameOverride(uniqueName("japanese"));
        Grammar grammar = new Grammar();
        grammar.setLanguage(languageService.save(language));
        grammar.setName("当たり");
        grammar.setReading("あたり");
        grammar.setMeaning("per, each");
        grammar.setExplanation("After a counter.");
        grammar.setExamples(List.of("一人当たり三個", "  ", "一日当たり"));
        grammar.setLevel(CEFR.B1);
        grammar.setSrsLevel(SrsLevel.APPRENTICE_2);
        return grammar;
    }

    @Override
    protected void assertCreated(Grammar loaded) {
        assertThat(loaded.getName()).isEqualTo("当たり");
        assertThat(loaded.getReading()).isEqualTo("あたり");
        assertThat(loaded.getMeaning()).isEqualTo("per, each");
        assertThat(loaded.getExplanation()).isEqualTo("After a counter.");
        assertThat(loaded.getExamples()).containsExactly("一人当たり三個", "一日当たり");
        assertThat(loaded.getLevel()).isEqualTo(CEFR.B1);
        assertThat(loaded.getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_2);
        assertThat(loaded.getLanguage()).isNotNull();
    }

    @Override
    protected void modify(Grammar entity) {
        entity.setSrsLevel(SrsLevel.BURNED);
        entity.setExamples(List.of("一個当たり"));
    }

    @Override
    protected void assertModified(Grammar loaded) {
        assertThat(loaded.getSrsLevel()).isEqualTo(SrsLevel.BURNED);
        assertThat(loaded.getExamples()).containsExactly("一個当たり");
        assertThat(loaded.getMeaning()).isEqualTo("per, each");
    }
}
