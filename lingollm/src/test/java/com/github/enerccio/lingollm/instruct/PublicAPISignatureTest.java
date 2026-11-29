package com.github.enerccio.lingollm.instruct;

import com.github.enerccio.lingollm.ui.main.Main;
import com.github.enerccio.llm.commons.instruct.PublicAPISignatureContract;
import com.github.enerccio.llm.commons.instruct.PublicAPISignatures;

import java.nio.file.Path;
import java.util.List;

/**
 * The {@code @PublicAPI} annotations of LingoLLM's {@code @Extendable} classes match the compiled classes (the
 * platform's check, on LingoLLM's class folder). When it fails it prints the annotation to paste; see
 * {@code manual/developer/plugins/extendable.md}.
 */
class PublicAPISignatureTest extends PublicAPISignatureContract {

    @Override
    protected List<Path> classRoots() {
        return List.of(PublicAPISignatures.classesOf(Main.class));
    }

    @Override
    protected int minimumExtendableClasses() {
        return 10;
    }
}
