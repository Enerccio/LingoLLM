package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.WordService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The words, glyphs and grammar points a deck can hold, as the learner has them: the static data of the language
 * ({@link LanguageUIBase#getDefaultWords()}, {@link LanguageUIBase#getDefaultGlyphs}) with the stored ones in the place
 * of their defaults, and the stored ones the static data does not have (a word imported from WaniKani) after them;
 * grammar points are all stored.
 */
@Configurable
public class DeckItems {

    /**
     * A word, a glyph or a grammar point (exactly one of them) and, for one on a deck, its card.
     */
    public record DeckItem(Word word, Glyph glyph, Grammar grammar, DeckCard card) {

        public DeckItem(Word word, Glyph glyph, DeckCard card) {
            this(word, glyph, null, card);
        }

        public static DeckItem of(Grammar grammar) {
            return new DeckItem(null, null, grammar, null);
        }

        /** The word, glyph or grammar point. */
        public SrsEntity item() {
            return word != null ? word : glyph != null ? glyph : grammar;
        }

        public DeckCardType type() {
            return word != null ? DeckCardType.WORD : glyph != null ? DeckCardType.GLYPH : DeckCardType.GRAMMAR;
        }

        /** Which way the card is practised, {@link SrsDirection#FORWARD} for an item not on a deck. */
        public SrsDirection direction() {
            return card == null ? SrsDirection.FORWARD : card.getDirection();
        }

        /** The script of a glyph, {@code null} otherwise. */
        public GlyphScript script() {
            return glyph == null ? null : glyph.getScript();
        }

        /** How the word or glyph is written, the pattern of a grammar point. */
        public String text() {
            return word != null ? word.getName() : glyph != null ? glyph.getName() : grammar.getName();
        }

        public String reading() {
            return word != null ? word.getReading() : glyph != null ? glyph.getReading() : grammar.getReading();
        }

        public List<String> meanings() {
            if (grammar != null) {
                return grammar.getMeaning() == null || grammar.getMeaning().isBlank() ? List.of()
                        : List.of(grammar.getMeaning());
            }
            return word != null ? word.getMeanings() : glyph.getMeanings();
        }

        /** The SRS level the way of the card (forward for an item not on a deck), of a copy its own. */
        public SrsLevel level() {
            return card != null && card.isOwnProgress() ? card.getOwnLevel() : item().getSrsLevel(direction());
        }

        /** Whether the card is a copy with its own progress ({@link DeckCard#isOwnProgress()}). */
        public boolean isCopy() {
            return card != null && card.isOwnProgress();
        }

        /** The key of the forward card of the item ({@link DeckCard#getKey()}). */
        public String key() {
            return newCard(SrsDirection.FORWARD).getKey();
        }

        /** A new card of the item practised the given way (not saved; grammar is always forward). */
        public DeckCard newCard(SrsDirection direction) {
            return word != null ? DeckCard.of(word, direction)
                    : glyph != null ? DeckCard.of(glyph, direction) : DeckCard.of(grammar);
        }

        DeckItem withCard(DeckCard card) {
            return new DeckItem(word, glyph, grammar, card);
        }
    }

    @Autowired
    private WordService wordService;

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private GrammarService grammarService;

    /** The words of the language profile. */
    public List<DeckItem> words(LanguageUIBase owner) throws Exception {
        Language language = owner.getLanguage();
        Map<String, Word> words = new LinkedHashMap<>();
        for (Word word : owner.getDefaultWords()) {
            words.putIfAbsent(word.getKey(), word);
        }
        if (language != null && language.getId() != null) {
            for (Word word : wordService.findAllForUser(language)) {
                words.put(word.getKey(), word);
            }
        }
        return words.values().stream().map(word -> new DeckItem(word, null, null)).toList();
    }

    /** The glyphs of all the scripts of the language profile, script by script. */
    public List<DeckItem> glyphs(LanguageUIBase owner) throws Exception {
        Language language = owner.getLanguage();
        List<DeckItem> items = new ArrayList<>();
        for (GlyphScript script : owner.getGlyphScripts()) {
            Map<String, Glyph> glyphs = new LinkedHashMap<>();
            for (Glyph glyph : owner.getDefaultGlyphs(script)) {
                glyphs.putIfAbsent(glyph.getName(), glyph);
            }
            if (language != null && language.getId() != null) {
                for (Glyph glyph : glyphService.findAllForUser(language, script)) {
                    glyphs.put(glyph.getName(), glyph);
                }
            }
            glyphs.values().forEach(glyph -> items.add(new DeckItem(null, glyph, null)));
        }
        return items;
    }

    /** The grammar points of the language profile, as the Grammar tab orders them. */
    public List<DeckItem> grammar(LanguageUIBase owner) throws Exception {
        Language language = owner.getLanguage();
        if (language == null || language.getId() == null) {
            return List.of();
        }
        return grammarService.findAllForUser(language).stream().sorted(GrammarComponent.ORDER).map(DeckItem::of)
                .toList();
    }

    /**
     * The words, glyphs and grammar points of the cards, in the order of the cards. A card whose word or glyph the language does not
     * know (any more) shows what the card says.
     */
    public List<DeckItem> resolve(LanguageUIBase owner, List<DeckCard> cards) throws Exception {
        Map<String, DeckItem> known = new LinkedHashMap<>();
        if (cards.stream().anyMatch(card -> card.getType() == DeckCardType.WORD)) {
            words(owner).forEach(item -> known.put(item.key(), item));
        }
        if (cards.stream().anyMatch(card -> card.getType() == DeckCardType.GLYPH)) {
            glyphs(owner).forEach(item -> known.put(item.key(), item));
        }
        if (cards.stream().anyMatch(card -> card.getType() == DeckCardType.GRAMMAR)) {
            grammar(owner).forEach(item -> known.put(item.key(), item));
        }
        List<DeckItem> items = new ArrayList<>(cards.size());
        for (DeckCard card : cards) {
            DeckItem item = known.get(card.getItemKey());
            items.add(item != null ? item.withCard(card) : fromCard(card));
        }
        return items;
    }

    private static DeckItem fromCard(DeckCard card) {
        if (card.getType() == DeckCardType.GRAMMAR) {
            Grammar grammar = new Grammar();
            grammar.setName(card.getName());
            return new DeckItem(null, null, grammar, card);
        }
        if (card.getType() == DeckCardType.GLYPH) {
            Glyph glyph = new Glyph();
            glyph.setScript(card.getScript());
            glyph.setName(card.getName());
            return new DeckItem(null, glyph, card);
        }
        Word word = new Word();
        word.setName(card.getName());
        word.setReading(card.getReading());
        return new DeckItem(word, null, card);
    }
}
