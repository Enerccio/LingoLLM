package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.domain.collections.SrsStage;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.DeckCardService;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.lang.languages.Japanese;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Div;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Writing tab shows every character of the static data as a card, with the stored glyphs in their place.
 */
class WritingComponentTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private DeckService deckService;

    @Autowired
    private DeckCardService deckCardService;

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

    @Test
    void theKanjiAreSortedInTheChosenOrder() throws Exception {
        Japanese japanese = new Japanese(Languages.JAPANESE, null);
        japanese.setLanguage(language);
        WritingComponent writing = new WritingComponent(japanese);
        writing.create();
        Div grid = writing.cardGrids().get(2);
        List<KanjiDef> all = Joyo.getInstance().all();
        assertThat(cards(grid).getFirst().getGlyph().getName()).isEqualTo(all.getFirst().kanji());

        writing.setKanjiOrder(KanjiOrder.STROKES);
        List<Integer> strokes = cards(grid).stream()
                .map(card -> Joyo.getInstance().find(card.getGlyph().getName()).orElseThrow().strokes()).toList();
        assertThat(strokes).hasSize(WritingComponent.PAGE_SIZE).isSorted();
        assertThat(strokes.getFirst()).isEqualTo(1);

        writing.setKanjiOrder(KanjiOrder.FREQUENCY);
        KanjiDef mostFrequent = all.stream().filter(def -> def.frequency() > 0)
                .min(java.util.Comparator.comparingInt(KanjiDef::frequency)).orElseThrow();
        assertThat(cards(grid).getFirst().getGlyph().getName()).isEqualTo(mostFrequent.kanji());

        writing.setKanjiOrder(KanjiOrder.JLPT);
        assertThat(Joyo.getInstance().find(cards(grid).getFirst().getGlyph().getName()).orElseThrow().jlpt())
                .isEqualTo(JlptLevel.N5);
        writing.setKanjiOrder(KanjiOrder.GRADE);
        assertThat(Joyo.getInstance().find(cards(grid).getFirst().getGlyph().getName()).orElseThrow().grade())
                .isEqualTo(SchoolGrade.GRADE_1);

        // descending: the other end first, the kanji without a value still last
        writing.setKanjiOrder(KanjiOrder.JLPT);
        writing.toggleDirection();
        assertThat(Joyo.getInstance().find(cards(grid).getFirst().getGlyph().getName()).orElseThrow().jlpt())
                .isEqualTo(JlptLevel.N1);
        assertThat(languageService.find(language.getId()).getViewSettings().toString()).contains("descending");
        writing.setKanjiOrder(KanjiOrder.STROKES);
        List<Integer> descending = cards(grid).stream()
                .map(card -> Joyo.getInstance().find(card.getGlyph().getName()).orElseThrow().strokes()).toList();
        assertThat(descending).isSortedAccordingTo(java.util.Comparator.reverseOrder());
        writing.toggleDirection();
    }

    @Test
    void kanjiSortInWaniKanisOrderAfterASynchronization() throws Exception {
        JapaneseSettings.setWaniKaniKanjiOrder(language, List.of("人", "大", "一"));
        language = languageService.save(language);
        Japanese japanese = new Japanese(Languages.JAPANESE, null);
        japanese.setLanguage(language);
        WritingComponent writing = new WritingComponent(japanese);
        writing.create();
        Div grid = writing.cardGrids().get(2);
        writing.setKanjiOrder(KanjiOrder.WANIKANI);
        assertThat(cards(grid).subList(0, 3)).extracting(card -> card.getGlyph().getName())
                .containsExactly("人", "大", "一");
        // the kanji WaniKani does not have follow, the more common first
        assertThat(cards(grid).get(3).getGlyph().getName()).isEqualTo(Joyo.getInstance().all().stream()
                .filter(def -> !Set.of("人", "大", "一").contains(def.kanji())).sorted(Joyo.BY_FREQUENCY)
                .findFirst().orElseThrow().kanji());
        writing.toggleDirection();
        assertThat(cards(grid).subList(0, 3)).extracting(card -> card.getGlyph().getName())
                .containsExactly("一", "大", "人");
    }

    @Test
    void massChangeGivesTheSelectedCardsALevel() throws Exception {
        Glyph stored = KanjiGlyph.of(Joyo.getInstance().all().get(2));
        stored.setLanguage(language);
        stored.setSrsLevel(SrsLevel.APPRENTICE_2);
        KanjiGlyph.setWords(stored, List.of("word"));
        glyphService.save(stored);

        Japanese japanese = new Japanese(Languages.JAPANESE, null);
        japanese.setLanguage(language);
        WritingComponent writing = new WritingComponent(japanese);
        Set<String> chosen = Joyo.getInstance().all().stream().limit(3).map(KanjiDef::kanji).collect(Collectors.toSet());
        // the variable keeps the UI, the current UI is only weakly referenced
        UI ui = new UI();
        UI.setCurrent(ui);
        try {
            writing.create();
            writing.massChange(2, card -> chosen.contains(card.getGlyph().getName()), SrsLevel.GURU_1);
        } finally {
            UI.setCurrent(null);
            java.lang.ref.Reference.reachabilityFence(ui);
        }

        // the two defaults are stored with the level now, the stored one keeps what else it had
        List<Glyph> glyphs = glyphService.findAllForUser(language, GlyphScript.KANJI);
        assertThat(glyphs).extracting(Glyph::getName).containsExactlyInAnyOrderElementsOf(chosen);
        assertThat(glyphs).extracting(Glyph::getSrsLevel).containsOnly(SrsLevel.GURU_1);
        assertThat(glyphs).filteredOn(glyph -> glyph.getId().equals(stored.getId()))
                .singleElement().satisfies(glyph -> assertThat(KanjiGlyph.getWords(glyph)).containsExactly("word"));
        // the list shows the new levels, the selection mode stays for the next change
        List<GlyphCard> kanji = cards(writing.cardGrids().get(2));
        assertThat(kanji.subList(0, 3)).allSatisfy(card -> assertThat(card.getGlyph().getSrsLevel()).isEqualTo(SrsLevel.GURU_1));
        assertThat(kanji.get(3).getGlyph().isStored()).isFalse();
        assertThat(kanji).noneMatch(GlyphCard::isSelected);
    }

    @Test
    void notLearnedIsNotStoredForADefault() throws Exception {
        Glyph first = KanjiGlyph.of(Joyo.getInstance().all().getFirst());

        assertThat(glyphService.setSrsLevel(language, List.of(first), SrsLevel.NONE)).isZero();
        assertThat(glyphService.findAllForUser(language, GlyphScript.KANJI)).isEmpty();
    }

    @Test
    void selectedCardsAreAddedToADeck() throws Exception {
        Deck deck = new Deck();
        deck.setName("kana");
        deck.setLanguage(language);
        deck = deckService.save(deck);

        Japanese japanese = new Japanese(Languages.JAPANESE, null);
        japanese.setLanguage(language);
        WritingComponent writing = new WritingComponent(japanese);
        writing.create();
        // the notification needs a UI (the variable keeps it, the current UI is only weakly referenced)
        UI ui = new UI();
        UI.setCurrent(ui);
        try {
            writing.addToDeck(0, card -> Set.of("あ", "い").contains(card.getGlyph().getName()), deck);
            writing.addToDeck(0, card -> Set.of("い", "う").contains(card.getGlyph().getName()), deck);
        } finally {
            UI.setCurrent(null);
            java.lang.ref.Reference.reachabilityFence(ui);
        }

        assertThat(deckCardService.findByDeck(deck)).extracting(DeckCard::getName).containsExactly("あ", "い", "う");
        assertThat(deckCardService.findByDeck(deck)).allSatisfy(card -> assertThat(card.getScript())
                .isEqualTo(GlyphScript.HIRAGANA));
        // adding a glyph to a deck does not store it
        assertThat(glyphService.findAllForUser(language, GlyphScript.HIRAGANA)).isEmpty();
    }

    @Test
    void theSrsFiltersLookAtTheWholeListOfAScript() throws Exception {
        // the stored kanji far down the list: a filter finds it before it would be paged in
        Glyph late = KanjiGlyph.of(Joyo.getInstance().all().get(WritingComponent.PAGE_SIZE * 3));
        late.setLanguage(language);
        late.setSrsLevel(SrsLevel.MASTER);
        glyphService.save(late);

        Japanese japanese = new Japanese(Languages.JAPANESE, null);
        japanese.setLanguage(language);
        WritingComponent writing = new WritingComponent(japanese);
        writing.create();
        writing.srsFilters(2).set(SrsStage.MASTER, null);
        assertThat(cards(writing.cardGrids().get(2))).extracting(card -> card.getGlyph().getName())
                .containsExactly(late.getName());
        writing.srsFilters(2).set(SrsStage.NOT_LEARNED, null);
        assertThat(cards(writing.cardGrids().get(2))).hasSize(WritingComponent.PAGE_SIZE)
                .noneMatch(card -> card.getGlyph().getName().equals(late.getName()));
        writing.srsFilters(0).set(SrsStage.BURNED, null);
        assertThat(cards(writing.cardGrids().get(0))).isEmpty();
    }
}
