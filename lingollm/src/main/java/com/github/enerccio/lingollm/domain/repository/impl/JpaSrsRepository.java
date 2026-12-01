package com.github.enerccio.lingollm.domain.repository.impl;

import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.model.ReversibleSrsEntity;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.SrsRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.Date;
import java.util.List;

public abstract class JpaSrsRepository<T extends SrsEntity> extends JpaLanguageBoundRepository<T>
        implements SrsRepository<T> {

    @Override
    public List<T> findDue(User user, Language language, Date now, int limit, SrsDirection direction)
            throws Exception {
        boolean reverse = direction == SrsDirection.REVERSE;
        if (limit <= 0 || reverse && !ReversibleSrsEntity.class.isAssignableFrom(getEntityClass())) {
            return List.of();
        }
        String next = reverse ? "e.reverseNextReview" : "e.nextReview";
        List<T> due = entityManager.createQuery("SELECT e FROM " + getEntityType()
                        + " e WHERE e.deleted = false AND e.owner.id = :owner AND e.language.id = :language"
                        + " AND " + next + " IS NOT NULL AND " + next + " <= :now ORDER BY " + next + ", e.id",
                        getEntityClass())
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .setParameter("now", now)
                .setMaxResults(limit)
                .getResultList();
        for (T entity : due) {
            hydrate(entity);
        }
        return due;
    }

}
