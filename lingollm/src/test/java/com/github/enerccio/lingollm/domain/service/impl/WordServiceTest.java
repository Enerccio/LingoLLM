package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JapaneseWord;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JlptWords;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The words of a learner are the static data of the language with the stored ones in their place.
 */
class WordServiceTest extends LingoLLMTestBase {

    @Autowired
    private WordService wordService;

    @Autowired
    private LanguageService languageService;

    private Language language;

    @BeforeEach
    void profile() throws Exception {
        login();
        Language l = new Language();
        l.setLanguage(Languages.JAPANESE);
        language = languageService.save(l);
    }

    private List<Word> words(int count) {
        return JlptWords.getInstance().all().stream().limit(count).map(JapaneseWord::of).toList();
    }

    private Word word(String expression, String reading) {
        return JapaneseWord.of(JlptWords.getInstance().find(expression, reading).orElseThrow());
    }

    private Word store(Word word, SrsLevel level) throws Exception {
        word.setLanguage(language);
        word.setSrsLevel(level);
        return wordService.save(word);
    }

    @Test
    void storedWordsReplaceTheirDefaults() throws Exception {
        List<Word> defaults = words(5);
        Word stored = store(words(5).get(2), SrsLevel.MASTER);

        List<Word> words = wordService.withStored(language, defaults);

        assertThat(words).extracting(Word::getName).containsExactlyElementsOf(defaults.stream().map(Word::getName).toList());
        assertThat(words.get(2).getId()).isEqualTo(stored.getId());
        assertThat(words.get(2).getSrsLevel()).isEqualTo(SrsLevel.MASTER);
        assertThat(words).filteredOn(Word::isStored).hasSize(1);
    }

    @Test
    void aWordIsItsNameWithItsReading() throws Exception {
        Word ashita = word("明日", "あした");
        Word asu = word("明日", "あす");
        assertThat(ashita).isNotEqualTo(asu);

        store(word("明日", "あす"), SrsLevel.GURU_1);

        List<Word> words = wordService.withStored(language, List.of(ashita, asu));
        assertThat(words.get(0).isStored()).isFalse();
        assertThat(words.get(1).isStored()).isTrue();
        assertThat(wordService.findByNames(language, List.of("明日"))).hasSize(1);
    }

    @Test
    void wordsBelongToTheirProfile() throws Exception {
        store(words(1).getFirst(), SrsLevel.BURNED);
        Language other = languageService.save(new Language());

        assertThat(wordService.withStored(other, words(1)).getFirst().isStored()).isFalse();
        assertThat(wordService.findBySrsLevel(language, SrsLevel.BURNED)).hasSize(1);
        assertThat(wordService.findBySrsLevel(other, SrsLevel.BURNED)).isEmpty();
    }

    @Test
    void setSrsLevelStoresOnlyChangedWords() throws Exception {
        List<Word> defaults = words(3);

        assertThat(wordService.setSrsLevel(language, defaults, SrsLevel.NONE)).isZero();
        assertThat(wordService.withStored(language, words(3))).noneMatch(Word::isStored);

        assertThat(wordService.setSrsLevel(language, words(3), SrsLevel.APPRENTICE_1)).isEqualTo(3);
        List<Word> stored = wordService.withStored(language, words(3));
        assertThat(stored).allMatch(Word::isStored);
        assertThat(stored).allMatch(w -> w.getSrsLevel() == SrsLevel.APPRENTICE_1);
        assertThat(stored.getFirst().getMeanings()).isNotEmpty();

        assertThat(wordService.setSrsLevel(language, stored, SrsLevel.APPRENTICE_1)).isZero();
    }

    @Test
    void resetRemovesTheStoredWord() throws Exception {
        Word stored = store(words(1).getFirst(), SrsLevel.GURU_2);

        wordService.reset(stored);

        assertThat(wordService.find(stored.getId())).isNull();
        assertThat(wordService.withStored(language, words(1)).getFirst().isStored()).isFalse();
    }

    @Test
    void deletingTheProfileDeletesItsWords() throws Exception {
        Word stored = store(words(1).getFirst(), SrsLevel.GURU_2);

        languageService.delete(languageService.find(language.getId()), false);

        assertThat(wordService.find(stored.getId()).isDeleted()).isTrue();
    }
}
