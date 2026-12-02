package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.service.DeckCardService;
import java.time.Duration;
import java.util.Map;
import java.util.Random;
import java.util.LinkedHashMap;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.StudyGrade;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.model.impl.settings.UserSetting;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.ReviewRecordService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.dto.SrsState;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;

public class StudyServiceImpl implements StudyService {

    @Autowired
    private WordService wordService;

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private DeckService deckService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private SettingService settingService;

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private ReviewRecordService reviewRecordService;

    @Autowired
    private DeckCardService deckCardService;

    private Random random = new Random();

    @Override
    public List<SrsReview> studyCards(List<SrsReview> cards, Date now) {
        List<SrsReview> due = new ArrayList<>();
        List<SrsReview> unscheduled = new ArrayList<>();
        List<SrsReview> fresh = new ArrayList<>();
        for (SrsReview card : cards) {
            SrsLevel level = card.level();
            Date next = card.due();
            if (level.isBurned()) {
                continue;
            }
            if (next != null) {
                if (!next.after(now)) {
                    due.add(card);
                }
            } else if (level == SrsLevel.NONE) {
                fresh.add(card);
            } else {
                unscheduled.add(card);
            }
        }
        List<SrsReview> all = new ArrayList<>(byLevel(due));
        all.addAll(byLevel(unscheduled));
        all.addAll(fresh);
        return all;
    }

    /** The cards from the lowest level up, those of the same level in random order (not in the order they came). */
    private List<SrsReview> byLevel(List<SrsReview> cards) {
        List<SrsReview> shuffled = new ArrayList<>(cards);
        Collections.shuffle(shuffled, random);
        // stable: the shuffle stays within each level
        shuffled.sort(Comparator.comparing(SrsReview::level));
        return shuffled;
    }

    /** Only for the tests: the random order of the cards of the same level. */
    public void setRandom(Random random) {
        this.random = random;
    }

    @Override
    public List<SrsReview> sessionCards(List<SrsReview> cards, Date now, int newCards) {
        List<SrsReview> session = new ArrayList<>();
        List<SrsReview> fresh = new ArrayList<>();
        for (SrsReview card : studyCards(cards, now)) {
            if (isNew(card)) {
                // the first ones are taken (a deck's order says what is learned next), then they are shuffled
                if (fresh.size() < newCards) {
                    fresh.add(card);
                }
            } else {
                session.add(card);
            }
        }
        Collections.shuffle(fresh, random);
        session.addAll(fresh);
        return session;
    }

    private static boolean isNew(SrsReview card) {
        return card.due() == null && card.level() == SrsLevel.NONE;
    }

    @Override
    @CommonTxReadOnly
    public List<SrsReview> findDue(Language language, Date now) throws Exception {
        List<SrsReview> due = new ArrayList<>();
        if (language == null || language.getId() == null) {
            return due;
        }
        for (SrsDirection direction : SrsDirection.values()) {
            wordService.findDue(language, now, MAX_DUE, direction)
                    .forEach(word -> due.add(new SrsReview(word, direction)));
            glyphService.findDue(language, now, MAX_DUE, direction)
                    .forEach(glyph -> due.add(new SrsReview(glyph, direction)));
        }
        grammarService.findDue(language, now, MAX_DUE, SrsDirection.FORWARD)
                .forEach(grammar -> due.add(new SrsReview(grammar, SrsDirection.FORWARD)));
        return due;
    }

    @Override
    public List<SrsReview> allCards(Language language, List<SrsReview> deckCards, Date now) throws Exception {
        Map<String, SrsReview> cards = new LinkedHashMap<>();
        for (SrsReview card : findDue(language, now)) {
            cards.putIfAbsent(keyOf(card), card);
        }
        for (SrsReview card : deckCards) {
            cards.putIfAbsent(keyOf(card), card);
        }
        return new ArrayList<>(cards.values());
    }

    /** The key of the card of the item that way, as a deck card has it. */
    static String keyOf(SrsReview card) {
        if (card.isCopy()) {
            // a copy is a card of its own, beside its item
            return "C\u0000" + card.copy().getUuid();
        }
        return switch (card.item()) {
            case Word word -> DeckCard.of(word, card.direction()).getKey();
            case Glyph glyph -> DeckCard.of(glyph, card.direction()).getKey();
            case Grammar grammar -> DeckCard.of(grammar).getKey();
            default -> card.item().getClass().getName() + ":" + card.item().getId() + ":" + card.direction();
        };
    }

