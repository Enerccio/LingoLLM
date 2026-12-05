package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.service.TranslationExerciseService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What the translation dialog takes from the browser's selection to ask the model about. */
class TranslationDialogHelpTest {

    @Test
    void theSelectedTextIsTakenFromTheSnapshot() {
        assertThat(TranslationDialog.selectedText("{\"text\":\" a  big\\n dog \",\"before\":\"I have \",\"after\":\".\"}"))
                .isEqualTo("a big dog");
    }

    @Test
    void nothingSelectedGivesNothing() {
        assertThat(TranslationDialog.selectedText("")).isEmpty();
        assertThat(TranslationDialog.selectedText(null)).isEmpty();
        assertThat(TranslationDialog.selectedText("not json")).isEmpty();
        assertThat(TranslationDialog.selectedText("{\"text\":\"   \"}")).isEmpty();
    }

    @Test
    void aLongSelectionIsCut() {
        String text = "x".repeat(TranslationExerciseService.MAX_HELP_PART + 50);
        assertThat(TranslationDialog.selectedText("{\"text\":\"" + text + "\"}"))
                .hasSize(TranslationExerciseService.MAX_HELP_PART);
    }
}
