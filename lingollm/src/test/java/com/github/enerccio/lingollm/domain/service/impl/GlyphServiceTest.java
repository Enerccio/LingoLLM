package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Joyo;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Kana;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.KanjiGlyph;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The glyphs of a learner are the static data of the language with the stored ones in their place.
 */
class GlyphServiceTest extends LingoLLMTestBase {

    @Autowired
    private GlyphService glyphService;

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

    private List<Glyph> joyo(int count) {
        return Joyo.getInstance().all().stream().limit(count).map(KanjiGlyph::of).toList();
    }

    private Glyph store(Glyph glyph, SrsLevel level) throws Exception {
        glyph.setLanguage(language);
        glyph.setSrsLevel(level);
        return glyphService.save(glyph);
    }

    @Test
    void theDefaultsComeFromTheStaticData() {
        Glyph first = KanjiGlyph.of(Joyo.getInstance().all().getFirst());
        assertThat(first.isStored()).isFalse();
        assertThat(first.getSrsLevel()).isEqualTo(SrsLevel.NONE);
        assertThat(KanjiGlyph.getMeanings(first)).isNotEmpty();
        assertThat(first.getReading()).isNotBlank();

        assertThat(Kana.of(GlyphScript.HIRAGANA)).hasSize(71);
        assertThat(Kana.of(GlyphScript.KATAKANA)).hasSize(71);
        assertThat(Kana.of(GlyphScript.KATAKANA).getFirst().kana()).isEqualTo("ア");
        assertThat(Kana.of(GlyphScript.KATAKANA)).extracting(Kana.KanaDef::kana).contains("ン", "ヲ", "ポ");
    }

    @Test
    void storedGlyphsReplaceTheirDefaults() throws Exception {
        List<Glyph> defaults = joyo(5);
        Glyph stored = store(KanjiGlyph.of(Joyo.getInstance().all().get(2)), SrsLevel.MASTER);

        List<Glyph> glyphs = glyphService.withStored(language, GlyphScript.KANJI, defaults);

        assertThat(glyphs).extracting(Glyph::getName).containsExactlyElementsOf(defaults.stream().map(Glyph::getName).toList());
        assertThat(glyphs.get(2).getId()).isEqualTo(stored.getId());
        assertThat(glyphs.get(2).getSrsLevel()).isEqualTo(SrsLevel.MASTER);
        assertThat(glyphs).filteredOn(Glyph::isStored).hasSize(1);
    }

    @Test
    void glyphsBelongToTheirProfileAndScript() throws Exception {
        Glyph kanji = joyo(1).getFirst();
        store(kanji, SrsLevel.BURNED);
        Language other = languageService.save(new Language());

        assertThat(glyphService.withStored(other, GlyphScript.KANJI, joyo(1)).getFirst().isStored()).isFalse();
        assertThat(glyphService.burned(language, GlyphScript.KANJI)).containsExactly(kanji.getName());
        assertThat(glyphService.burned(language, GlyphScript.HIRAGANA)).isEmpty();
        assertThat(glyphService.burned(other, GlyphScript.KANJI)).isEmpty();
    }

    @Test
    void resetRemovesTheStoredGlyph() throws Exception {
        Glyph stored = store(joyo(1).getFirst(), SrsLevel.GURU_2);

        glyphService.reset(stored);

        assertThat(glyphService.find(stored.getId())).isNull();
        assertThat(glyphService.withStored(language, GlyphScript.KANJI, joyo(1)).getFirst().isStored()).isFalse();
    }

    @Test
    void deletingTheProfileDeletesItsGlyphs() throws Exception {
        Glyph stored = store(joyo(1).getFirst(), SrsLevel.GURU_2);

        languageService.delete(languageService.find(language.getId()), false);

        assertThat(glyphService.find(stored.getId()).isDeleted()).isTrue();
    }

    @Test
    void defaultGlyphsAreTheirCharacters() throws Exception {
        List<Kana.KanaDef> kana = Kana.of(GlyphScript.KATAKANA);
        Glyph a = Kana.glyph(GlyphScript.KATAKANA, kana.get(0));
        Glyph i = Kana.glyph(GlyphScript.KATAKANA, kana.get(1));

        // a grid tells its rows apart by them
        assertThat(a).isNotEqualTo(i);
        assertThat(a).isEqualTo(Kana.glyph(GlyphScript.KATAKANA, kana.get(0)));
        assertThat(a).hasSameHashCodeAs(Kana.glyph(GlyphScript.KATAKANA, kana.get(0)));
        assertThat(java.util.Set.copyOf(Kana.of(GlyphScript.KATAKANA).stream()
                .map(def -> Kana.glyph(GlyphScript.KATAKANA, def)).toList())).hasSize(71);

        Glyph stored = store(Kana.glyph(GlyphScript.KATAKANA, kana.get(0)), SrsLevel.GURU_1);
        assertThat(stored).isNotEqualTo(a);
        assertThat(stored).isEqualTo(glyphService.find(stored.getId()));
    }
}
