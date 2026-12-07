package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.service.dto.StudyCardOrder;
import java.util.function.ToLongFunction;
import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.collections.StudyGrade;
import com.github.enerccio.lingollm.domain.collections.StudySet;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.dto.SrsState;

import java.util.Date;
import java.util.List;

/**
 * The Study tab: which cards of a deck can be studied now, grading them by the learner's own report and whether a
 * failed card comes again in the session.
 */
public interface StudyService {

    /** How many new cards a session takes when the profile doesn't say. */
    int DEFAULT_NEW_CARDS = 20;

    /** How many due items of each kind and way {@link #findDue} loads at most. */
    int MAX_DUE = 1000;

    /**
     * How many cards of a deck can be studied now: {@code review} in a session of {@link StudySet#REVIEW} (reviewed before
     * and due), {@code learn} in one of {@link StudySet#LEARN} (never reviewed).
     */
    record StudyCounts(int review, int learn) {

        public int total() {
            return review + learn;
        }

        /** The count of the set. */
        public int of(StudySet set) {
            return set == StudySet.REVIEW ? review : learn;
        }
    }

    /**
     * The cards that can be studied at {@code now}, in the order of a session: those scheduled and due, then those with
     * a level but never scheduled (set by hand or by WaniKani; the lessons never review them), each from the lowest SRS
     * level up and in random order within a level, then the new ones (not learned that way and not scheduled), in the
     * order given. Burned cards and cards due later are left out.
     */
    List<SrsReview> studyCards(List<SrsReview> cards, Date now);

    /**
     * As {@link #studyCards(List, Date)}, the due cards and those with a level but no schedule each in the given order
     * ({@code failures}: the wrong answers of the card's item, for {@code StudyTieOrder.MOST_FAILED}); the new ones as
     * given.
     */
    List<SrsReview> studyCards(List<SrsReview> cards, Date now, StudyCardOrder order,
                               ToLongFunction<SrsReview> failures);

    /**
     * The cards of a session: {@code cards} as {@link #studyCards} orders them with at most {@code newCards} new ones
     * (the first ones, shuffled).
     */
    List<SrsReview> sessionCards(List<SrsReview> cards, Date now, int newCards);

    /**
     * The cards of a session in the order of the deck or profile: the due ones as {@link #studyCards(List, Date,
     * StudyCardOrder, ToLongFunction)} orders them, then at most {@code newCards} new ones (the first ones) in that order
     * too (for most needed by its rule for the same level). For most failed the wrong answers come from the review
     * history of the profile.
     */
    List<SrsReview> sessionCards(Language language, List<SrsReview> cards, Date now, int newCards,
                                 StudyCardOrder order) throws Exception;

    /**
     * As {@link #sessionCards(Language, List, Date, int, StudyCardOrder)}, only the cards of the set
     * ({@link SrsReview#reviewed()}): {@link StudySet#REVIEW} the reviewed ones, {@link StudySet#LEARN} those never
     * reviewed (the new ones still at most {@code newCards}); {@code null} takes both.
     */
    List<SrsReview> sessionCards(Language language, List<SrsReview> cards, Date now, int newCards,
                                 StudyCardOrder order, StudySet set) throws Exception;

    /**
     * Every stored item of the profile whose review is due at {@code now}, each way (words and glyphs both, grammar
     * forward): what the lessons and the decks scheduled, at most {@link #MAX_DUE} of each kind and way.
     */
    List<SrsReview> findDue(Language language, Date now) throws Exception;

    /**
     * The cards of the batch <i>All due cards</i>: the due items of the profile ({@link #findDue}) and the cards of
     * all its decks, each item and way once (and every copy with its own progress).
     */
    List<SrsReview> allCards(Language language, List<SrsReview> deckCards, Date now) throws Exception;

    /** How many new cards a session of the profile takes: its own number, else {@link #DEFAULT_NEW_CARDS}. */
    int newCardLimit(Language language) throws Exception;

    /** {@link #studyCards} counted: the reviewed ones and those never reviewed. */
    StudyCounts count(List<SrsReview> cards, Date now);

    /** What the sessions of both sets take now ({@link #sessionCards(List, Date, int)} counted). */
    StudyCounts count(List<SrsReview> cards, Date now, int newCards);

    /**
     * Whether a failed card comes again in a session of the deck: the deck says ({@link Deck#getRepeatFailed()}), else
     * its profile ({@link Language#getStudyRepeatFailed()}), else the user's settings, else yes.
     */
    boolean isRepeatFailed(Deck deck) throws Exception;

    /**
     * The default of the decks of the profile: the profile says, else the user's settings
     * ({@code UserSetting.studyRepeatFailed}), else yes. A {@code null} profile gives the user's default.
     */
    boolean isRepeatFailedByDefault(Language language) throws Exception;

    /**
     * Grades the item the given way ({@link SrsService#grade}); a default is stored in the profile. A copy
     * ({@link SrsReview#isCopy()}) is graded on its card, the item is left as it is.
     *
     * @return the card with the saved item or the saved copy
     */
    SrsReview grade(Language language, SrsReview card, StudyGrade grade) throws Exception;

    /**
     * {@link #grade(Language, SrsReview, StudyGrade)} recorded in the review history as given at {@code source} (the
     * other records {@link ReviewSource#STUDY}).
     */
    SrsReview grade(Language language, SrsReview card, StudyGrade grade, ReviewSource source) throws Exception;

    /**
     * Takes a grade back: the level and the schedule of the card's way are put back to {@code before}
     * ({@link SrsService#restore}), of a copy on its card, and the newest record of the review history of the card is
     * deleted.
     *
     * @return the card with the saved item or the saved copy
     */
    SrsReview undo(Language language, SrsReview card, SrsState before) throws Exception;

    /** The time of the SRS (the clock of the statistics). */
    Date now();
}
