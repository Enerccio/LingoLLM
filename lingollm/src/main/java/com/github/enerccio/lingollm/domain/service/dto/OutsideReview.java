package com.github.enerccio.lingollm.domain.service.dto;

import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.SrsEntity;

import java.util.Date;

/**
 * Answers to an item given outside the app (WaniKani, Bunpro) that a synchronization saw since the one before: how many
 * were right and wrong, the level of the item before and after, and when (null: at the synchronization).
 */
public record OutsideReview(SrsEntity item, long right, long wrong, SrsLevel before, SrsLevel after, Date reviewed) {

    public long total() {
        return right + wrong;
    }
}
