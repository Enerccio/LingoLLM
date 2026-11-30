package com.github.enerccio.lingollm.crud;

import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.DeckCardService;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class DeckCardCrudTest extends ExtendableCrudContract<DeckCard> {

    @Autowired
    private DeckCardService deckCardService;

    @Autowired
    private DeckService deckService;

    @Autowired
    private LanguageService languageService;

    @Override
    protected OwnedService<DeckCard, ?> service() {
        return deckCardService;
    }

    @Override
    protected DeckCard newEntity() throws Exception {
        Language language = new Language();
        language.setLanguage(Languages.JAPANESE);
        language.setNameOverride(uniqueName("japanese"));
        language = languageService.save(language);
        Deck deck = new Deck();
        deck.setLanguage(language);
        deck.setName("kanji");
        deck = deckService.save(deck);

        Glyph glyph = new Glyph();
        glyph.setScript(GlyphScript.KANJI);
        glyph.setName("日");
        DeckCard card = DeckCard.of(glyph);
        card.setParentDeck(deck);
        card.setLanguage(language);
        card.setOrdinal(3);
        return card;
    }

    @Override
    protected void assertCreated(DeckCard loaded) {
        assertThat(loaded.getType()).isEqualTo(DeckCardType.GLYPH);
        assertThat(loaded.getScript()).isEqualTo(GlyphScript.KANJI);
        assertThat(loaded.getName()).isEqualTo("日");
        assertThat(loaded.getReading()).isNull();
        assertThat(loaded.getOrdinal()).isEqualTo(3);
        assertThat(loaded.getParentDeck()).isNotNull();
    }

    @Override
    protected void modify(DeckCard entity) {
        entity.setOrdinal(5);
    }

    @Override
    protected void assertModified(DeckCard loaded) {
        assertThat(loaded.getOrdinal()).isEqualTo(5);
        assertThat(loaded.getName()).isEqualTo("日");
    }
}
