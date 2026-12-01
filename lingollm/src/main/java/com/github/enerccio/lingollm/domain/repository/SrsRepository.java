package com.github.enerccio.lingollm.domain.repository;

import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.Date;
import java.util.List;

/** The repository of what the learner practises with SRS levels (glyphs, words, grammar points). */
public interface SrsRepository<T extends SrsEntity> extends LanguageBoundRepository<T> {

    /**
     * @return at most {@code limit} items of the language profile of the user whose review is due at {@code now}, the
     * longest overdue first (items without a scheduled review are never due)
     */
    default List<T> findDue(User user, Language language, Date now, int limit) throws Exception {
        return findDue(user, language, now, limit, SrsDirection.FORWARD);
    }

    /**
     * @return as {@link #findDue(User, Language, Date, int)}, by the schedule of the direction (nothing for
     * {@link SrsDirection#REVERSE} of items that are practised only forward)
     */
    List<T> findDue(User user, Language language, Date now, int limit, SrsDirection direction) throws Exception;

}
