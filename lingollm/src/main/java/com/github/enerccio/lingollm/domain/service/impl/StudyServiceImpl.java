package com.github.enerccio.lingollm.domain.service.impl;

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
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.dto.SrsState;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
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

    @Override
    public List<SrsReview> studyCards(List<SrsReview> cards, Date now) {
        List<SrsReview> due = new ArrayList<>();
        List<SrsReview> unscheduled = new ArrayList<>();
        List<SrsReview> fresh = new ArrayList<>();
        for (SrsReview card : cards) {
            SrsLevel level = card.item().getSrsLevel(card.direction());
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
        due.sort(Comparator.comparing(SrsReview::due));
        List<SrsReview> all = new ArrayList<>(due);
        all.addAll(unscheduled);
        all.addAll(fresh);
        return all;
    }

    @Override
    public StudyCounts count(List<SrsReview> cards, Date now) {
        List<SrsReview> study = studyCards(cards, now);
        int fresh = (int) study.stream().filter(card -> card.due() == null
                && card.item().getSrsLevel(card.direction()) == SrsLevel.NONE).count();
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
    public SrsEntity grade(Language language, SrsReview card, StudyGrade grade) throws Exception {
        SrsDirection direction = card.direction();
        return switch (card.item()) {
            case Word word -> wordService.grade(language, word, grade, direction);
            case Glyph glyph -> glyphService.grade(language, glyph, grade, direction);
            case Grammar grammar -> grammarService.grade(language, grammar, grade, SrsDirection.FORWARD);
            default -> throw new IllegalArgumentException("Not a card to study: " + card.item());
        };
    }

    @Override
    @CommonTx
    public SrsEntity undo(Language language, SrsReview card, SrsState before) throws Exception {
        SrsDirection direction = card.direction();
        return switch (card.item()) {
            case Word word -> wordService.restore(language, word, direction, before);
            case Glyph glyph -> glyphService.restore(language, glyph, direction, before);
            case Grammar grammar -> grammarService.restore(language, grammar, SrsDirection.FORWARD, before);
            default -> throw new IllegalArgumentException("Not a card to study: " + card.item());
        };
    }

    @Override
    public Date now() {
        return Date.from(statisticsService.getClock().instant());
    }
}
