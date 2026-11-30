package com.github.enerccio.lingollm.domain.repository;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.Collection;
import java.util.List;

public interface GlyphRepository extends LanguageBoundRepository<Glyph> {

    /**
     * @return the stored glyphs of the script in the language profile of the user
     */
    List<Glyph> findAll(User user, Language language, GlyphScript script) throws Exception;

    /**
     * @return the stored glyphs of the script in the language profile of the user whose names are among the names
     */
    List<Glyph> findByNames(User user, Language language, GlyphScript script, Collection<String> names) throws Exception;

    /**
     * @return the names of the stored glyphs of the script in the language profile of the user that have the level
     */
    List<String> findNames(User user, Language language, GlyphScript script, SrsLevel level) throws Exception;

}
