package com.github.enerccio.lingollm.domain.service.impl.languages;

import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.service.dto.OutsideReview;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * What the synchronizations with WaniKani and Bunpro keep in the details of a glyph, word or grammar point to see the
 * practice there between two synchronizations: WaniKani's running counts of right and wrong answers
 * ({@value #WANIKANI_REVIEWS}, {@code [right, wrong]}) and Bunpro's streak ({@value #BUNPRO_STREAK}). The answers since
 * the last synchronization are collected as {@link Pending} while the changed items are prepared, and become
 * {@link OutsideReview}s once the items are stored.
 */
final class OutsidePractice {

    /** WaniKani's counts of the item at the last synchronization, {@code [right, wrong]} (meaning and reading). */
    static final String WANIKANI_REVIEWS = "wanikaniReviews";
    /** Bunpro's streak of the item at the last synchronization. */
    static final String BUNPRO_STREAK = "bunproStreak";

    /** One lock per service and profile: a synchronization of a profile waits for the one that runs. */
    private static final Map<String, ReentrantLock> LOCKS = new ConcurrentHashMap<>();

    private OutsidePractice() {
    }

    /**
     * The lock of the synchronizations of the profile with the service: the one started by hand and the hourly one in
     * the background ({@code OutsideSyncServiceImpl}) must not run at the same time.
     */
    static ReentrantLock lock(String service, Long profileId) {
        return LOCKS.computeIfAbsent(service + ":" + profileId, _ -> new ReentrantLock());
    }

    /** Answers to the item at {@code index} of the items to store. */
    record Pending(int index, long right, long wrong, SrsLevel before, SrsLevel after, Date reviewed) {
    }

    /** The answers of the items once stored ({@code saved} in the order of the items to store). */
    static List<OutsideReview> reviews(List<Pending> pending, List<? extends SrsEntity> saved) {
        List<OutsideReview> reviews = new ArrayList<>(pending.size());
        for (Pending answers : pending) {
            reviews.add(new OutsideReview(saved.get(answers.index()), answers.right(), answers.wrong(),
                    answers.before(), answers.after(), answers.reviewed()));
        }
        return reviews;
    }

    /** WaniKani's counts of the item at the last synchronization, null when there were none. */
    static long[] waniKaniCounts(JsonObject details) {
        JsonElement value = details.get(WANIKANI_REVIEWS);
        if (value == null || !value.isJsonArray() || value.getAsJsonArray().size() != 2) {
            return null;
        }
        JsonArray counts = value.getAsJsonArray();
        return new long[]{counts.get(0).getAsLong(), counts.get(1).getAsLong()};
    }

    static void setWaniKaniCounts(JsonObject details, long right, long wrong) {
        JsonArray counts = new JsonArray();
        counts.add(right);
        counts.add(wrong);
        details.add(WANIKANI_REVIEWS, counts);
    }

    /** Bunpro's streak of the item at the last synchronization, null when there was none. */
    static Integer bunproStreak(JsonObject details) {
        JsonElement value = details.get(BUNPRO_STREAK);
        return value == null || !value.isJsonPrimitive() ? null : value.getAsInt();
    }

    static void setBunproStreak(JsonObject details, int streak) {
        details.addProperty(BUNPRO_STREAK, streak);
    }

    /**
     * The answers between the counts of the last synchronization and these. Without earlier counts only an item that
     * was not learned before ({@code before} {@link SrsLevel#NONE}: new on WaniKani since) counts from zero; one already
     * learned had its counts before the app kept them, so nothing is recorded. Nothing either when a count went down
     * (a reset on WaniKani).
     */
    static Pending waniKaniAnswers(int index, long[] old, long right, long wrong, SrsLevel before, SrsLevel after,
                                   Date reviewed) {
        long[] base = old != null ? old : before == SrsLevel.NONE ? new long[2] : null;
        if (base == null) {
            return null;
        }
        long newRight = right - base[0];
        long newWrong = wrong - base[1];
        if (newRight < 0 || newWrong < 0 || newRight + newWrong == 0) {
            return null;
        }
        return new Pending(index, newRight, newWrong, before, after, reviewed);
    }

    /**
     * The answers that moved a Bunpro streak: every step up a right answer, a step down one wrong answer (Bunpro lowers
     * the streak on a miss). Without an earlier streak only an item not learned before counts, as its first answers.
     */
    static Pending bunproAnswers(int index, Integer old, int streak, SrsLevel before, SrsLevel after) {
        int base;
        if (old != null) {
            base = old;
        } else if (before == SrsLevel.NONE) {
            base = 0;
        } else {
            return null;
        }
        if (streak > base) {
            return new Pending(index, streak - base, 0, before, after, null);
        }
        if (streak < base) {
            return new Pending(index, 0, 1, before, after, null);
        }
        return null;
    }
}
