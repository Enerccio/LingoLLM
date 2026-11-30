package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.repository.LanguageBoundRepository;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Base of the services of what the learner practises with SRS levels (glyphs, words, grammar points): a save whose
 * level changed is counted in the statistics of the day ({@link StatisticsService#recordSrsChange}), whichever way it
 * was saved (the dialog, a mass change, a synchronization).
 */
public abstract class SrsServiceImpl<T extends SrsEntity, R extends LanguageBoundRepository<T>>
        extends LanguageBoundServiceImpl<T, R> {

    @Autowired
    private StatisticsService statisticsService;

    @Override
    @CommonTx
    public T save(T t) throws Exception {
        boolean changed = t.isSrsLevelChanged();
        T saved = super.save(t);
        t.srsLevelSaved();
        saved.srsLevelSaved();
        if (changed) {
            statisticsService.recordSrsChange(saved);
        }
        return saved;
    }

}
