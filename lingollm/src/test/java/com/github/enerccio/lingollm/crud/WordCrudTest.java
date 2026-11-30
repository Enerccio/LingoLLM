package com.github.enerccio.lingollm.crud;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JapaneseWord;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JlptLevel;
import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WordCrudTest extends ExtendableCrudContract<Word> {

    @Autowired
    private WordService wordService;

    @Autowired
    private LanguageService languageService;

    @Override
    protected OwnedService<Word, ?> service() {
        return wordService;
    }

    @Override
    protected Word newEntity() throws Exception {
        Language language = new Language();
        language.setLanguage(Languages.JAPANESE);
        language.setNameOverride(uniqueName("japanese"));
        Word word = new Word();
        word.setLanguage(languageService.save(language));
        word.setName("足");
        word.setReading("あし");
        word.setMeanings(List.of("foot", "leg"));
        word.setLevel(CEFR.A1);
        JapaneseWord.setForms(word, List.of("脚"));
        JapaneseWord.setJlpt(word, JlptLevel.N5);
        word.setSrsLevel(SrsLevel.GURU_1);
        return word;
    }

    @Override
    protected void assertCreated(Word loaded) {
        assertThat(loaded.getName()).isEqualTo("足");
        assertThat(loaded.getReading()).isEqualTo("あし");
        assertThat(loaded.getMeanings()).containsExactly("foot", "leg");
        assertThat(loaded.getLevel()).isEqualTo(CEFR.A1);
        assertThat(JapaneseWord.getForms(loaded)).containsExactly("脚");
        assertThat(JapaneseWord.getJlpt(loaded)).contains(JlptLevel.N5);
        assertThat(loaded.getSrsLevel()).isEqualTo(SrsLevel.GURU_1);
        assertThat(loaded.getLanguage()).isNotNull();
    }

    @Override
    protected void modify(Word entity) {
        entity.setSrsLevel(SrsLevel.BURNED);
        entity.setMeanings(List.of("leg"));
    }

    @Override
    protected void assertModified(Word loaded) {
        assertThat(loaded.getSrsLevel()).isEqualTo(SrsLevel.BURNED);
        assertThat(loaded.getMeanings()).containsExactly("leg");
        assertThat(JapaneseWord.getForms(loaded)).containsExactly("脚");
    }
}
