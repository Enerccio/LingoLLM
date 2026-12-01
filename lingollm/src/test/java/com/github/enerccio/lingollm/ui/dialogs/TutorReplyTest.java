package com.github.enerccio.lingollm.ui.dialogs;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TutorReplyTest {

    @Test
    void theCorrectionIsTheFirstParagraph() {
        TutorReply reply = TutorReply.parse("Correction: 午前二時に寝てしまいました. \"午前\" goes first.\n\n六時間ですね。", true);
        assertThat(reply.correction()).isEqualTo("Correction: 午前二時に寝てしまいました. \"午前\" goes first.");
        assertThat(reply.text()).isEqualTo("六時間ですね。");

        // in bold, and two lines of it
        reply = TutorReply.parse("**Correction:** ich habe\nnot ich hat\n  \nGut!", true);
        assertThat(reply.correction()).isEqualTo("**Correction:** ich habe\nnot ich hat");
        assertThat(reply.text()).isEqualTo("Gut!");
    }

    @Test
    void withoutABlankLineTheFirstLineIsTheCorrection() {
        TutorReply reply = TutorReply.parse("Correction: ich habe.\nGut!", true);
        assertThat(reply.correction()).isEqualTo("Correction: ich habe.");
        assertThat(reply.text()).isEqualTo("Gut!");
    }

    @Test
    void anAnswerWithoutACorrectionOrOnlyACorrectionIsKept() {
        assertThat(TutorReply.parse("Gut! Correction: none", true)).isEqualTo(new TutorReply(null, "Gut! Correction: none"));
        assertThat(TutorReply.parse("Correction: ich habe.", true)).isEqualTo(new TutorReply(null, "Correction: ich habe."));
        assertThat(TutorReply.parse(null, true)).isEqualTo(new TutorReply(null, ""));
    }

    @Test
    void whileWritingAnUnfinishedCorrectionIsHeldBack() {
        assertThat(TutorReply.parse("Correction: ich ha", false)).isEqualTo(new TutorReply(null, ""));
        assertThat(TutorReply.parse("Correction: ich habe.\nmore", false)).isEqualTo(new TutorReply(null, ""));
        assertThat(TutorReply.parse("Correction: ich habe.\n\nGu", false))
                .isEqualTo(new TutorReply("Correction: ich habe.", "Gu"));
        assertThat(TutorReply.parse("Hallo", false)).isEqualTo(new TutorReply(null, "Hallo"));
    }
}
