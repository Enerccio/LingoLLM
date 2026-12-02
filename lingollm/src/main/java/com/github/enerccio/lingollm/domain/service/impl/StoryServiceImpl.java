package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Story;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.repository.StoryRepository;
import com.github.enerccio.lingollm.domain.service.StoryService;
import com.github.enerccio.lingollm.domain.service.TestService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Comparator;
import java.util.List;

public class StoryServiceImpl extends LanguageBoundServiceImpl<Story, StoryRepository> implements StoryService {

    @Autowired
    private TestService testService;

    @Override
    @CommonTxReadOnly
    public List<Story> findNewestFirst(Language language) throws Exception {
        if (language == null || language.getId() == null) {
            return List.of();
        }
        return findAllForUser(language).stream()
                .sorted(Comparator.comparing(Story::getCreation, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Story::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    @Override
    @CommonTxReadOnly
    public Test findTest(Story story) throws Exception {
        Story loaded = story == null || story.getId() == null ? null : find(story.getId());
        return loaded == null || loaded.getTest() == null ? null : testService.find(loaded.getTest().getId());
    }

    /** Deleting a story deletes (soft or hard, like the story) its questions. */
    @Override
    @CommonTx
    public Story delete(Story story, boolean hard) throws Exception {
        if (story != null && story.getId() != null) {
            Story loaded = find(story.getId());
            if (loaded != null && loaded.getTest() != null) {
                Test test = testService.find(loaded.getTest().getId());
                if (test != null) {
                    testService.delete(test, hard);
                }
            }
        }
        return super.delete(story, hard);
    }
}
