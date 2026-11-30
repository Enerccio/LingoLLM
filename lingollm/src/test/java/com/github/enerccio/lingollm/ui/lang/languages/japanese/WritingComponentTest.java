package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.lang.languages.Japanese;
import com.vaadin.flow.component.html.Div;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Writing tab shows every character of the static data as a card, with the stored glyphs in their place.
 */
class WritingComponentTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private GlyphService glyphService;

    private Language language;

    @BeforeEach
    void profile() throws Exception {
        login();
        Language l = new Language();
        l.setLanguage(Languages.JAPANESE);
        language = languageService.save(l);
    }

    private static List<GlyphCard> cards(Div grid) {
        return grid.getChildren().map(GlyphCard.class::cast).toList();
    }

    @Test
    void everyCharacterIsACardAndStoredOnesReplaceTheirDefaults() throws Exception {
        Glyph second = KanjiGlyph.of(Joyo.getInstance().all().get(1));
        second.setLanguage(language);
        second.setSrsLevel(SrsLevel.BURNED);
        glyphService.save(second);
        JapaneseSettings.setHideBurned(language, true);
        language = languageService.save(language);

        Japanese japanese = new Japanese(Languages.JAPANESE, null);
        japanese.setLanguage(language);
        WritingComponent writing = new WritingComponent(japanese);
        writing.create();
        List<Div> grids = writing.cardGrids();

        // nothing of the kana is stored, all of them are there
        assertThat(cards(grids.get(0))).hasSize(71);
        assertThat(cards(grids.get(0))).extracting(card -> card.getGlyph().getName()).doesNotHaveDuplicates();
        assertThat(cards(grids.get(1))).hasSize(71);

        // the kanji come a page at a time
        List<GlyphCard> kanji = cards(grids.get(2));
        assertThat(kanji).hasSize(WritingComponent.PAGE_SIZE);
        assertThat(kanji.get(0).getGlyph().isStored()).isFalse();
        assertThat(kanji.get(1).getGlyph().isStored()).isTrue();
        assertThat(kanji.get(1).getGlyph().getSrsLevel()).isEqualTo(SrsLevel.BURNED);
        // its meaning is covered, the one of a kanji that is not burned is not
        assertThat(kanji.get(1).getElement().getChild(2).getClassList()).contains(LingoLLMCssStyles.CONCEALED);
        assertThat(kanji.get(0).getElement().getChild(2).getClassList()).doesNotContain(LingoLLMCssStyles.CONCEALED);
        assertThat(kanji.get(1).getElement().getChild(3).getClassList()).contains(LingoLLMCssStyles.SRS_BURNED);
    }
}
