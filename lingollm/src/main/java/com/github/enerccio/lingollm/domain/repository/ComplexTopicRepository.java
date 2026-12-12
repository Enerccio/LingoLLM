package com.github.enerccio.lingollm.domain.repository;

import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;

import java.util.List;

public interface ComplexTopicRepository extends LanguageBoundRepository<ComplexTopic> {

    /** @return the topics of every user that are not finished (nor deleted), oldest first */
    List<ComplexTopic> findUnfinishedOfEveryUser() throws Exception;
}
