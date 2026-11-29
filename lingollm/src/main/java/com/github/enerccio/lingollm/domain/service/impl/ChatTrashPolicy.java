package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.model.impl.FreeChatMessage;
import com.github.enerccio.llm.commons.domain.service.CleanupService.EntityKey;
import com.github.enerccio.llm.commons.domain.service.TrashPolicy;
import jakarta.persistence.EntityManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What LingoLLM adds to the platform's trash: the messages of a free chat can be deleted for good, and the messages
 * below a removed one move to its parent first, so the chat stays one tree. A bean in {@code services-config.xml}, the
 * platform's {@code CleanupServiceImpl} finds it.
 */
public class ChatTrashPolicy implements TrashPolicy {

    private static final int CHUNK_SIZE = 500;
    private static final List<Class<?>> PERMANENTLY_DELETABLE = List.of(FreeChatMessage.class);

    private EntityManager entityManager;

    public void setEntityManager(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> permanentlyDeletable() {
        return PERMANENTLY_DELETABLE;
    }

    /**
     * Moves the children of the messages to the nearest ancestor that is not among the messages (deleted children
     * too, a restored one finds its parent), so the chat stays connected after the messages are removed.
     */
    @Override
    public void beforePermanentDelete(Set<EntityKey> selection) {
        List<Long> ids = selection.stream().filter(key -> key.type() == FreeChatMessage.class).map(EntityKey::id).toList();
        if (ids.isEmpty()) {
            return;
        }
        Map<Long, Long> parentOf = new HashMap<>();
        for (List<Long> chunk : chunks(ids)) {
            for (Object[] row : entityManager.createQuery("SELECT m.id, m.parent.id FROM FreeChatMessage m WHERE m.id IN :ids", Object[].class)
                    .setParameter("ids", chunk).getResultList()) {
                parentOf.put(((Number) row[0]).longValue(), row[1] != null ? ((Number) row[1]).longValue() : null);
            }
        }
        Set<Long> removed = new HashSet<>(ids);
        for (Long id : ids) {
            Long target = parentOf.get(id);
            while (target != null && removed.contains(target)) {
                target = parentOf.get(target);
            }
            FreeChatMessage newParent = target != null ? entityManager.getReference(FreeChatMessage.class, target) : null;
            entityManager.createQuery("UPDATE FreeChatMessage m SET m.parent = :parent WHERE m.parent.id = :id")
                    .setParameter("parent", newParent)
                    .setParameter("id", id)
                    .executeUpdate();
        }
        entityManager.flush();
        entityManager.clear();
    }

    private static List<List<Long>> chunks(List<Long> ids) {
        List<List<Long>> chunks = new ArrayList<>();
        for (int i = 0; i < ids.size(); i += CHUNK_SIZE) {
            chunks.add(ids.subList(i, Math.min(ids.size(), i + CHUNK_SIZE)));
        }
        return chunks;
    }
}
