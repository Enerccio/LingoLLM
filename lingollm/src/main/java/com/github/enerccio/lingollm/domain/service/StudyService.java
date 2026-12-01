package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.collections.StudyGrade;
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

    /** How many cards of a deck can be studied now. */
    record StudyCounts(int due, int fresh) {

        public int total() {
            return due + fresh;
        }
    }

    /**
     * The cards that can be studied at {@code now}, in the order of a session: those scheduled and due (the longest
     * overdue first), then those with a level but never scheduled (set by hand or by WaniKani; the lessons never review
     * them), then the new ones (not learned that way and not scheduled), in the order given. Burned cards and cards
     * due later are left out.
     */
    List<SrsReview> studyCards(List<SrsReview> cards, Date now);

    /** {@link #studyCards} counted: new ones and the others. */
    StudyCounts count(List<SrsReview> cards, Date now);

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
     * Grades the item the given way ({@link SrsService#grade}); a default is stored in the profile.
     *
     * @return the saved item
     */
    SrsEntity grade(Language language, SrsReview card, StudyGrade grade) throws Exception;

    /**
     * Takes a grade back: the level and the schedule of the card's way are put back to {@code before}
     * ({@link SrsService#restore}).
     *
     * @return the saved item
     */
    SrsEntity undo(Language language, SrsReview card, SrsState before) throws Exception;

    /** The time of the SRS (the clock of the statistics). */
    Date now();
}
