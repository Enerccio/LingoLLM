package com.github.enerccio.lingollm.domain.repository;

import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.time.LocalDate;
import java.util.List;

public interface LessonRepository extends LanguageBoundRepository<Lesson> {

    /**
     * @return the lessons of the kind of the language profile of the user for the day, oldest first
     */
    List<Lesson> findByDay(User user, Language language, LocalDate day, LessonKind kind) throws Exception;

    /**
     * @return the lessons of the language profile of the user, newest first
     */
    List<Lesson> findNewestFirst(User user, Language language) throws Exception;

    /**
     * @return the lessons of the topic (not deleted), of every owner: the caller checks the topic is the user's
     */
    List<Lesson> findByTopic(ComplexTopic topic) throws Exception;

}
