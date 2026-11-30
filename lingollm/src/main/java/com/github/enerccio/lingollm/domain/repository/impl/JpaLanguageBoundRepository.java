package com.github.enerccio.lingollm.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;

import com.github.enerccio.lingollm.domain.model.LanguageBoundEntity;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.LanguageBoundRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.List;

public abstract class JpaLanguageBoundRepository<T extends LanguageBoundEntity> extends JpaExtendableRepository<T>
        implements LanguageBoundRepository<T> {

    @Override
    public List<T> findAll(User user, Language language) throws Exception {
        List<T> entities = entityManager.createQuery("SELECT e FROM " + getEntityType()
                        + " e WHERE e.deleted = false AND e.owner.id = :owner AND e.language.id = :language ORDER BY e.id", getEntityClass())
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .getResultList();
        for (T entity : entities) {
            hydrate(entity);
        }
        return entities;
    }

    @Override
    public int softDeleteByLanguage(Language language) throws Exception {
        return softDeleteWhere("e.language.id = :id", language == null ? null : language.getId());
    }

    /**
     * Soft deletes the rows of the condition (with the parameter {@code :id}) that are not deleted yet, one by one: each gets
     * the restore point of the transaction ({@code RestorePoints}), which a bulk {@code UPDATE} can't write into the extended
     * content. So a restore brings back what this delete took and leaves what was deleted before it in the trash.
     *
     * @return how many rows were deleted
     */
    protected int softDeleteWhere(String condition, Long id) throws Exception {
        if (id == null) {
            return 0;
        }
        List<T> rows = entityManager.createQuery("SELECT e FROM " + getEntityType() + " e WHERE " + condition
                        + " AND e.deleted = false", getEntityClass())
                .setParameter("id", id)
                .getResultList();
        for (T row : rows) {
            hydrate(row);
            delete(row, false);
        }
        return rows.size();
    }

    @Override
    public List<Long> findAllIds(User user, Language language) throws Exception {
        return entityManager.createQuery("SELECT e.id FROM " + getEntityType()
                        + " e WHERE e.deleted = false AND e.owner.id = :owner AND e.language.id = :language ORDER BY e.id", Long.class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .getResultList();
    }

}
