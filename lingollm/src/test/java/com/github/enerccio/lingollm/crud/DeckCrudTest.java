package com.github.enerccio.lingollm.crud;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.llm.commons.crud.ExtendableCrudContract;
import com.github.enerccio.llm.commons.domain.service.OwnedService;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class DeckCrudTest extends ExtendableCrudContract<Deck> {

    @Autowired
    private DeckService deckService;

    @Autowired
    private LanguageService languageService;

    @Override
    protected OwnedService<Deck, ?> service() {
        return deckService;
    }

    @Override
    protected Deck newEntity() throws Exception {
        Language language = new Language();
        language.setLanguage(Languages.JAPANESE);
        language.setNameOverride(uniqueName("japanese"));
        Deck deck = new Deck();
        deck.setLanguage(languageService.save(language));
        deck.setName("N5 verbs");
        deck.setDescription("The verbs of the first lessons");
        return deck;
    }

    @Override
    protected void assertCreated(Deck loaded) {
        assertThat(loaded.getName()).isEqualTo("N5 verbs");
        assertThat(loaded.getDescription()).isEqualTo("The verbs of the first lessons");
        assertThat(loaded.getLanguage()).isNotNull();
    }

    @Override
    protected void modify(Deck entity) {
        entity.setName("N4 verbs");
    }

    @Override
    protected void assertModified(Deck loaded) {
        assertThat(loaded.getName()).isEqualTo("N4 verbs");
        assertThat(loaded.getDescription()).isEqualTo("The verbs of the first lessons");
    }
}
