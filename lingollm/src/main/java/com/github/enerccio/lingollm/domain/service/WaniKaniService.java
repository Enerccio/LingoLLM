package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.loc.LL_L;

/**
 * Takes the SRS levels over from WaniKani (API v2) into a language profile. Every kanji of the account that is in the
 * Jōyō list gets the level of its WaniKani assignment. Every vocabulary item (also the kana-only ones) gets it as a
 * {@code Word}: the word of the JLPT lists written and read so, or else a new word with the meanings and readings of
 * WaniKani. Only the glyphs and words whose level changes are stored.
 */
public interface WaniKaniService {

    /**
     * What a synchronization did.
     *
     * @param assignments           the kanji assignments of the account
     * @param updated               the kanji whose level changed
     * @param vocabularyAssignments the vocabulary assignments of the account
     * @param wordsUpdated          the words whose level changed (or that were added)
     */
    record SyncResult(int assignments, int updated, int vocabularyAssignments, int wordsUpdated) {
    }

    /** The steps of a synchronization, in their order. */
    enum SyncStep {
        /** The kanji subjects of WaniKani are read. */
        KANJI_SUBJECTS,
        /** The kanji assignments of the account are read. */
        KANJI_ASSIGNMENTS,
        /** The changed kanji are stored. */
        KANJI_SAVING,
        /** The vocabulary assignments of the account are read. */
        VOCABULARY_ASSIGNMENTS,
        /** The vocabulary subjects of the assignments are read. */
        VOCABULARY_SUBJECTS,
        /** The changed words are stored. */
        VOCABULARY_SAVING;

        /** The key of the text that says what the step does. */
        public LL_L getLabel() {
            return switch (this) {
                case KANJI_SUBJECTS -> LL_L.ENUM_WANIKANI_STEP_KANJI_SUBJECTS;
                case KANJI_ASSIGNMENTS -> LL_L.ENUM_WANIKANI_STEP_KANJI_ASSIGNMENTS;
                case KANJI_SAVING -> LL_L.ENUM_WANIKANI_STEP_KANJI_SAVING;
                case VOCABULARY_ASSIGNMENTS -> LL_L.ENUM_WANIKANI_STEP_VOCABULARY_ASSIGNMENTS;
                case VOCABULARY_SUBJECTS -> LL_L.ENUM_WANIKANI_STEP_VOCABULARY_SUBJECTS;
                case VOCABULARY_SAVING -> LL_L.ENUM_WANIKANI_STEP_VOCABULARY_SAVING;
            };
        }
    }

    /** Told how far a synchronization is; called on the thread of the synchronization. */
    @FunctionalInterface
    interface SyncProgress {

        /**
         * @param step  the step that runs
         * @param items how many objects the step has read (or stores) so far
         */
        void onProgress(SyncStep step, int items);
    }

    /** The synchronization failed: the key was refused ({@link #isUnauthorized()}) or WaniKani could not be read. */
    class WaniKaniException extends Exception {

        private final boolean unauthorized;

        public WaniKaniException(String message, boolean unauthorized) {
            super(message);
            this.unauthorized = unauthorized;
        }

        public WaniKaniException(String message, Throwable cause) {
            super(message, cause);
            this.unauthorized = false;
        }

        public boolean isUnauthorized() {
            return unauthorized;
        }
    }

    /**
     * Reads the kanji and vocabulary assignments of the WaniKani account of the key and stores their levels in the
     * profile (of the current user). Runs the HTTP requests outside of a transaction, it takes a few seconds.
     *
     * @return how many assignments WaniKani has and how many glyphs and words changed
     */
    default SyncResult synchronize(Language language, String apiKey) throws Exception {
        return synchronize(language, apiKey, (step, items) -> {
        });
    }

    /**
     * {@link #synchronize(Language, String)} that reports every step, and every page read, to {@code progress}.
     */
    SyncResult synchronize(Language language, String apiKey, SyncProgress progress) throws Exception;

}
