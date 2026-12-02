package com.github.enerccio.lingollm.domain.repository.impl;

import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.FreeChatMessage;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.LearningUsageRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import jakarta.persistence.EntityManager;

import java.util.Date;
import java.util.List;

public class JpaLearningUsageRepository implements LearningUsageRepository {

    private static final String WHERE = " e WHERE e.deleted = false AND e.owner.id = :owner AND e.language.id = :language";

    private EntityManager entityManager;

    public void setEntityManager(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Review> reviews(User user, Language language, Date from, Date to) throws Exception {
        return entityManager.createQuery("SELECT e.reviewed, e.itemType, e.source, e.correct, e.levelBefore,"
                        + " e.levelAfter FROM ReviewRecord" + WHERE + " AND e.reviewed >= :from AND e.reviewed < :to",
                        Object[].class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .setParameter("from", from)
                .setParameter("to", to)
                .getResultList().stream()
                .map(row -> new Review((Date) row[0], (DeckCardType) row[1], (ReviewSource) row[2],
                        Boolean.TRUE.equals(row[3]), (SrsLevel) row[4], (SrsLevel) row[5]))
                .toList();
    }

    @Override
    public List<Date> testsStarted(User user, Language language, Date from, Date to) throws Exception {
        return created("TestResult", user, language, from, to);
    }

    @Override
    public List<Date> stories(User user, Language language, Date from, Date to) throws Exception {
        return created("Story", user, language, from, to);
    }

    @Override
    public List<Date> learnerMessages(User user, Language language, Date from, Date to) throws Exception {
        // who wrote a message is an extended attribute: the messages are read whole
        return entityManager.createQuery("SELECT e FROM FreeChatMessage" + WHERE
                        + " AND e.creation >= :from AND e.creation < :to", FreeChatMessage.class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .setParameter("from", from)
                .setParameter("to", to)
                .getResultList().stream()
                .filter(message -> message.getRole() == LLMRole.USER)
                .map(FreeChatMessage::getCreation)
                .toList();
    }

    private List<Date> created(String entity, User user, Language language, Date from, Date to) {
        return entityManager.createQuery("SELECT e.creation FROM " + entity + WHERE
                        + " AND e.creation >= :from AND e.creation < :to", Date.class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .setParameter("from", from)
                .setParameter("to", to)
                .getResultList();
    }
}
