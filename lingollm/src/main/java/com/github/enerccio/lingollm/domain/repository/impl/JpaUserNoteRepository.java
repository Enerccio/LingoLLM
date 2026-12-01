package com.github.enerccio.lingollm.domain.repository.impl;

import com.github.enerccio.lingollm.domain.model.impl.UserNote;
import com.github.enerccio.lingollm.domain.repository.UserNoteRepository;

public class JpaUserNoteRepository extends JpaLanguageBoundRepository<UserNote> implements UserNoteRepository {

    @Override
    protected Class<UserNote> getEntityClass() {
        return UserNote.class;
    }

}
