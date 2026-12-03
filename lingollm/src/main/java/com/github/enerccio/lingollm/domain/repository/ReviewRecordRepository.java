package com.github.enerccio.lingollm.domain.repository;

import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.ReviewRecord;
import com.github.enerccio.lingollm.domain.service.dto.ReviewCounts;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.Date;
import java.util.List;
import java.util.Map;

public interface ReviewRecordRepository extends LanguageBoundRepository<ReviewRecord> {

    /**
     * @return the newest record of the item the given way (of the copy, when {@code copyId} is not null, whatever its
     * item; else of the item itself), null when there is none
     */
    ReviewRecord findLast(User user, Language language, DeckCardType type, Long itemId, Long copyId,
                          SrsDirection direction) throws Exception;

    /** @return the records of an item (its copies too), newest first */
    List<ReviewRecord> findForItem(User user, Language language, DeckCardType type, Long itemId) throws Exception;

    /** @return the right and wrong answers per item id of the type (copies and both ways counted) */
    Map<Long, ReviewCounts> countByItem(User user, Language language, DeckCardType type) throws Exception;

    /**
     * @param outside whether the answers given outside the app are counted instead of those given in it
     * @return the right and wrong answers of the profile reviewed from {@code from} (included) to {@code to} (not)
     */
    ReviewCounts count(User user, Language language, Date from, Date to, boolean outside) throws Exception;

    /** @return at most {@code limit} wrong answers of the profile reviewed at or after {@code since}, newest first */
    List<ReviewRecord> findWrong(User user, Language language, Date since, int limit) throws Exception;
}
