package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.ui.lang.languages.common.LanguageString;
import com.github.enerccio.lingollm.ui.lang.languages.common.LanguageStringBuilder;
import com.github.enerccio.lingollm.ui.lang.languages.common.LanguageStringMetadata;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FuriganaTest {

    @Test
    void textIsAppendedWithItsReading() {
        LanguageStringBuilder builder = LanguageString.builder();
        Furigana.append(builder, "日本語", "にほんご");
        LanguageString string = builder.append("を").build();

        List<LanguageStringMetadata> furigana = Furigana.of(string);
        assertThat(string.getRawString()).isEqualTo("日本語を");
        assertThat(furigana).hasSize(1);
        assertThat(furigana.get(0).getType()).isEqualTo(Furigana.TYPE);
        assertThat(string.textOf(furigana.get(0))).isEqualTo("日本語");
        assertThat(furigana.get(0).getValue()).isEqualTo("にほんご");
    }

    @Test
    void severalReadingsAreOrderedByPosition() {
        LanguageStringBuilder builder = LanguageString.builder().append("私は").append("学生", "x", "y");
        // added out of order, and next to metadata that is not furigana
        Furigana.annotate(builder, 2, 4, "がくせい");
        Furigana.annotate(builder, 0, 1, "わたし");
        LanguageString string = builder.build();

        List<LanguageStringMetadata> furigana = Furigana.of(string);
        assertThat(furigana).extracting(string::textOf).containsExactly("私", "学生");
        assertThat(furigana).extracting(LanguageStringMetadata::getValue).containsExactly("わたし", "がくせい");
        assertThat(string.getMetadata()).hasSize(3);
    }

    @Test
    void anyTextIsAcceptedAsTheReading() {
        LanguageStringBuilder builder = LanguageString.builder().append("日本");

        Furigana.annotate(builder, 0, 2, "nihon");
        Furigana.annotate(builder, 0, 1, "ni ほん?");
        LanguageString string = builder.build();

        assertThat(Furigana.of(string)).extracting(LanguageStringMetadata::getValue).containsExactly("ni ほん?", "nihon");
    }

    @Test
    void aReadingNeedsAPartOfTheTextAndAValue() {
        LanguageStringBuilder builder = LanguageString.builder().append("日本");

        assertThatThrownBy(() -> Furigana.annotate(builder, 0, 3, "にほん")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Furigana.annotate(builder, 0, 2, null)).isInstanceOf(IllegalArgumentException.class);
    }

    private static String ruby(String kanji, String kana) {
        return "<ruby>" + kanji + "<rp>（</rp><rt>" + kana + "</rt><rp>）</rp></ruby>";
    }

    @Test
    void readingsInBracketsBecomeRuby() {
        assertThat(Furigana.bracketsToRuby("普段（ふだん）、朝は何時（なんじ）に起（お）きますか？"))
                .isEqualTo(ruby("普段", "ふだん") + "、朝は" + ruby("何時", "なんじ") + "に" + ruby("起", "お")
                        + "きますか？");
        // ASCII brackets too, and katakana in the reading
        assertThat(Furigana.bracketsToRuby("猫(ねこ)と珈琲（コーヒー）")).isEqualTo(ruby("猫", "ねこ") + "と"
                + ruby("珈琲", "コーヒー"));
    }

    @Test
    void theReadingIsSplitOverTheKanjiOfAWordWithOkurigana() {
        assertThat(Furigana.bracketsToRuby("食べ物（たべもの）が好き"))
                .isEqualTo(ruby("食", "た") + "べ" + ruby("物", "もの") + "が好き");
        assertThat(Furigana.bracketsToRuby("起きる（おきる）")).isEqualTo(ruby("起", "お") + "きる");
        // a particle before the word is not in the reading, so it stays out
        assertThat(Furigana.bracketsToRuby("今日はいい天気（てんき）"))
                .isEqualTo("今日はいい" + ruby("天気", "てんき"));
    }

    @Test
    void otherBracketsAndCodeStayAsTheyAre() {
        assertThat(Furigana.bracketsToRuby("Japanese (日本語) is fun")).isEqualTo("Japanese (日本語) is fun");
        assertThat(Furigana.bracketsToRuby("ねこ（cat）と（ねこ）")).isEqualTo("ねこ（cat）と（ねこ）");
        assertThat(Furigana.bracketsToRuby("`猫（ねこ）` and 猫（ねこ）"))
                .isEqualTo("`猫（ねこ）` and " + ruby("猫", "ねこ"));
        assertThat(Furigana.bracketsToRuby("German text (ohne Kanji)")).isEqualTo("German text (ohne Kanji)");
        assertThat(Furigana.bracketsToRuby(null)).isNull();
    }

    @Test
    void readingsInBracketsBecomeFuriganaOfAString() {
        LanguageString string = Furigana.fromBrackets("私は食べ物（たべもの）を食（た）べます。Is it 猫（ねこ）? (yes)");
        assertThat(string.getRawString()).isEqualTo("私は食べ物を食べます。Is it 猫? (yes)");
        assertThat(Furigana.of(string)).extracting(m -> string.textOf(m), LanguageStringMetadata::getValue)
                .containsExactly(tuple("食", "た"), tuple("物", "もの"), tuple("食", "た"), tuple("猫", "ねこ"));
        // not a reading: the brackets stay
        assertThat(Furigana.fromBrackets("ねこ（cat）").getRawString()).isEqualTo("ねこ（cat）");
        assertThat(Furigana.fromBrackets("plain").getMetadata()).isEmpty();
        assertThat(Furigana.fromBrackets(null).getRawString()).isEmpty();
    }

    @Test
    void theReadingsCanBeLeftOut() {
        assertThat(Furigana.withoutReadings("私は猫（ねこ）を飼（か）っています。")).isEqualTo("私は猫を飼っています。");
        assertThat(Furigana.withoutReadings(null)).isNull();
    }
}
