package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Story;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.repository.StoryRepository;

import java.util.List;

/**
 * The stories of the learner in a language profile (the tab Fiction). Deleting a story deletes its questions too.
 */
public interface StoryService extends LanguageBoundService<Story, StoryRepository> {

    /** @return the stories of the current user in the profile, the newest first */
    List<Story> findNewestFirst(Language language) throws Exception;

    /** @return the questions of the story, null when they are not written */
    Test findTest(Story story) throws Exception;
}
