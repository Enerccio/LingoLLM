package com.github.enerccio.lingollm.domain.repository.impl;

import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.repository.TestResultRepository;

import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.List;

public class JpaTestResultRepository extends JpaLanguageBoundRepository<TestResult> implements TestResultRepository {

    @Override
    protected Class<TestResult> getEntityClass() {
        return TestResult.class;
    }

    @Override
    public List<TestResult> findByTest(Test test) throws Exception {
        List<TestResult> results = entityManager.createQuery("SELECT e FROM TestResult e WHERE e.deleted = false"
                        + " AND e.test.id = :test ORDER BY e.creation, e.id", TestResult.class)
                .setParameter("test", test.getId())
                .getResultList();
        for (TestResult result : results) {
            hydrate(result);
        }
        return results;
    }

    @Override
    public List<TestResult> findUnfinished(User user, Language language, TestType type) throws Exception {
        return findByState(user, language, type, false);
    }

    @Override
    public List<TestResult> findFinished(User user, Language language, TestType type) throws Exception {
        return findByState(user, language, type, true);
    }

    private List<TestResult> findByState(User user, Language language, TestType type, boolean finished) throws Exception {
        List<TestResult> results = entityManager.createQuery("SELECT e FROM TestResult e WHERE e.deleted = false"
                        + " AND e.finished = :finished AND e.owner.id = :owner AND e.language.id = :language"
                        + " AND e.test.deleted = false AND e.test.type = :type ORDER BY e.creation DESC, e.id DESC", TestResult.class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .setParameter("type", type)
                .setParameter("finished", finished)
                .getResultList();
        for (TestResult result : results) {
            hydrate(result);
        }
        return results;
    }

    @Override
    public List<TestResult> findByLanguage(User user, Language language) throws Exception {
        List<TestResult> results = entityManager.createQuery("SELECT e FROM TestResult e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.language.id = :language AND e.test.deleted = false"
                        + " ORDER BY e.creation DESC, e.id DESC", TestResult.class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .getResultList();
        for (TestResult result : results) {
            hydrate(result);
        }
        return results;
    }

    @Override
    public int softDeleteByTest(Test test) throws Exception {
        return softDeleteWhere("e.test.id = :id", test == null ? null : test.getId());
    }

    @Override
    public int hardDeleteByTest(Test test) {
        if (test == null || test.getId() == null) {
            return 0;
        }
        return entityManager.createQuery("DELETE FROM TestResult e WHERE e.test.id = :test")
                .setParameter("test", test.getId())
                .executeUpdate();
    }

}
