package com.github.enerccio.lingollm.domain.service.dto;

import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;

/**
 * What the learner did in a profile on one day ({@code LearningUsageService}): the logins, finished lessons and SRS changes of
 * the daily statistics, the reviews of the review history (right and wrong by source and by kind of item, and how they
 * moved the SRS levels), the tests started, the stories written and the messages the learner wrote to the model. The
 * days of several profiles add up with {@link #add}.
 */
public final class DailyUsage {

    private final LocalDate day;
    private int logins;
    private int lessons;
    private int wordSrsChanges;
    private int grammarSrsChanges;
    private final Map<GlyphScript, Integer> glyphSrsChanges = new EnumMap<>(GlyphScript.class);
    private final Map<ReviewSource, long[]> bySource = new EnumMap<>(ReviewSource.class);
    private final Map<DeckCardType, long[]> byType = new EnumMap<>(DeckCardType.class);
    private int started;
    private int levelUps;
    private int levelDowns;
    private int burned;
    private int tests;
    private int stories;
    private int chatMessages;

    public DailyUsage(LocalDate day) {
        this.day = day;
    }

    public LocalDate getDay() {
        return day;
    }

    /** Counts a graded answer: its source, kind and how it moved the level of the item. */
    public void addReview(ReviewSource source, DeckCardType type, boolean correct, SrsLevel before, SrsLevel after) {
        if (source != null) {
            count(bySource.computeIfAbsent(source, key -> new long[2]), correct);
        }
        if (type != null) {
            count(byType.computeIfAbsent(type, key -> new long[2]), correct);
        }
        SrsLevel from = before == null ? SrsLevel.NONE : before;
        SrsLevel to = after == null ? from : after;
        if (from == SrsLevel.NONE && to != SrsLevel.NONE) {
            started++;
        }
        if (to.ordinal() > from.ordinal()) {
            levelUps++;
        } else if (to.ordinal() < from.ordinal()) {
            levelDowns++;
        }
        if (to == SrsLevel.BURNED && from != SrsLevel.BURNED) {
            burned++;
        }
    }

    private static void count(long[] counts, boolean correct) {
        counts[correct ? 0 : 1]++;
    }

    /** Adds the counts of another day (of another profile). */
    public void add(DailyUsage other) {
        logins += other.logins;
        lessons += other.lessons;
        wordSrsChanges += other.wordSrsChanges;
        grammarSrsChanges += other.grammarSrsChanges;
        other.glyphSrsChanges.forEach((script, changes) -> glyphSrsChanges.merge(script, changes, Integer::sum));
        other.bySource.forEach((source, counts) -> merge(bySource.computeIfAbsent(source, key -> new long[2]), counts));
        other.byType.forEach((type, counts) -> merge(byType.computeIfAbsent(type, key -> new long[2]), counts));
        started += other.started;
        levelUps += other.levelUps;
        levelDowns += other.levelDowns;
        burned += other.burned;
        tests += other.tests;
        stories += other.stories;
        chatMessages += other.chatMessages;
    }

    private static void merge(long[] into, long[] counts) {
        into[0] += counts[0];
        into[1] += counts[1];
    }

    /** Whether nothing happened on the day. */
    public boolean isEmpty() {
        return logins == 0 && lessons == 0 && getSrsChanges() == 0 && getReviews().total() == 0 && tests == 0
                && stories == 0 && chatMessages == 0;
    }

    /** All the reviews of the day. */
    public ReviewCounts getReviews() {
        long right = 0;
        long wrong = 0;
        for (long[] counts : bySource.values()) {
            right += counts[0];
            wrong += counts[1];
        }
        return new ReviewCounts(right, wrong);
    }

    /** The reviews by where they were answered (the sources without any left out). */
    public Map<ReviewSource, ReviewCounts> getReviewsBySource() {
        Map<ReviewSource, ReviewCounts> counts = new EnumMap<>(ReviewSource.class);
        bySource.forEach((source, value) -> counts.put(source, new ReviewCounts(value[0], value[1])));
        return counts;
    }

    /** The reviews by the kind of item (the kinds without any left out). */
    public Map<DeckCardType, ReviewCounts> getReviewsByType() {
        Map<DeckCardType, ReviewCounts> counts = new EnumMap<>(DeckCardType.class);
        byType.forEach((type, value) -> counts.put(type, new ReviewCounts(value[0], value[1])));
        return counts;
    }

    /** All the SRS changes of the day (words, glyphs, grammar). */
    public int getSrsChanges() {
        return wordSrsChanges + grammarSrsChanges + glyphSrsChanges.values().stream().mapToInt(Integer::intValue).sum();
    }

    public int getLogins() {
        return logins;
    }

    public void setLogins(int logins) {
        this.logins = logins;
    }

    public int getLessons() {
        return lessons;
    }

    public void setLessons(int lessons) {
        this.lessons = lessons;
    }

    public int getWordSrsChanges() {
        return wordSrsChanges;
    }

    public void setWordSrsChanges(int wordSrsChanges) {
        this.wordSrsChanges = wordSrsChanges;
    }

    public int getGrammarSrsChanges() {
        return grammarSrsChanges;
    }

    public void setGrammarSrsChanges(int grammarSrsChanges) {
        this.grammarSrsChanges = grammarSrsChanges;
    }

    /** The SRS changes by script (the scripts without any left out). */
    public Map<GlyphScript, Integer> getGlyphSrsChanges() {
        return Map.copyOf(glyphSrsChanges);
    }

    public void setGlyphSrsChanges(GlyphScript script, int changes) {
        if (changes == 0) {
            glyphSrsChanges.remove(script);
        } else {
            glyphSrsChanges.put(script, changes);
        }
    }

    /** Items answered for the first time (their level left {@code NONE}). */
    public int getStarted() {
        return started;
    }

    /** Answers that raised the level of the item. */
    public int getLevelUps() {
        return levelUps;
    }

    /** Answers that lowered the level of the item. */
    public int getLevelDowns() {
        return levelDowns;
    }

    /** Answers that burned the item. */
    public int getBurned() {
        return burned;
    }

    /** Tests started (any kind: level, practice, lesson, story). */
    public int getTests() {
        return tests;
    }

    public void addTest() {
        tests++;
    }

    /** Stories the model wrote. */
    public int getStories() {
        return stories;
    }

    public void addStory() {
        stories++;
    }

    /** Messages the learner wrote in chats (free chats and the chats of lessons). */
    public int getChatMessages() {
        return chatMessages;
    }

    public void addChatMessage() {
        chatMessages++;
    }
}
