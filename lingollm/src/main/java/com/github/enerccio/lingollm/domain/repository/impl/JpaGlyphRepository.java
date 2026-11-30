package com.github.enerccio.lingollm.domain.repository.impl;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.GlyphRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class JpaGlyphRepository extends JpaLanguageBoundRepository<Glyph> implements GlyphRepository {

    private static final String WHERE = " e WHERE e.deleted = false AND e.owner.id = :owner AND e.language.id = :language"
            + " AND e.script = :script";

    @Override
    protected Class<Glyph> getEntityClass() {
        return Glyph.class;
    }

    @Override
    public List<Glyph> findAll(User user, Language language, GlyphScript script) throws Exception {
        List<Glyph> glyphs = entityManager.createQuery("SELECT e FROM Glyph" + WHERE + " ORDER BY e.id", Glyph.class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .setParameter("script", script)
                .getResultList();
        for (Glyph glyph : glyphs) {
            hydrate(glyph);
        }
        return glyphs;
    }

    @Override
    public List<Glyph> findByNames(User user, Language language, GlyphScript script, Collection<String> names) throws Exception {
        List<Glyph> glyphs = new ArrayList<>();
        for (List<String> chunk : chunks(names)) {
            glyphs.addAll(entityManager.createQuery("SELECT e FROM Glyph" + WHERE + " AND e.name IN :names ORDER BY e.id",
                            Glyph.class)
                    .setParameter("owner", user.getId())
                    .setParameter("language", language.getId())
                    .setParameter("script", script)
                    .setParameter("names", chunk)
                    .getResultList());
        }
        for (Glyph glyph : glyphs) {
            hydrate(glyph);
        }
        return glyphs;
    }

    @Override
    public List<String> findNames(User user, Language language, GlyphScript script, SrsLevel level) throws Exception {
        return entityManager.createQuery("SELECT e.name FROM Glyph" + WHERE + " AND e.srsLevel = :level", String.class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .setParameter("script", script)
                .setParameter("level", level)
                .getResultList();
    }

}
