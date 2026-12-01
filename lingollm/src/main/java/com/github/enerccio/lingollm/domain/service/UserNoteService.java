package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.UserNote;
import com.github.enerccio.lingollm.domain.repository.UserNoteRepository;

import java.util.List;

/**
 * The notes of the learner in a language profile.
 */
public interface UserNoteService extends LanguageBoundService<UserNote, UserNoteRepository> {

    /**
     * @return the notes of the current user in the profile, the newest change first
     */
    List<UserNote> findNewestFirst(Language language) throws Exception;

    /**
     * @return the notes of the current user in the profile marked for the lesson planner, oldest first
     */
    List<UserNote> findForLessonPlanner(Language language) throws Exception;
}
