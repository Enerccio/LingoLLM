package com.github.enerccio.lingollm.ui.lang.languages;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService;
import com.github.enerccio.lingollm.ui.components.LanguageStringComponent.AnnotationConcealer;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Furigana;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JapaneseSettings;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.WritingComponent;
import com.github.enerccio.lingollm.ui.workspace.LanguageUIComponent;
import com.github.enerccio.lingollm.ui.workspace.LanguageUIBase;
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
