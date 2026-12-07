package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.Language;

/**
 * Synchronizes every Japanese language profile that has a WaniKani or a Bunpro API key stored with that service, in
 * the background, as the user the profile belongs to: what the learner changed there (levels, new items, the practice
 * since the last synchronization) comes over without a click. The scheduler ({@code OutsideSyncScheduler}) calls
 * {@link #synchronizeAll()} every hour; the synchronization started by hand works as before, a synchronization of one
 * profile with one service waits for the one that runs.
 */
public interface OutsideSyncService {

    /**
     * What one round did.
     *
     * @param waniKani the profiles synchronized with WaniKani
     * @param bunpro   the profiles synchronized with Bunpro
     * @param failed   the synchronizations that failed (a refused key, the service could not be read); logged
     */
    record Round(int waniKani, int bunpro, int failed) {
    }

    /**
     * Synchronizes every profile with a stored key, one after another. A failure of one profile is logged and does
     * not stop the others.
     */
    Round synchronizeAll();

    /**
     * Synchronizes one profile (of any user) with the services it has a key of, as its owner: what
     * {@link #synchronizeAll()} does for each profile. The thread needs no request context.
     */
    Round synchronize(Language profile);

}
