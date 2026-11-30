package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.GlyphRepository;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class GlyphServiceImpl extends LanguageBoundServiceImpl<Glyph, GlyphRepository> implements GlyphService {

    @Override
    @CommonTxReadOnly
    public List<Glyph> withStored(Language language, GlyphScript script, List<Glyph> defaults) throws Exception {
        if (defaults.isEmpty() || language == null || language.getId() == null) {
            return new ArrayList<>(defaults);
        }
        List<String> names = defaults.stream().map(Glyph::getName).toList();
        Map<String, Glyph> stored = new HashMap<>();
        for (Glyph glyph : getRepository().findByNames(currentUser, language, script, names)) {
            stored.putIfAbsent(glyph.getName(), glyph);
        }
        List<Glyph> glyphs = new ArrayList<>(defaults.size());
        for (Glyph glyph : defaults) {
            glyphs.add(stored.getOrDefault(glyph.getName(), glyph));
        }
        return glyphs;
    }

    @Override
    @CommonTxReadOnly
    public List<Glyph> findAllForUser(Language language, GlyphScript script) throws Exception {
        return getRepository().findAll(currentUser, language, script);
    }

    @Override
    @CommonTxReadOnly
    public List<Glyph> findByNames(Language language, GlyphScript script, Collection<String> names) throws Exception {
        if (names.isEmpty()) {
            return List.of();
        }
        return getRepository().findByNames(currentUser, language, script, names);
    }

    @Override
    @CommonTxReadOnly
    public Set<String> burned(Language language, GlyphScript script) throws Exception {
        if (language == null || language.getId() == null) {
            return Set.of();
        }
        return new HashSet<>(getRepository().findNames(currentUser, language, script, SrsLevel.BURNED));
    }

    @Override
    @CommonTx
    public List<Glyph> saveAll(Collection<Glyph> glyphs) throws Exception {
        List<Glyph> saved = new ArrayList<>(glyphs.size());
        for (Glyph glyph : glyphs) {
            saved.add(save(glyph));
        }
        return saved;
    }

    @Override
    @CommonTx
    public int setSrsLevel(Language language, Collection<Glyph> glyphs, SrsLevel level) throws Exception {
        int changed = 0;
        for (Glyph glyph : glyphs) {
            Glyph target = glyph.isStored() ? find(glyph.getId()) : glyph;
            if (target == null || target.getSrsLevel() == level) {
                // reset meanwhile, or nothing to change (a default has no level)
                continue;
            }
            if (target.getLanguage() == null) {
                target.setLanguage(language);
            }
            target.setSrsLevel(level);
            save(target);
            changed++;
        }
        return changed;
    }

    @Override
    @CommonTx
    public void reset(Glyph glyph) throws Exception {
        if (glyph != null && glyph.getId() != null) {
            delete(find(glyph.getId()), true);
        }
    }

}
