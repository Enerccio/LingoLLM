package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.DeckCardService;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.languages.German;
import com.github.enerccio.lingollm.ui.lang.languages.Japanese;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Joyo;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.KanjiGlyph;
import com.github.enerccio.lingollm.ui.components.DirectionGroup;
import com.github.enerccio.lingollm.ui.dialogs.AddToDeckDialog;
import com.github.enerccio.lingollm.ui.workspace.DeckItems.DeckItem;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridSortOrder;
import com.vaadin.flow.data.provider.SortDirection;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Decks tab: a new deck, words, glyphs and grammar added to it as the learner has them (words and glyphs one way or
 * both), a card removed, the deck deleted; the tabs Words and Grammar add their checked rows to a deck.
 */
class DecksComponentTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private DeckService deckService;

    @Autowired
    private DeckCardService deckCardService;

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private WordService wordService;

    @Autowired
    private GrammarService grammarService;

    private Language language;
    private Japanese japanese;
    private UI ui;

    @BeforeEach
    void profile() throws Exception {
        login();
        // the notifications need a UI; the field keeps it (the current UI is only weakly referenced)
        ui = new UI();
        UI.setCurrent(ui);
        Language l = new Language();
        l.setLanguage(Languages.JAPANESE);
        language = languageService.save(l);
        japanese = new Japanese(Languages.JAPANESE, null);
        japanese.setLanguage(language);
    }

    @AfterEach
    void noUi() {
        UI.setCurrent(null);
    }

    private static <T> List<T> items(Grid<T> grid) {
        return grid.getListDataView().getItems().toList();
    }

    @Test
    void theItemsAreTheStaticDataWithTheStoredOnes() throws Exception {
        // a word WaniKani brought that the JLPT lists do not have, a kanji with a level
        Word crab = new Word();
        crab.setLanguage(language);
        crab.setName("鰐蟹");
        crab.setReading("わにがに");
        crab.setMeanings(List.of("crab"));
        crab.setSrsLevel(SrsLevel.GURU_1);
        wordService.save(crab);
        Glyph kanji = KanjiGlyph.of(Joyo.getInstance().all().get(3));
        kanji.setLanguage(language);
        kanji.setSrsLevel(SrsLevel.BURNED);
        glyphService.save(kanji);

        DeckItems deckItems = new DeckItems();
        List<DeckItem> words = deckItems.words(japanese);
        assertThat(words).hasSize(japanese.getDefaultWords().size() + 1);
        assertThat(words.getLast().text()).isEqualTo("鰐蟹");
        assertThat(words.getLast().level()).isEqualTo(SrsLevel.GURU_1);

        List<DeckItem> glyphs = deckItems.glyphs(japanese);
        assertThat(glyphs).hasSize(71 + 71 + Joyo.getInstance().all().size());
        assertThat(glyphs).filteredOn(item -> item.script() == GlyphScript.KANJI).element(3)
                .satisfies(item -> assertThat(item.level()).isEqualTo(SrsLevel.BURNED));

        // a language without static data offers nothing
        German german = new German(Languages.GERMAN, null);
        german.setLanguage(language);
        assertThat(deckItems.words(german)).hasSize(1);
        assertThat(deckItems.glyphs(german)).isEmpty();
    }

    @Test
    void aDeckIsMadeFilledAndDeleted() throws Exception {
        DecksComponent decks = new DecksComponent(japanese);
        decks.create();
        assertThat(decks.getDeckGrid()).isNull();

        decks.createDeck("  Basics ");
        Deck deck = decks.getOpenDeck();
        assertThat(deck.getName()).isEqualTo("Basics");
        assertThat(deck.getLanguage().getId()).isEqualTo(language.getId());
        assertThat(decks.getCardGrid()).isNull();

        DeckItems deckItems = decks.getDeckItems();
        List<DeckItem> words = deckItems.words(japanese).stream()
                .filter(item -> item.text().equals("会う") || item.text().equals("青")).toList();
        List<DeckItem> glyphs = deckItems.glyphs(japanese).stream()
                .filter(item -> item.text().equals("あ") || item.text().equals("日")).toList();
        decks.addItems(words, DirectionGroup.FORWARD);
        decks.addItems(glyphs, DirectionGroup.FORWARD);
        decks.addItems(words, DirectionGroup.FORWARD);

        List<DeckItem> cards = items(decks.getCardGrid());
        assertThat(cards).extracting(DeckItem::text).containsExactly("会う", "青", "あ", "日");
        assertThat(cards).extracting(DeckItem::type)
                .containsExactly(DeckCardType.WORD, DeckCardType.WORD, DeckCardType.GLYPH, DeckCardType.GLYPH);
        assertThat(cards.getFirst().meanings()).contains("to meet");
        assertThat(cards.get(3).meanings()).isNotEmpty();

        // the card shows the glyph as the learner has it now
        Glyph sun = KanjiGlyph.of(Joyo.getInstance().find("日").orElseThrow());
        sun.setLanguage(language);
        sun.setSrsLevel(SrsLevel.MASTER);
        glyphService.save(sun);
        decks.refresh();
        assertThat(items(decks.getCardGrid()).get(3).level()).isEqualTo(SrsLevel.MASTER);

        // removing a card
        deckCardService.delete(deckCardService.find(cards.get(1).card().getId()), true);
        decks.refresh();
        assertThat(items(decks.getCardGrid())).extracting(DeckItem::text).containsExactly("会う", "あ", "日");

        // the list counts the cards
        decks.showDecks();
        assertThat(items(decks.getDeckGrid())).extracting(Deck::getName).containsExactly("Basics");
        assertThat(deckCardService.countByDeck(language)).containsEntry(deck.getId(), 3);

        decks.delete(deck);
        assertThat(decks.getDeckGrid()).isNull();
        assertThat(deckService.findAllForUser(language)).isEmpty();
    }

    @Test
    void wordsGlyphsAndGrammarGoOnADeckOneWayOrBoth() throws Exception {
        Grammar point = new Grammar();
        point.setName("ている");
        point.setMeaning("ongoing action");
        point.setLanguage(language);
        grammarService.save(point);

        DecksComponent decks = new DecksComponent(japanese);
        decks.create();
        decks.createDeck("Recall");
        DeckItems deckItems = decks.getDeckItems();
        List<DeckItem> words = deckItems.words(japanese).stream().filter(item -> item.text().equals("会う")).toList();
        List<DeckItem> glyphs = deckItems.glyphs(japanese).stream().filter(item -> item.text().equals("日")).toList();
        decks.addItems(words, DirectionGroup.BOTH);
        decks.addItems(glyphs, DirectionGroup.REVERSE);
        decks.addItems(deckItems.grammar(japanese), DirectionGroup.BOTH);

        List<DeckItem> cards = items(decks.getCardGrid());
        assertThat(cards).extracting(DeckItem::text).containsExactly("会う", "会う", "日", "ている");
        assertThat(cards).extracting(DeckItem::direction).containsExactly(SrsDirection.FORWARD,
                SrsDirection.REVERSE, SrsDirection.REVERSE, SrsDirection.FORWARD);
        assertThat(cards.getLast().type()).isEqualTo(DeckCardType.GRAMMAR);
        assertThat(cards.getLast().meanings()).containsExactly("ongoing action");

        // each card shows the level of its way
        Word meet = wordService.findByNames(language, List.of("会う")).getFirst();
        meet.setSrsLevel(SrsLevel.BURNED);
        meet.setReverseSrsLevel(SrsLevel.APPRENTICE_2);
        wordService.save(meet);
        decks.refresh();
        cards = items(decks.getCardGrid());
        assertThat(cards.get(0).level()).isEqualTo(SrsLevel.BURNED);
        assertThat(cards.get(1).level()).isEqualTo(SrsLevel.APPRENTICE_2);
        assertThat(cards.get(2).level()).isEqualTo(SrsLevel.NONE);
        assertThat(glyphService.findAllForUser(language, GlyphScript.KANJI)).extracting(Glyph::getName)
                .as("the reverse card started the reviews of the glyph").containsExactly("日");
    }

    @Test
    void cardsAreSortedFilteredByDirectionAndRemovedTogether() throws Exception {
        DecksComponent decks = new DecksComponent(japanese);
        decks.create();
        decks.createDeck("Cleanup");
        DeckItems deckItems = decks.getDeckItems();
        decks.addItems(deckItems.words(japanese).stream().filter(item -> item.text().equals("会う")).toList(),
                DirectionGroup.BOTH);
        decks.addItems(deckItems.glyphs(japanese).stream()
                .filter(item -> item.text().equals("日") || item.text().equals("月")).toList(), DirectionGroup.BOTH);
        Grid<DeckItem> grid = decks.getCardGrid();
        assertThat(decks.shownCards()).hasSize(6);

        // sorted by direction: the forward cards first
        grid.sort(List.of(new GridSortOrder<>(grid.getColumnByKey("direction"), SortDirection.DESCENDING)));
        assertThat(decks.shownCards()).extracting(DeckItem::direction).containsExactly(SrsDirection.REVERSE,
                SrsDirection.REVERSE, SrsDirection.REVERSE, SrsDirection.FORWARD, SrsDirection.FORWARD,
                SrsDirection.FORWARD);

        // only the reverse cards, all selected and removed at once: the same grid, no reload
        decks.setDirectionFilter(SrsDirection.REVERSE);
        List<DeckItem> reverse = decks.shownCards();
        assertThat(reverse).hasSize(3).allMatch(item -> item.direction() == SrsDirection.REVERSE);
        reverse.forEach(grid::select);
        decks.removeCards(reverse);
        assertThat(decks.getCardGrid()).isSameAs(grid);
        assertThat(decks.shownCards()).isEmpty();
        assertThat(grid.getSelectedItems()).isEmpty();

        decks.setDirectionFilter(null);
        assertThat(decks.shownCards()).extracting(DeckItem::direction).containsOnly(SrsDirection.FORWARD).hasSize(3);
        assertThat(deckCardService.findByDeck(decks.getOpenDeck())).hasSize(3)
                .allMatch(card -> card.getDirection() == SrsDirection.FORWARD);

        // the last ones removed: the deck says it is empty
        decks.removeCards(decks.shownCards());
        assertThat(decks.getCardGrid()).isNull();
    }

    @Test
    void theWordsAndGrammarTabsAddTheCheckedRowsToADeck() throws Exception {
        Deck existing = new Deck();
        existing.setName("Existing");
        existing.setLanguage(language);
        existing = deckService.save(existing);
        Grammar point = new Grammar();
        point.setName("ば");
        point.setLanguage(language);
        grammarService.save(point);

        WordsComponent wordsTab = new WordsComponent(japanese);
        wordsTab.create();
        assertThat(wordsTab.deckDialog()).as("nothing checked").isNull();
        wordsTab.select(word -> word.getName().equals("会う") || word.getName().equals("青"));
        AddToDeckDialog dialog = wordsTab.deckDialog();
        dialog.create();
        assertThat(dialog.offeredDecks()).extracting(Deck::getName).containsExactly("Existing");
        assertThat(dialog.isDirectionShown()).isTrue();
        assertThat(dialog.addTo(null, " New one ", DirectionGroup.BOTH)).isEqualTo(4);
        Deck made = deckService.findAllForUser(language).stream().filter(deck -> deck.getName().equals("New one"))
                .findFirst().orElseThrow();
        assertThat(deckCardService.findByDeck(made)).extracting(DeckCard::getDirection).containsExactly(
                SrsDirection.FORWARD, SrsDirection.REVERSE, SrsDirection.FORWARD, SrsDirection.REVERSE);

        GrammarComponent grammarTab = new GrammarComponent(japanese);
        grammarTab.create();
        grammarTab.select(grammar -> true);
        AddToDeckDialog grammarDialog = grammarTab.deckDialog();
        grammarDialog.create();
        assertThat(grammarDialog.isDirectionShown()).isFalse();
        assertThat(grammarDialog.addTo(existing, null, DirectionGroup.FORWARD)).isEqualTo(1);
        assertThat(deckCardService.findByDeck(existing)).extracting(DeckCard::getType)
                .containsExactly(DeckCardType.GRAMMAR);
    }
}
