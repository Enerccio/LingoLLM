package com.github.enerccio.lingollm.domain.repository.impl;

import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.ReviewRecord;
import com.github.enerccio.lingollm.domain.repository.ReviewRecordRepository;
import com.github.enerccio.lingollm.domain.service.dto.ReviewCounts;
import com.github.enerccio.llm.commons.domain.security.model.User;
import jakarta.persistence.TypedQuery;

import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class JpaReviewRecordRepository extends JpaLanguageBoundRepository<ReviewRecord>
        implements ReviewRecordRepository {

    private static final String WHERE = " e WHERE e.deleted = false AND e.owner.id = :owner AND e.language.id = :language";
    private static final String RIGHT = "SUM(CASE WHEN e.correct = true THEN 1 ELSE 0 END)";

    @Override
    protected Class<ReviewRecord> getEntityClass() {
        return ReviewRecord.class;
    }

    @Override
    public ReviewRecord findLast(User user, Language language, DeckCardType type, Long itemId, Long copyId,
                                 SrsDirection direction) throws Exception {
        TypedQuery<ReviewRecord> query = entityManager.createQuery("SELECT e FROM ReviewRecord" + WHERE
                        + " AND e.itemType = :type AND e.direction = :direction AND "
                        + (copyId == null ? "e.itemId = :item AND e.copyId IS NULL" : "e.copyId = :copy")
                        + " ORDER BY e.reviewed DESC, e.id DESC", ReviewRecord.class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .setParameter("type", type)
                .setParameter("direction", direction)
                .setMaxResults(1);
        if (copyId != null) {
            query.setParameter("copy", copyId);
        } else {
            query.setParameter("item", itemId);
        }
        List<ReviewRecord> found = query.getResultList();
        if (found.isEmpty()) {
            return null;
        }
        hydrate(found.getFirst());
        return found.getFirst();
    }

    @Override
    public List<ReviewRecord> findForItem(User user, Language language, DeckCardType type, Long itemId)
            throws Exception {
        List<ReviewRecord> records = entityManager.createQuery("SELECT e FROM ReviewRecord" + WHERE
                        + " AND e.itemType = :type AND e.itemId = :item ORDER BY e.reviewed DESC, e.id DESC",
                        ReviewRecord.class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .setParameter("type", type)
                .setParameter("item", itemId)
                .getResultList();
        for (ReviewRecord record : records) {
            hydrate(record);
        }
        return records;
    }

    @Override
    public Map<Long, ReviewCounts> countByItem(User user, Language language, DeckCardType type) throws Exception {
        List<Object[]> rows = entityManager.createQuery("SELECT e.itemId, " + RIGHT + ", COUNT(e) FROM ReviewRecord"
                        + WHERE + " AND e.itemType = :type GROUP BY e.itemId", Object[].class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .setParameter("type", type)
                .getResultList();
        Map<Long, ReviewCounts> counts = new HashMap<>();
        for (Object[] row : rows) {
            long right = ((Number) row[1]).longValue();
            long total = ((Number) row[2]).longValue();
            counts.put(((Number) row[0]).longValue(), new ReviewCounts(right, total - right));
        }
        return counts;
    }

    @Override
    public ReviewCounts count(User user, Language language, Date from, Date to, boolean outside) throws Exception {
        List<ReviewSource> sources = Arrays.stream(ReviewSource.values())
                .filter(source -> source.isOutside() == outside).toList();
        Object[] row = entityManager.createQuery("SELECT " + RIGHT + ", COUNT(e) FROM ReviewRecord" + WHERE
                        + " AND e.reviewed >= :from AND e.reviewed < :to AND "
                        + (outside ? "e.source IN :sources" : "(e.source IS NULL OR e.source IN :sources)"),
                        Object[].class)
                .setParameter("sources", sources)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .setParameter("from", from)
                .setParameter("to", to)
                .getSingleResult();
        long total = row[1] == null ? 0 : ((Number) row[1]).longValue();
        long right = row[0] == null ? 0 : ((Number) row[0]).longValue();
        return new ReviewCounts(right, total - right);
    }

    @Override
    public List<ReviewRecord> findWrong(User user, Language language, Date since, int limit) throws Exception {
        return entityManager.createQuery("SELECT e FROM ReviewRecord" + WHERE
                        + " AND e.correct = false AND e.reviewed >= :since ORDER BY e.reviewed DESC, e.id DESC",
                        ReviewRecord.class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .setParameter("since", since)
                .setMaxResults(limit)
                .getResultList();
    }
}
