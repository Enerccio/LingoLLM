package com.github.enerccio.lingollm.crud;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.KanjiGlyph;
import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GlyphCrudTest extends ExtendableCrudContract<Glyph> {

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private LanguageService languageService;

    @Override
    protected OwnedService<Glyph, ?> service() {
        return glyphService;
    }

    @Override
    protected Glyph newEntity() throws Exception {
        Language language = new Language();
        language.setLanguage(Languages.JAPANESE);
        language.setNameOverride(uniqueName("japanese"));
        Glyph glyph = new Glyph();
        glyph.setLanguage(languageService.save(language));
        glyph.setScript(GlyphScript.KANJI);
        glyph.setName("日");
        glyph.setReading("ニチ");
        KanjiGlyph.setMeanings(glyph, List.of("day", "sun"));
        glyph.setSrsLevel(SrsLevel.GURU_1);
        return glyph;
    }

    @Override
    protected void assertCreated(Glyph loaded) {
        assertThat(loaded.getName()).isEqualTo("日");
        assertThat(loaded.getScript()).isEqualTo(GlyphScript.KANJI);
        assertThat(loaded.getReading()).isEqualTo("ニチ");
        assertThat(KanjiGlyph.getMeanings(loaded)).containsExactly("day", "sun");
        assertThat(loaded.getSrsLevel()).isEqualTo(SrsLevel.GURU_1);
        assertThat(loaded.getLanguage()).isNotNull();
    }

    @Override
    protected void modify(Glyph entity) {
        entity.setSrsLevel(SrsLevel.BURNED);
        KanjiGlyph.setWords(entity, List.of("日本"));
    }

    @Override
    protected void assertModified(Glyph loaded) {
        assertThat(loaded.getSrsLevel()).isEqualTo(SrsLevel.BURNED);
        assertThat(KanjiGlyph.getWords(loaded)).containsExactly("日本");
        assertThat(KanjiGlyph.getMeanings(loaded)).containsExactly("day", "sun");
    }
}
