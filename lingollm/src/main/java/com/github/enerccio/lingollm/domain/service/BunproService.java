package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.loc.LL_L;

/**
 * Takes the grammar points and the vocabulary the learner studies on Bunpro, with their SRS levels, into a Japanese
 * language profile. Bunpro has no public API: this reads the API of its website ({@code api.bunpro.jp/api/frontend})
 * with the API key of the Bunpro settings, which Bunpro allows but does not support. Every review of the stages
 * beginner to master is read; its streak (0-12) becomes a {@link com.github.enerccio.lingollm.domain.collections.SrsLevel}.
 * <ul>
 *     <li>A grammar point is found by its Bunpro id, else by its pattern, else made: pattern, reading, meaning and
 *     the JLPT level (as CEFR) of Bunpro.</li>
 *     <li>A vocabulary item becomes the word of the JLPT lists written and read so, or a new word with the reading
 *     and meanings of Bunpro.</li>
 * </ul>
 * Only the grammar points and words that change are stored. Their streaks are kept on them too: from the second
 * synchronization of a profile on, how a streak moved since the last one is recorded in the review history as practice
 * outside the app ({@code ReviewSource.BUNPRO}): every step up a right answer, a step down one wrong answer.
 */
public interface BunproService {

    /**
     * What a synchronization did.
     *
     * @param grammarReviews    the grammar reviews of the account
     * @param grammarUpdated    the grammar points that changed (or were added)
     * @param vocabularyReviews the vocabulary reviews of the account
     * @param wordsUpdated      the words that changed (or were added)
     * @param practice          the answers given on Bunpro since the last synchronization (as the streaks moved),
     *                          recorded in the review history
     */
    record SyncResult(int grammarReviews, int grammarUpdated, int vocabularyReviews, int wordsUpdated, int practice) {
    }

    /** The steps of a synchronization, in their order. */
    enum SyncStep {
        /** The grammar reviews of the account are read. */
        GRAMMAR_READING,
        /** The changed grammar points are stored. */
        GRAMMAR_SAVING,
        /** The vocabulary reviews of the account are read. */
        VOCABULARY_READING,
        /** The changed words are stored. */
        VOCABULARY_SAVING;

        /** The key of the text that says what the step does. */
        public LL_L getLabel() {
            return switch (this) {
                case GRAMMAR_READING -> LL_L.ENUM_BUNPRO_STEP_GRAMMAR_READING;
                case GRAMMAR_SAVING -> LL_L.ENUM_BUNPRO_STEP_GRAMMAR_SAVING;
                case VOCABULARY_READING -> LL_L.ENUM_BUNPRO_STEP_VOCABULARY_READING;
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

    /** The synchronization failed: the key was refused ({@link #isUnauthorized()}) or Bunpro could not be read. */
    class BunproException extends Exception {

        private final boolean unauthorized;

        public BunproException(String message, boolean unauthorized) {
            super(message);
            this.unauthorized = unauthorized;
        }

        public BunproException(String message, Throwable cause) {
            super(message, cause);
            this.unauthorized = false;
        }

        public boolean isUnauthorized() {
            return unauthorized;
        }
    }

    /**
     * Reads the grammar and vocabulary reviews of the Bunpro account of the key and stores them in the profile (of the
     * current user). Runs the HTTP requests outside of a transaction; it takes a while, Bunpro limits how fast it may
     * be asked (an answer 429 is waited out and asked again).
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
