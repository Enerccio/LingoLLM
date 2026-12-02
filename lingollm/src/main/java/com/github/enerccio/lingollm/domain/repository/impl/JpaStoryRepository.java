package com.github.enerccio.lingollm.domain.repository.impl;

import com.github.enerccio.lingollm.domain.model.impl.Story;
import com.github.enerccio.lingollm.domain.repository.StoryRepository;

public class JpaStoryRepository extends JpaLanguageBoundRepository<Story> implements StoryRepository {

    @Override
    protected Class<Story> getEntityClass() {
        return Story.class;
    }

}
