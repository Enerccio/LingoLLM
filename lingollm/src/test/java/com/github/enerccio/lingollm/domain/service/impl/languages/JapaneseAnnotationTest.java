package com.github.enerccio.lingollm.domain.service.impl.languages;

import com.github.enerccio.lingollm.ui.lang.languages.common.LanguageString;
import com.github.enerccio.lingollm.ui.lang.languages.common.LanguageStringMetadata;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

/** The furigana pass of Japanese: the reading the model writes becomes a text with furigana ranges. */
class JapaneseAnnotationTest {

    private final JapaneseLanguageDefinitionServiceImpl japanese = new JapaneseLanguageDefinitionServiceImpl();

    private LanguageString read(String reading, String expected, Set<String> whole, List<String> problems) {
        JsonObject answer = new JsonObject();
        answer.addProperty("reading", reading);
        return japanese.readAnnotatedText(answer, expected, whole, problems);
    }

    @Test
    void onlyTextsWithKanjiNeedThePass() {
        assertThat(japanese.needsAnnotation("日本語")).isTrue();
        assertThat(japanese.needsAnnotation("ねこがいる。 Hello")).isFalse();
    }

    @Test
    void linesTheReadingUpWithTheText() {
        List<String> problems = new ArrayList<>();
        LanguageString sentence = read("おかねをたべます。", "お金を食べます。", Set.of(), problems);

        assertThat(problems).isEmpty();
        assertThat(sentence.getRawString()).isEqualTo("お金を食べます。");
        assertThat(sentence.getMetadata()).extracting(LanguageStringMetadata::getStart, LanguageStringMetadata::getEnd,
                LanguageStringMetadata::getValue).containsExactly(tuple(1, 2, "かね"), tuple(3, 4, "た"));
    }

    @Test
    void theRestOfTheTextIsAnAnchor() {
        List<String> problems = new ArrayList<>();
        LanguageString string = read("とうきょう|おおさか|きょうと|さっぽろ", "東京|大阪|京都|札幌", Set.of(), problems);

        assertThat(problems).isEmpty();
        assertThat(string.getMetadata()).extracting(LanguageStringMetadata::getStart, LanguageStringMetadata::getEnd,
                LanguageStringMetadata::getValue).containsExactly(tuple(0, 2, "とうきょう"), tuple(3, 5, "おおさか"),
                tuple(6, 8, "きょうと"), tuple(9, 11, "さっぽろ"));
    }

    @Test
    void toleratesWhatModelsWriteDifferently() {
        List<String> problems = new ArrayList<>();
        // the particles as they sound, katakana in hiragana, half width digits, spaces; kanji side by side are one run
        LanguageString string = read("おかあさん わ コンビニで 10ぷん まった。", "お母さんはこんびにで１０分待った。", Set.of(), problems);

        assertThat(problems).isEmpty();
        assertThat(string.getMetadata()).extracting(LanguageStringMetadata::getValue).containsExactly("かあ", "ぷんま");
        // English around the Japanese, the repeat mark in its run
        string = read("Choose: 「ときどき、やまださんはきます。」", "Choose: 「時々、山田さんは来ます。」", Set.of(), problems);
        assertThat(problems).isEmpty();
        assertThat(string.getMetadata()).extracting(LanguageStringMetadata::getStart, LanguageStringMetadata::getEnd,
                LanguageStringMetadata::getValue).containsExactly(tuple(9, 11, "ときどき"), tuple(12, 14, "やまだ"), tuple(17, 18, "き"));
    }

    @Test
    void anAmbiguousReadingGivesEveryKanjiAbout2Kana() {
        List<String> problems = new ArrayList<>();
        // 今日中 could be きょうじゅ + う..., the kana of the runs decide
        LanguageString string = read("きょうはきょうじゅうに", "今日は今日中に", Set.of(), problems);

        assertThat(problems).isEmpty();
        assertThat(string.getMetadata()).extracting(LanguageStringMetadata::getValue).containsExactly("きょう", "きょうじゅう");
        // a particle matched by its sound is the last resort: を is を here, not the お of おこなう
        string = read("しんさをおこなう", "審査を行う", Set.of(), problems);
        assertThat(problems).isEmpty();
        assertThat(string.getMetadata()).extracting(LanguageStringMetadata::getValue).containsExactly("しんさ", "おこな");
    }

    @Test
    void namesWhereTheReadingStopsFitting() {
        List<String> problems = new ArrayList<>();
        assertThat(read("にほんごをよむ", "日本語を本で読む", Set.of(), problems)).isNull();
        assertThat(problems).hasSize(1).first().asString().contains("does not fit").contains("after \"日本語を本\"")
                .contains("the reading has \"ほんごをよむ\" there");
        problems.clear();
        // a kanji left in the reading is no kana
        assertThat(read("日本ごをよむ", "日本語を読む", Set.of(), problems)).isNull();
        assertThat(problems).hasSize(1).first().asString().contains("at its start");
        problems.clear();
        assertThat(read("ねこですよ", "猫です", Set.of(), problems)).isNull();
        assertThat(problems).hasSize(1).first().asString().contains("longer than the text");
    }

    @Test
    void refusesWhatIsNotAReading() {
        List<String> problems = new ArrayList<>();
        assertThat(japanese.readAnnotatedText(JsonParser.parseString("{\"nothing\": 1}"), "猫", Set.of(), problems)).isNull();
        assertThat(read(" ", "猫", Set.of(), problems)).isNull();
        assertThat(problems).containsExactly("no reading", "no reading");
    }

    @Test
    void aTargetWordIsOneRunWithKanaInsideToo() {
        List<String> problems = new ArrayList<>();
        assertThat(read("たべものです", "食べ物です", Set.of(), problems).getMetadata())
                .extracting(LanguageStringMetadata::getValue).containsExactly("た", "もの");
        assertThat(read("たべものです", "食べ物です", Set.of("食べ物"), problems).getMetadata())
                .extracting(LanguageStringMetadata::getStart, LanguageStringMetadata::getEnd, LanguageStringMetadata::getValue)
                .containsExactly(tuple(0, 3, "たべもの"));
        // okurigana at the end stay out of it
        assertThat(read("たべる", "食べる", Set.of("食べる"), problems).getMetadata())
                .extracting(LanguageStringMetadata::getEnd, LanguageStringMetadata::getValue).containsExactly(tuple(1, "た"));
        assertThat(problems).isEmpty();
    }

    @Test
    void theTargetsAreTheTargetKanjiOfTheQuestions() {
        JsonArray questions = JsonParser.parseString("""
                [{"type": "KanjiReadingHandler", "targetKanji": "天気"}, {"type": "X"}, {"targetKanji": "ねこ"}]""").getAsJsonArray();

        assertThat(japanese.wholeWords(questions)).containsExactly("天気");
    }
}
