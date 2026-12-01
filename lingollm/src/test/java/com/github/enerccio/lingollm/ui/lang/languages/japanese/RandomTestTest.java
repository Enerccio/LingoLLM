package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.StudyGrade;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.DeckCardService;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.impl.StatisticsServiceImpl;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.components.DirectionGroup;
import com.github.enerccio.lingollm.ui.dialogs.RandomTestDialog;
import com.github.enerccio.lingollm.ui.dialogs.RandomTestResultDialog;
import com.github.enerccio.lingollm.ui.dialogs.StudyDialog;
import com.github.enerccio.lingollm.ui.lang.languages.Japanese;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The random test of the Writing tab picks characters by level, way and the time since they were practised, moves no
 * level while it runs, and at the end lowers the levels of the failed ones or copies them to a deck (lowering them too).
 */
class RandomTestTest extends LingoLLMTestBase {

    private static final Instant NOON = Instant.parse("2026-11-02T12:00:00Z");

    @Autowired
    private LanguageService languageService;

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private DeckService deckService;

    @Autowired
    private DeckCardService deckCardService;

    @Autowired
    private StatisticsService statisticsService;

    private Clock originalClock;
    private Language language;
    private WritingComponent writing;
    // the current UI is only weakly referenced
    private UI ui;

    @BeforeEach
    void profile() throws Exception {
        login();
        ui = new UI();
        UI.setCurrent(ui);
        Language l = new Language();
        l.setLanguage(Languages.JAPANESE);
        language = languageService.save(l);
        originalClock = statisticsService.getClock();
        ((StatisticsServiceImpl) statisticsService).setClock(Clock.fixed(NOON, ZoneOffset.UTC));
    }

    @AfterEach
    void restore() {
        ((StatisticsServiceImpl) statisticsService).setClock(originalClock);
        UI.setCurrent(null);
    }

    private void writing() {
        Japanese japanese = new Japanese(Languages.JAPANESE, null);
        japanese.setLanguage(language);
        writing = new WritingComponent(japanese);
        writing.create();
    }

    private Glyph kana(int index) {
        return Kana.glyph(GlyphScript.HIRAGANA, Kana.of(GlyphScript.HIRAGANA).get(index));
    }

    private Glyph stored(int index, SrsLevel level, Instant lastReviewed) throws Exception {
        Glyph glyph = kana(index);
        glyph.setLanguage(language);
        glyph.setSrsLevel(level);
        glyph.setLastReviewed(lastReviewed == null ? null : Date.from(lastReviewed));
        return glyphService.save(glyph);
    }

    private Glyph current(Glyph glyph) throws Exception {
        return glyphService.withStored(language, GlyphScript.HIRAGANA, List.of(kana(indexOf(glyph)))).getFirst();
    }

