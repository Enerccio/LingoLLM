package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.DeckCardService;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JapaneseWord;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JlptWords;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Joyo;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.KanjiGlyph;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Decks hold loose links to words and glyphs; a deck never has the same one twice, and its cards go with it.
 */
class DeckServiceTest extends LingoLLMTestBase {

    @Autowired
    private DeckService deckService;

    @Autowired
    private DeckCardService deckCardService;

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

    private Deck deck(String name) throws Exception {
        Deck deck = new Deck();
        deck.setName(name);
        deck.setLanguage(language);
        return deckService.save(deck);
    }

    private static DeckCard word(String expression, String reading) {
        return DeckCard.of(JapaneseWord.of(JlptWords.getInstance().find(expression, reading).orElseThrow()));
    }

    private static DeckCard kanji(int index) {
        return DeckCard.of(KanjiGlyph.of(Joyo.getInstance().all().get(index)));
    }

    @Test
    void cardsAreAddedOnceInOrder() throws Exception {
        Deck deck = deck("mixed");

        int added = deckCardService.addToDeck(deck, List.of(word("会う", "あう"), kanji(0), word("会う", "あう")));
        assertThat(added).isEqualTo(2);
        // the same again, and one more: only the new one
        added = deckCardService.addToDeck(deck, List.of(kanji(0), word("明日", "あした"), word("明日", "あす")));
        assertThat(added).isEqualTo(2);

        List<DeckCard> cards = deckCardService.findByDeck(deck);
        assertThat(cards).extracting(DeckCard::getName).containsExactly("会う", Joyo.getInstance().all().get(0).kanji(),
                "明日", "明日");
        assertThat(cards).extracting(DeckCard::getReading).containsExactly("あう", null, "あした", "あす");
        assertThat(cards).extracting(DeckCard::getOrdinal).containsExactly(0, 1, 2, 3);
        assertThat(cards).allSatisfy(card -> assertThat(card.getLanguage().getId()).isEqualTo(language.getId()));
        assertThat(deckCardService.countByDeck(language)).containsEntry(deck.getId(), 4);
    }

    @Test
    void theCardOfAWordIsItsNameWithItsReading() {
        Word word = new Word();
        word.setName("明日");
        word.setReading("あす");
        assertThat(DeckCard.key(word)).isEqualTo(word("明日", "あす").getKey());
        assertThat(DeckCard.key(word)).isNotEqualTo(word("明日", "あした").getKey());
    }

    @Test
    void deletingADeckDeletesItsCards() throws Exception {
        Deck soft = deck("soft");
        deckCardService.addToDeck(soft, List.of(kanji(0), kanji(1)));
        Deck hard = deck("hard");
        deckCardService.addToDeck(hard, List.of(kanji(0)));
        DeckCard hardCard = deckCardService.findByDeck(hard).getFirst();

        deckService.delete(deckService.find(soft.getId()), false);
        deckService.delete(deckService.find(hard.getId()), true);

        assertThat(deckCardService.findByDeck(soft)).isEmpty();
        assertThat(deckCardService.findAllForUser(language)).isEmpty();
        assertThat(deckCardService.find(hardCard.getId())).isNull();
        assertThat(deckCardService.countByDeck(language)).isEmpty();
    }

    @Test
    void deletingTheProfileDeletesItsDecks() throws Exception {
        Deck deck = deck("kanji");
        deckCardService.addToDeck(deck, List.of(kanji(0)));
        DeckCard card = deckCardService.findByDeck(deck).getFirst();

        languageService.delete(languageService.find(language.getId()), false);

        assertThat(deckService.find(deck.getId()).isDeleted()).isTrue();
        assertThat(deckCardService.find(card.getId()).isDeleted()).isTrue();
    }
}
