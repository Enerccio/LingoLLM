package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The JLPT word lists: loaded from the classpath, looked up by form or reading, and made into default {@link Word}s.
 */
class JlptWordsTest {

    private final JlptWords words = JlptWords.getInstance();

    @Test
    void theListsAreLoaded() {
        assertThat(words.all()).hasSizeGreaterThan(7900);
        for (JlptLevel level : JlptLevel.values()) {
            assertThat(words.byLevel(level)).as("words of %s", level).hasSizeGreaterThan(600);
        }
        assertThat(words.all().getFirst().jlpt()).isEqualTo(JlptLevel.N5);
        assertThat(words.all()).allSatisfy(def -> {
            assertThat(def.forms()).isNotEmpty();
            assertThat(def.meanings()).isNotEmpty();
        });
    }

    @Test
    void wordsAreFoundByFormOrReading() {
        WordDef meet = words.lookup("会う").getFirst();
        assertThat(meet.reading()).isEqualTo("あう");
        assertThat(meet.meanings()).containsExactly("to meet", "to see");
        assertThat(meet.jlpt()).isEqualTo(JlptLevel.N5);

        assertThat(words.lookup("あう")).contains(meet);
        assertThat(words.level("会う")).contains(JlptLevel.N5);
        assertThat(words.level("現像")).contains(JlptLevel.N1);
        assertThat(words.level("存在しない言葉")).isEmpty();
        assertThat(words.lookup(null)).isEmpty();
    }

    @Test
    void variantsAreSeparateKeys() {
        // "足; 脚" is one word written two ways
        WordDef leg = words.lookup("脚").getFirst();
        assertThat(leg.forms()).containsExactly("足", "脚");
        assertThat(words.lookup("足")).contains(leg);

        // two rows with the same usual form and reading are one word
        WordDef kilo = words.find("キロ", "キロ").orElseThrow();
        assertThat(kilo.forms()).contains("キログラム", "キロメートル");
        assertThat(words.all()).filteredOn(def -> def.expression().equals("キロ")).hasSize(1);
        WordDef aru = words.find("在る", "ある").orElseThrow();
        assertThat(aru.jlpt()).isEqualTo(JlptLevel.N5);
        assertThat(aru.forms()).contains("有る");

        // the ～ of a suffix is not part of the key
        assertThat(JlptWords.normalize("～ごろ")).isEqualTo("ごろ");
        assertThat(words.lookup("ごろ")).isNotEmpty();
    }

    @Test
    void aWordReadInSeveralWaysIsFoundByItsReading() {
        // 明日 is in the lists as あした and as あす
        List<WordDef> tomorrow = words.lookup("明日");
        assertThat(tomorrow).hasSizeGreaterThan(1);
        assertThat(words.find("明日", "あす")).hasValueSatisfying(def -> assertThat(def.readings()).contains("あす"));
        assertThat(words.find("明日", "あした")).hasValueSatisfying(def -> assertThat(def.readings()).contains("あした"));
        assertThat(words.find("明日", null)).contains(tomorrow.getFirst());

        // findExact matches a form, never a reading, and needs one of the readings
        assertThat(words.findExact("明日", List.of("あす"))).hasValueSatisfying(def -> assertThat(def.readings()).contains("あす"));
        assertThat(words.findExact("明日", List.of("みょうにち"))).isEmpty();
        assertThat(words.findExact("はし", List.of("はし"))).isEmpty();
        assertThat(words.findExact("～ごろ", List.of("ごろ"))).isPresent();
    }

    @Test
    void meaningsAreSplitOutsideParentheses() {
        assertThat(JlptWords.meanings("developing (film)")).containsExactly("developing (film)");
        assertThat(JlptWords.meanings("to meet, to see")).containsExactly("to meet", "to see");
        assertThat(JlptWords.meanings("(a, b) thing, other")).containsExactly("(a, b) thing", "other");
    }

    @Test
    void jlptLevelsMapToCefr() {
        assertThat(Arrays.stream(JlptLevel.values()).map(JlptLevel::toCefr))
                .containsExactly(CEFR.A1, CEFR.A2, CEFR.B1, CEFR.B2, CEFR.C1);
    }

    @Test
    void defaultWordsComeFromTheLists() {
        Word leg = JapaneseWord.of(words.lookup("脚").getFirst());
        assertThat(leg.isStored()).isFalse();
        assertThat(leg.getName()).isEqualTo("足");
        assertThat(leg.getReading()).isEqualTo("あし");
        assertThat(JapaneseWord.getForms(leg)).containsExactly("脚");
        assertThat(JapaneseWord.getJlpt(leg)).contains(JlptLevel.N5);
        assertThat(leg.getLevel()).isEqualTo(CEFR.A1);
        assertThat(leg.getMeanings()).isNotEmpty();

        // a list (a grid) tells the defaults apart by name and reading
        List<Word> all = JapaneseWord.all();
        assertThat(Set.copyOf(all)).hasSize(all.size());
    }
}
