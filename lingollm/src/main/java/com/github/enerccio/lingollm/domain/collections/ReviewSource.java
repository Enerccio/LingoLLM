package com.github.enerccio.lingollm.domain.collections;

/** Where an answer recorded in the review history ({@code ReviewRecord}) was given. */
public enum ReviewSource {
    /** A card of the Study tab (a deck or all due cards). */
    STUDY,
    /** An exercise of a lesson. */
    LESSON,
    /** The random test of the Writing tab (its failed glyphs lowered). */
    RANDOM_TEST,
    /**
     * Practice on WaniKani, seen by its synchronization: the answers counted by WaniKani's review statistics since the
     * last synchronization.
     */
    WANIKANI,
    /** Practice on Bunpro, seen by its synchronization: how the streak of an item moved since the last one. */
    BUNPRO;

    /** Whether the answer was given outside the app (and only seen by a synchronization). */
    public boolean isOutside() {
        return this == WANIKANI || this == BUNPRO;
    }
}
