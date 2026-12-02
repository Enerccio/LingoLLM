package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.loc.Localization;
import com.vaadin.flow.component.html.Span;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The setting of a Japanese profile that shows the on'yomi in hiragana: only how they are shown, they stay katakana.
 */
class OnyomiHiraganaTest extends LingoLLMTestBase {

    @Autowired
    private Localization loc;

    @BeforeEach
    void user() throws Exception {
        login();
    }

    @Test
    void kanaTurnBothWaysAndTheRestStays() {
        assertThat(Kana.toHiragana("ガク・ショウ ー a漢")).isEqualTo("がく・しょう ー a漢");
        assertThat(Kana.toKatakana("がく・しょう ー a漢")).isEqualTo("ガク・ショウ ー a漢");
        assertThat(Kana.toHiragana("ヴァ")).isEqualTo("ゔぁ");
        assertThat(Kana.toKatakana(null)).isNull();
    }

    @Test
    void aKanjiShowsItsOnReadingsInHiraganaOnlyWhenAsked() {
        Glyph kanji = new Glyph();
        kanji.setScript(GlyphScript.KANJI);
        kanji.setName("学");
        KanjiGlyph.setOn(kanji, List.of("ガク"));
        KanjiGlyph.setKun(kanji, List.of("まな.ぶ"));
        kanji.setReading("ガク");

        assertThat(KanjiGlyph.getOn(kanji, true)).containsExactly("がく");
        assertThat(KanjiGlyph.getOn(kanji, false)).containsExactly("ガク");
        assertThat(KanjiGlyph.getOn(kanji)).as("stored as katakana").containsExactly("ガク");
        assertThat(KanjiGlyph.shownReading(kanji, true)).isEqualTo("がく");
        assertThat(KanjiGlyph.shownReading(kanji, false)).isEqualTo("ガク");

        // a katakana glyph is katakana, whatever the setting
        Glyph ka = new Glyph();
        ka.setScript(GlyphScript.KATAKANA);
        ka.setName("カ");
        ka.setReading("カ");
        assertThat(KanjiGlyph.shownReading(ka, true)).isEqualTo("カ");

        GlyphCard shown = new GlyphCard(loc, kanji, false, true, () -> {
        }, () -> {
        });
        assertThat(((Span) shown.getChildren().toList().get(1)).getText()).isEqualTo("がく・まな.ぶ");
        assertThat(shown.getElement().getAttribute("title")).contains("がく").doesNotContain("ガク");
        GlyphCard stored = new GlyphCard(loc, kanji, false, false, () -> {
        }, () -> {
        });
        assertThat(((Span) stored.getChildren().toList().get(1)).getText()).isEqualTo("ガク・まな.ぶ");
    }

    @Test
    void aReadingTypedInHiraganaGoesBackToTheOnReadingItIs() {
        List<String> on = List.of("ガク", "ショウ");
        assertThat(KanjiGlyph.storedReading("しょう", on)).isEqualTo("ショウ");
        assertThat(KanjiGlyph.storedReading("ガク", on)).isEqualTo("ガク");
        assertThat(KanjiGlyph.storedReading("まなぶ", on)).as("a kun reading stays").isEqualTo("まなぶ");
        assertThat(KanjiGlyph.storedReading(null, on)).isNull();
    }
}
