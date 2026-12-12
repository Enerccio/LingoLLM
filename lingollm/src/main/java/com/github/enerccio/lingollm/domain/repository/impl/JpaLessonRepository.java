package com.github.enerccio.lingollm.domain.repository.impl;

import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.repository.LessonRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.time.LocalDate;
import java.util.List;

public class JpaLessonRepository extends JpaLanguageBoundRepository<Lesson> implements LessonRepository {

    private static final String WHERE = " e WHERE e.deleted = false AND e.owner.id = :owner AND e.language.id = :language";

    @Override
    protected Class<Lesson> getEntityClass() {
        return Lesson.class;
    }

    @Override
    public List<Lesson> findByDay(User user, Language language, LocalDate day, LessonKind kind) throws Exception {
        List<Lesson> lessons = entityManager.createQuery("SELECT e FROM Lesson" + WHERE
                        + " AND e.day = :day AND e.kind = :kind ORDER BY e.id", Lesson.class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .setParameter("day", day)
                .setParameter("kind", kind)
                .getResultList();
        for (Lesson lesson : lessons) {
            hydrate(lesson);
        }
        return lessons;
    }

    @Override
    public List<Lesson> findNewestFirst(User user, Language language) throws Exception {
        List<Lesson> lessons = entityManager.createQuery("SELECT e FROM Lesson" + WHERE + " ORDER BY e.day DESC, e.id DESC",
                        Lesson.class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .getResultList();
        for (Lesson lesson : lessons) {
            hydrate(lesson);
        }
        return lessons;
    }

    @Override
    public List<Lesson> findByTopic(ComplexTopic topic) throws Exception {
        List<Lesson> lessons = entityManager.createQuery("SELECT e FROM Lesson e WHERE e.deleted = false"
                        + " AND e.topic.id = :topic ORDER BY e.id", Lesson.class)
                .setParameter("topic", topic.getId())
                .getResultList();
        for (Lesson lesson : lessons) {
            hydrate(lesson);
        }
        return lessons;
    }

}
