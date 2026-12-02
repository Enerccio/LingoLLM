package com.github.enerccio.lingollm.domain.repository;

import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.ReviewRecord;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.Date;
import java.util.List;

/**
 * The reads across the kinds of what a learner does that {@code LearningUsageService} counts by day: only the columns it needs,
 * not deleted, of the user and profile, from {@code from} (included) to {@code to} (not).
 */
public interface LearningUsageRepository {

    /** A graded answer: when, what kind of item, from where, whether it was right and the levels around it. */
    record Review(Date reviewed, DeckCardType type, ReviewSource source, boolean correct, SrsLevel before,
                  SrsLevel after) {
    }

    /** The graded answers ({@link ReviewRecord}). */
    List<Review> reviews(User user, Language language, Date from, Date to) throws Exception;

    /** When the tests were started (a {@code TestResult} is made at the start of an attempt). */
    List<Date> testsStarted(User user, Language language, Date from, Date to) throws Exception;

    /** When the stories were written. */
    List<Date> stories(User user, Language language, Date from, Date to) throws Exception;

    /** When the learner wrote a message in a chat (free chats and the chats of lessons). */
    List<Date> learnerMessages(User user, Language language, Date from, Date to) throws Exception;
}