    @Override
    @CommonTxReadOnly
    public int newCardLimit(Language language) throws Exception {
        Language loaded = language == null || language.getId() == null ? null : languageService.find(language.getId());
        Integer limit = loaded == null ? null : loaded.getStudyNewCards();
        return limit == null ? DEFAULT_NEW_CARDS : Math.max(0, limit);
    }

    @Override
    public StudyCounts count(List<SrsReview> cards, Date now) {
        List<SrsReview> study = studyCards(cards, now);
        int fresh = (int) study.stream().filter(card -> card.due() == null
                && card.level() == SrsLevel.NONE).count();
        return new StudyCounts(study.size() - fresh, fresh);
    }

    @Override
    @CommonTx
    public boolean isRepeatFailed(Deck deck) throws Exception {
        Deck loaded = deck.getId() == null ? deck : deckService.find(deck.getId());
        if (loaded != null && loaded.getRepeatFailed() != null) {
            return loaded.getRepeatFailed();
        }
        return isRepeatFailedByDefault(loaded == null ? null : loaded.getLanguage());
    }

    @Override
    @CommonTx
    public boolean isRepeatFailedByDefault(Language language) throws Exception {
        Language loaded = language == null || language.getId() == null ? null : languageService.find(language.getId());
        if (loaded != null && loaded.getStudyRepeatFailed() != null) {
            return loaded.getStudyRepeatFailed();
        }
        Boolean value = settingService.getOrCreate(UserSetting.class).getStudyRepeatFailed();
        return value == null || value;
    }

    @Override
    @CommonTx
    public SrsReview grade(Language language, SrsReview card, StudyGrade grade) throws Exception {
        return grade(language, card, grade, ReviewSource.STUDY);
    }

    @Override
    @CommonTx
    public SrsReview grade(Language language, SrsReview card, StudyGrade grade, ReviewSource source) throws Exception {
        SrsDirection direction = card.direction();
        if (card.isCopy()) {
            DeckCard copy = copy(card);
            Date now = now();
            SrsLevel before = copy.getOwnLevel();
            SrsLevel level = grade.apply(before);
            Duration interval = level.getInterval();
            copy.setOwnLevel(level);
            copy.setOwnLastReviewed(now);
            copy.setOwnNextReview(interval == null ? null : Date.from(now.toInstant().plus(interval)));
            DeckCard saved = deckCardService.save(copy);
            reviewRecordService.record(language, card.item(), saved, direction, grade, before, level, source);
            return new SrsReview(card.item(), direction, saved);
        }
        SrsEntity saved = switch (card.item()) {
            case Word word -> wordService.grade(language, word, grade, direction, source);
            case Glyph glyph -> glyphService.grade(language, glyph, grade, direction, source);
            case Grammar grammar -> grammarService.grade(language, grammar, grade, SrsDirection.FORWARD, source);
            default -> throw new IllegalArgumentException("Not a card to study: " + card.item());
        };
        return new SrsReview(saved, direction);
    }

    @Override
    @CommonTx
    public SrsReview undo(Language language, SrsReview card, SrsState before) throws Exception {
        SrsDirection direction = card.direction();
        if (card.isCopy()) {
            DeckCard copy = copy(card);
            copy.setOwnLevel(before.level());
            copy.setOwnNextReview(before.nextReview());
            copy.setOwnLastReviewed(before.lastReviewed());
            DeckCard saved = deckCardService.save(copy);
            reviewRecordService.removeLast(language, card.item(), saved, direction);
            return new SrsReview(card.item(), direction, saved);
        }
        SrsEntity saved = switch (card.item()) {
            case Word word -> wordService.restore(language, word, direction, before);
            case Glyph glyph -> glyphService.restore(language, glyph, direction, before);
            case Grammar grammar -> grammarService.restore(language, grammar, SrsDirection.FORWARD, before);
            default -> throw new IllegalArgumentException("Not a card to study: " + card.item());
        };
        reviewRecordService.removeLast(language, saved, null,
                saved instanceof Grammar ? SrsDirection.FORWARD : direction);
        return new SrsReview(saved, direction);
    }

    /** The card of a copy loaded again (its owner checked). */
    private DeckCard copy(SrsReview card) throws Exception {
        DeckCard copy = deckCardService.findForUser(card.copy().getUuid());
        if (copy == null || copy.isDeleted() || !copy.isOwnProgress()) {
            throw new IllegalArgumentException("The card no longer exists");
        }
        return copy;
    }

    @Override
    public Date now() {
        return Date.from(statisticsService.getClock().instant());
    }
}
