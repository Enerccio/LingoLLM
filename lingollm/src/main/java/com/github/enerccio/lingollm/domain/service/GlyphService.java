package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.GlyphRepository;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * The glyphs of the learner. The characters of a script come from the static data of the language; a {@link Glyph} is
 * stored only when it differs from that default, so the service merges the stored ones into the defaults a caller
 * gives it ({@link #withStored}).
 */
public interface GlyphService extends LanguageBoundService<Glyph, GlyphRepository> {

    /**
     * The glyphs as the learner has them: every default (unsaved, {@link Glyph#isStored()} false) is replaced by the
     * stored glyph of the same name and script, if there is one. The order is the order of the defaults.
     */
    List<Glyph> withStored(Language language, GlyphScript script, List<Glyph> defaults) throws Exception;

    /**
     * @return the stored glyphs of the script in the language profile
     */
    List<Glyph> findAllForUser(Language language, GlyphScript script) throws Exception;

    /**
     * @return the stored glyphs of the script in the language profile with the names
     */
    List<Glyph> findByNames(Language language, GlyphScript script, Collection<String> names) throws Exception;

    /**
     * @return the names of the burned glyphs of the script in the language profile
     */
    Set<String> burned(Language language, GlyphScript script) throws Exception;

    /**
     * Saves the glyphs in one transaction (a new glyph belongs to the language it has, or to the profile of the
     * session).
     */
    List<Glyph> saveAll(Collection<Glyph> glyphs) throws Exception;

    /**
     * Gives the glyphs the level (the mass change of the Writing tab). A stored glyph is loaded again and saved when its
     * level differs; a default one is stored with the level, unless the level is {@link SrsLevel#NONE}, which the
     * default has already.
     *
     * @param language the profile a default glyph is stored in
     * @return how many glyphs changed
     */
    int setSrsLevel(Language language, Collection<Glyph> glyphs, SrsLevel level) throws Exception;

    /**
     * Goes back to the default of the glyph: the stored glyph is removed for good (it is only a copy of the static
     * data, there is nothing for the trash to keep).
     */
    void reset(Glyph glyph) throws Exception;

}
