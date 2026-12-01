package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Romaji become kana as WaniKani does it; while typing, what may still grow stays romaji.
 */
class RomajiKanaTest {

    static final String[][] CASES = {
            {"konnichiha", "こんにちは", "こんにちは"},
            {"konbanwa", "こんばんわ", "こんばんわ"},
            {"kitte", "きって", "きって"},
            {"matcha", "まっちゃ", "まっちゃ"},
            {"kyou", "きょう", "きょう"},
            {"shashin", "しゃしn", "しゃしん"},
            {"hon'ya", "ほんや", "ほんや"},
            {"honnya", "ほんにゃ", "ほんにゃ"},
            {"sonn", "そnn", "そん"},
            {"KO-HI-", "コーヒー", "コーヒー"},
            {"teiru", "ている", "ている"},
            {"tabeteru.", "たべてる。", "たべてる。"},
            {"k", "k", "k"},
            {"食べteiru", "食べている", "食べている"},
            {"xtsu", "っ", "っ"},
            {"jaa", "じゃあ", "じゃあ"},
    };

    @Test
    void romajiBecomeKana() {
        for (String[] c : CASES) {
            assertThat(RomajiKana.toKana(c[0], true)).as("typing " + c[0]).isEqualTo(c[1]);
            assertThat(RomajiKana.toKana(c[0], false)).as(c[0]).isEqualTo(c[2]);
        }
        assertThat(RomajiKana.toKana(null, false)).isNull();
    }

    @Test
    void kanaInputIsOnInAJapaneseProfileUnlessTurnedOff() {
        Language japanese = new Language();
        japanese.setLanguage(Languages.JAPANESE);
        assertThat(KanaInput.isOn(japanese)).isTrue();
        japanese.setKanaInput(false);
        assertThat(KanaInput.isOn(japanese)).isFalse();
        Language german = new Language();
        german.setLanguage(Languages.GERMAN);
        assertThat(KanaInput.isOn(german)).isFalse();
        assertThat(KanaInput.isOn(null)).isFalse();
    }
}
