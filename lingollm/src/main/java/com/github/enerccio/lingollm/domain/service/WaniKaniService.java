package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.Language;

/**
 * Takes the SRS levels of kanji over from WaniKani (API v2): every kanji of the account that is in the Jōyō list gets
 * the level of its WaniKani assignment in the language profile. Only the kanji whose level changes are stored.
 */
public interface WaniKaniService {

    /** What a synchronization did. */
    record SyncResult(int assignments, int updated) {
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
     * Reads the kanji assignments of the WaniKani account of the key and stores their levels in the profile (of the
     * current user). Runs the HTTP requests outside of a transaction, it takes a few seconds.
     *
     * @return how many kanji assignments WaniKani has and how many glyphs changed
     */
    SyncResult synchronize(Language language, String apiKey) throws Exception;

}
