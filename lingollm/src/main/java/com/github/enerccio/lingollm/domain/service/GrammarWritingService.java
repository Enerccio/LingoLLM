package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;

/**
 * Has the model write a grammar point: the explanation (an article) and example sentences with the grammar marked
 * ({@code Grammar.getSentences()}), which the grammar reviews blank.
 */
public interface GrammarWritingService {

    /** How many example sentences one request writes. */
    int SENTENCES = 5;

    /** How many times the model is asked before the writing fails. */
    int MAX_ATTEMPTS = 3;

    /** Gets the grammar point when it is written and saved, or why not. Called on another thread. */
    interface GrammarCallback {

        void onWritten(Grammar grammar) throws Exception;

        void onError(Throwable error) throws Exception;

        default void onCancel() throws Exception {
        }
    }

    /**
     * Starts writing. The call returns at once (the request is sent from the calling thread); the callback gets the
     * saved grammar point later. The new sentences are added to those it has (the model is told them, so it doesn't
     * repeat them); a sentence whose target is not part of it, or one it has already, is asked for again.
     *
     * @param explanation whether the explanation is written too (it replaces the old one); else only sentences
     * @return cancels the writing
     */
    CancellationToken write(Grammar grammar, AI ai, boolean explanation, GrammarCallback callback) throws Exception;
}
