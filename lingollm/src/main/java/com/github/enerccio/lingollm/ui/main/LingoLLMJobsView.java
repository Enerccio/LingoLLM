package com.github.enerccio.lingollm.ui.main;

import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.llm.commons.utils.BuildInfo;
import com.github.enerccio.llm.commons.ui.main.JobsView;
import com.vaadin.flow.router.Route;
import org.springframework.beans.factory.annotation.Configurable;

/** {@code /jobs}: the platform's {@link JobsView} (the jobs that run now) with LingoLLM's login. */
@Route("jobs")
@Configurable(preConstruction = true)
public class LingoLLMJobsView extends JobsView {

    @Override
    protected String getAppTitle() {
        return "LingoLLM";
    }

    @Override
    protected String getAppDescription() {
        return loc.getValue(LL_L.LABEL_APP_DESC);
    }

    @Override
    protected String getAppAdditionalInformation() {
        return BuildInfo.current().getNamedShortText();
    }
}
