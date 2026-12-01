package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.UserNote;
import com.github.enerccio.lingollm.domain.repository.UserNoteRepository;
import com.github.enerccio.lingollm.domain.service.UserNoteService;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;

import java.util.Comparator;
import java.util.Date;
import java.util.List;

public class UserNoteServiceImpl extends LanguageBoundServiceImpl<UserNote, UserNoteRepository>
        implements UserNoteService {

    private static Date changed(UserNote note) {
        return note.getModification() != null ? note.getModification() : note.getCreation();
    }

    @Override
    @CommonTxReadOnly
    public List<UserNote> findNewestFirst(Language language) throws Exception {
        if (language == null || language.getId() == null) {
            return List.of();
        }
        return findAllForUser(language).stream()
                .sorted(Comparator.comparing(UserNoteServiceImpl::changed,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    @Override
    @CommonTxReadOnly
    public List<UserNote> findForLessonPlanner(Language language) throws Exception {
        if (language == null || language.getId() == null) {
            return List.of();
        }
        return findAllForUser(language).stream().filter(UserNote::isForLessonPlanner)
                .sorted(Comparator.comparing(UserNote::getCreation, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }
}
