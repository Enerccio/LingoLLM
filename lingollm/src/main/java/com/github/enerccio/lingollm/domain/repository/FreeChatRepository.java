package com.github.enerccio.lingollm.domain.repository;

import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.List;

public interface FreeChatRepository extends LanguageBoundRepository<FreeChat> {

    /**
     * @return the chats of the user in the profile that no lesson owns ({@code Lesson.chat}), newest first
     */
    List<FreeChat> findFreeNewestFirst(User user, Language language) throws Exception;

}