    private static int indexOf(Glyph glyph) {
        List<Glyph> all = Kana.of(GlyphScript.HIRAGANA).stream().map(def -> Kana.glyph(GlyphScript.HIRAGANA, def)).toList();
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).getName().equals(glyph.getName())) {
                return i;
            }
        }
        throw new IllegalArgumentException(glyph.getName());
    }

    /** Answers every card: the first answer of the named one fail, the rest normal. */
    private static void walk(StudyDialog dialog, Set<String> fail) {
        while (!dialog.getSession().isFinished()) {
            SrsReview card = dialog.getSession().current();
            dialog.showAnswer();
            boolean first = !dialog.getSession().isRepeat();
            dialog.answer(first && fail.contains(((Glyph) card.item()).getName()) ? StudyGrade.FAIL : StudyGrade.NORMAL);
        }
    }

    @Test
    void theTestPicksByLevelAndLastPracticeAndMovesNothingUntilAsked() throws Exception {
        Glyph a = stored(0, SrsLevel.GURU_1, NOON.minus(Duration.ofDays(30)));
        Glyph i = stored(1, SrsLevel.GURU_1, null);
        stored(2, SrsLevel.GURU_1, NOON.minus(Duration.ofDays(1)));
        stored(3, SrsLevel.MASTER, NOON.minus(Duration.ofDays(30)));
        writing();

        RandomTestDialog dialog = writing.randomTestDialog(0);
        dialog.create();
        dialog.setRandom(new Random(1));
        dialog.choose(Set.of(SrsLevel.GURU_1), DirectionGroup.FORWARD, 7, 10);
        StudyDialog study = dialog.startTest();
        assertThat(study.getSession().queue()).extracting(card -> ((Glyph) card.item()).getName())
                .as("the one practised yesterday and the master one are left out")
                .containsExactlyInAnyOrder(a.getName(), i.getName());

        walk(study, Set.of(a.getName()));
        assertThat(current(a).getSrsLevel()).as("the test moves no level").isEqualTo(SrsLevel.GURU_1);
        RandomTestResultDialog result = dialog.getResultDialog();
        assertThat(result).isNotNull();

        result.lower();
        result.lower();
        assertThat(current(a).getSrsLevel()).as("lowered once").isEqualTo(SrsLevel.GURU_1.afterMiss());
        assertThat(current(i).getSrsLevel()).isEqualTo(SrsLevel.GURU_1);

        // fewer cards than asked for: as many as there are
        assertThat(RandomTestDialog.pick(List.of(new SrsReview(a, SrsDirection.FORWARD)), 5, new Random())).hasSize(1);
        assertThat(RandomTestDialog.candidates(List.of(current(a)), Set.of(SrsLevel.GURU_1), DirectionGroup.FORWARD, null,
                Date.from(NOON))).as("lowered, it is no longer guru").isEmpty();
    }

    @Test
    void failedCardsCopiedToADeckAreLoweredEachWay() throws Exception {
        Glyph a = stored(0, SrsLevel.GURU_1, null);
        a.setReverseSrsLevel(SrsLevel.APPRENTICE_3);
        a = glyphService.save(a);
        writing();

        RandomTestDialog dialog = writing.randomTestDialog(0);
        dialog.create();
        dialog.choose(Set.of(SrsLevel.GURU_1, SrsLevel.APPRENTICE_3), DirectionGroup.BOTH, null, 10);
        StudyDialog study = dialog.startTest();
        assertThat(study.getSession().queue()).hasSize(2);
        walk(study, Set.of(a.getName()));

        RandomTestResultDialog result = dialog.getResultDialog();
        assertThat(result.copyTo(null, "Failed")).isEqualTo(2);
        Deck deck = deckService.findAllForUser(language).getFirst();
        assertThat(deck.getName()).isEqualTo("Failed");
        assertThat(deckCardService.findByDeck(deck)).extracting(DeckCard::getDirection)
                .containsExactlyInAnyOrder(SrsDirection.FORWARD, SrsDirection.REVERSE);
        Glyph after = current(a);
        assertThat(after.getSrsLevel()).isEqualTo(SrsLevel.GURU_1.afterMiss());
        assertThat(after.getReverseSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_3.afterMiss());
        assertThat(result.isLowered()).isTrue();
    }

    @Test
    void aFailedDefaultIsStoredOnce() throws Exception {
        writing();
        RandomTestDialog dialog = writing.randomTestDialog(0);
        dialog.create();
        dialog.setRandom(new Random(5));
        dialog.choose(Set.of(SrsLevel.NONE), DirectionGroup.BOTH, null, 200);
        StudyDialog study = dialog.startTest();
        assertThat(study.getSession().queue()).as("every kana both ways").hasSize(142);
        // fail one kana both ways
        String name = kana(4).getName();
        walk(study, Set.of(name));
        RandomTestResultDialog result = dialog.getResultDialog();
        result.copyTo(null, "Kana");

        Glyph stored = current(kana(4));
        assertThat(stored.isStored()).isTrue();
        assertThat(stored.getSrsLevel()).isEqualTo(SrsLevel.NONE.afterMiss());
        assertThat(stored.getReverseSrsLevel()).isEqualTo(SrsLevel.NONE.afterMiss());
        assertThat(glyphService.findAllForUser(language)).extracting(Glyph::getName).containsOnlyOnce(name);
    }
}
