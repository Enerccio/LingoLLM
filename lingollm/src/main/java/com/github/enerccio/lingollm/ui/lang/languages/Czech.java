package com.github.enerccio.lingollm.ui.lang.languages;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService;
import com.github.enerccio.lingollm.ui.workspace.LanguageUIBase;
import com.github.enerccio.lingollm.ui.workspace.Workspace;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.beans.factory.annotation.Qualifier;

@Configurable
public class Czech extends LanguageUIBase {

    @Autowired
    @Qualifier("czechLanguageDefinitionService")
    protected LanguageDefinitionService definition;

    public Czech(Languages language, Workspace workspace) {
        super(language, workspace);
    }

    @Override
    protected LanguageDefinitionService getDefinition() {
        return definition;
    }

}
