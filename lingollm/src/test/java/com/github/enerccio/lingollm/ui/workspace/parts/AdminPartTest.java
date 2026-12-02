package com.github.enerccio.lingollm.ui.workspace.parts;

import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.ui.workspace.parts.admin.GpuPanel;
import com.github.enerccio.llm.commons.ui.workspace.parts.admin.JobsPanel;
import com.github.enerccio.llm.commons.ui.workspace.parts.admin.ResourceGarbagePanel;
import com.github.enerccio.llm.commons.ui.workspace.parts.admin.UpdatePanel;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The panels the Admin page took over from the platform (resource files, jobs, GPUs, update) find their services in
 * LingoLLM's Spring context. (The page itself needs OSGi for its Extensions tab, which the tests run without.)
 */
class AdminPartTest extends LingoLLMTestBase {

    @BeforeEach
    void admin() throws Exception {
        loginAdmin();
        UI.setCurrent(new UI());
    }

    @AfterEach
    void noUi() {
        UI.setCurrent(null);
    }

    @Test
    void thePanelsOfThePlatformAreBuilt() throws Exception {
        ResourceGarbagePanel resources = new ResourceGarbagePanel();
        assertThat(resources.create()).isNotNull();
        resources.refresh();
        assertThat(new JobsPanel().create()).isNotNull();
        GpuPanel gpus = new GpuPanel();
        assertThat(gpus.create()).isNotNull();
        gpus.refresh();
        UpdatePanel update = new UpdatePanel();
        assertThat(update.create()).isNotNull();
        update.refresh();
    }
}
