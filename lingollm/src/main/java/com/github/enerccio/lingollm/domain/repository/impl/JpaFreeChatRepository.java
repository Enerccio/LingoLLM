package com.github.enerccio.lingollm.domain.repository.impl;

import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.FreeChatRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.List;

public class JpaFreeChatRepository extends JpaLanguageBoundRepository<FreeChat> implements FreeChatRepository {

    @Override
    protected Class<FreeChat> getEntityClass() {
        return FreeChat.class;
    }

    @Override
    public List<FreeChat> findFreeNewestFirst(User user, Language language) throws Exception {
        List<FreeChat> chats = entityManager.createQuery("SELECT e FROM FreeChat e WHERE e.deleted = false"
                        + " AND e.owner.id = :owner AND e.language.id = :language"
                        + " AND NOT EXISTS (SELECT l FROM Lesson l WHERE l.chat = e)"
                        + " ORDER BY e.creation DESC, e.id DESC", FreeChat.class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .getResultList();
        for (FreeChat chat : chats) {
            hydrate(chat);
        }
        return chats;
    }

}
