package com.github.enerccio.lingollm.domain.collections;

/** Where an answer recorded in the review history ({@code ReviewRecord}) was given. */
public enum ReviewSource {
    /** A card of the Study tab (a deck or all due cards). */
    STUDY,
    /** An exercise of a lesson. */
    LESSON,
    /** The random test of the Writing tab (its failed glyphs lowered). */
    RANDOM_TEST
}
