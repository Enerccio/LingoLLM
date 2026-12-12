package com.github.enerccio.lingollm.domain.repository.impl;

import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.repository.ComplexTopicRepository;

import java.util.List;

public class JpaComplexTopicRepository extends JpaLanguageBoundRepository<ComplexTopic> implements ComplexTopicRepository {

    @Override
    protected Class<ComplexTopic> getEntityClass() {
        return ComplexTopic.class;
    }

    @Override
    public List<ComplexTopic> findUnfinishedOfEveryUser() throws Exception {
        List<ComplexTopic> topics = entityManager.createQuery("SELECT e FROM ComplexTopic e WHERE e.deleted = false"
                        + " AND e.finished = false AND e.owner.deleted = false ORDER BY e.id", ComplexTopic.class)
                .getResultList();
        for (ComplexTopic topic : topics) {
            hydrate(topic);
        }
        return topics;
    }
}
