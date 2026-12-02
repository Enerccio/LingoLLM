package com.github.enerccio.lingollm.ui.lang.languages;

import com.github.enerccio.lingollm.loc.LL_L;
import java.util.Comparator;
import com.vaadin.flow.component.grid.Grid;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService;
import com.github.enerccio.lingollm.ui.components.LanguageStringComponent.AnnotationConcealer;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.BunproSyncPart;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Furigana;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JapaneseWord;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Joyo;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Kana;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.KanjiGlyph;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JapaneseSettings;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.WritingComponent;
import com.github.enerccio.lingollm.ui.workspace.LanguageUIComponent;
import com.github.enerccio.lingollm.ui.workspace.LanguageUIBase;
import com.github.enerccio.lingollm.ui.workspace.ToolbarPart;
import com.github.enerccio.lingollm.ui.workspace.Workspace;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.beans.factory.annotation.Qualifier;

import java.util.List;

@Configurable
public class Japanese extends LanguageUIBase {

    @Autowired
    @Qualifier("japaneseLanguageDefinitionService")
    protected LanguageDefinitionService definition;

    @Autowired
    private GlyphService glyphService;

    public Japanese(Languages language, Workspace workspace) {
        super(language, workspace);
        assert language == Languages.JAPANESE;
    }

    @Override
    protected LanguageDefinitionService getDefinition() {
        return definition;
    }

    /**
     * The tabs of the base and the Writing tab (kana and kanji).
     */
    @Override
    protected List<LanguageUIComponent> createComponents() {
        List<LanguageUIComponent> components = super.createComponents();
        components.add(new WritingComponent(this));
        return components;
    }

    @Override
    public List<GlyphScript> getGlyphScripts() {
        return List.of(GlyphScript.HIRAGANA, GlyphScript.KATAKANA, GlyphScript.KANJI);
    }

    /** The kana tables and the Jōyō kanji. */
    @Override
    public List<Glyph> getDefaultGlyphs(GlyphScript script) {
        return switch (script) {
            case HIRAGANA, KATAKANA -> Kana.of(script).stream().map(def -> Kana.glyph(script, def)).toList();
            case KANJI -> Joyo.getInstance().all().stream().map(KanjiGlyph::of).toList();
            default -> List.of();
        };
    }

    /** The JLPT word lists. */
    @Override
    public List<Word> getDefaultWords() {
        return JapaneseWord.all();
    }

    /** The import from Bunpro (grammar and vocabulary). */
    /** The WaniKani level of the words the synchronization gave one, sorted by WaniKani's order (level, lesson). */
    @Override
    public void addWordColumns(Grid<Word> grid) {
        grid.addColumn(word -> JapaneseWord.getWaniKani(word).map(order -> String.valueOf(JapaneseWord.wanikaniLevel(order)))
                        .orElse(""))
                .setHeader(loc.getValue(LL_L.LABEL_WANIKANI)).setKey("wanikani").setAutoWidth(true).setFlexGrow(0)
                .setComparator(Comparator.comparing(word -> JapaneseWord.getWaniKani(word).orElse(null),
                        Comparator.nullsLast(Comparator.<Integer>naturalOrder())));
    }

    @Override
    public ToolbarPart createGrammarTools(Runnable onChanged) {
        return new BunproSyncPart(this, onChanged);
    }

    /**
     * Covers the furigana over the burned kanji when the profile hides what is burned.
     */
    @Override
    protected AnnotationConcealer createAnnotationConcealer() throws Exception {
        if (language == null || language.getId() == null || !JapaneseSettings.isHideBurned(language)) {
            return null;
        }
        return Furigana.concealBurned(glyphService.burned(language, GlyphScript.KANJI));
    }

}
