package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.Language;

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
    SyncResult synchronize(Language language, String apiKey) throws Exception;

}
