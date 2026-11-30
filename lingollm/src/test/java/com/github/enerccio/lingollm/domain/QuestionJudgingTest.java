package com.github.enerccio.lingollm.domain;

import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.factories.impl.MultipleChoiceFactory;
import com.github.enerccio.lingollm.domain.factories.impl.SingleChoiceFactory;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.languages.common.LanguageString;
import com.github.enerccio.lingollm.ui.lang.languages.common.impl.MultipleChoiceHandler;
import com.github.enerccio.lingollm.ui.lang.languages.common.impl.SingleChoiceHandler;
import com.github.enerccio.lingollm.ui.lang.languages.common.impl.WordOrderQuestionHandler;
import com.github.enerccio.lingollm.ui.lang.languages.common.impl.WritingQuestionHandler;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The server judges the answers it can compare with the stored ones; a written answer is left to the model. */
class QuestionJudgingTest extends LingoLLMTestBase {

    private static List<LanguageString> texts(String... raws) {
        return java.util.Arrays.stream(raws).map(LanguageString::of).toList();
    }

    @org.junit.jupiter.api.Test
    void aSingleChoiceIsRightWhenItIsTheCorrectOne() {
        SingleChoiceHandler<?> handler = (SingleChoiceHandler<?>) new SingleChoiceFactory().createHandler(new Test(), new TestQuestion());
        handler.setChoices(texts("a", "b", "c"), 1);
        assertThat(handler.judge("1")).isEqualTo(TestVerdict.CORRECT);
        assertThat(handler.judge("2")).isEqualTo(TestVerdict.WRONG);
        assertThat(handler.judge("x")).isEqualTo(TestVerdict.WRONG);
    }

    @org.junit.jupiter.api.Test
    void aMultipleChoiceIsPartlyRightWithSomeCorrectChoices() {
        MultipleChoiceHandler<?> handler = (MultipleChoiceHandler<?>) new MultipleChoiceFactory().createHandler(new Test(), new TestQuestion());
        handler.setChoices(texts("a", "b", "c", "d"), List.of(0, 2));
        assertThat(handler.judge("[0,2]")).isEqualTo(TestVerdict.CORRECT);
        assertThat(handler.judge("[0]")).isEqualTo(TestVerdict.PARTIAL);
        assertThat(handler.judge("[0,1]")).isEqualTo(TestVerdict.PARTIAL);
        assertThat(handler.judge("[1,3]")).isEqualTo(TestVerdict.WRONG);
        assertThat(handler.judge("[]")).isEqualTo(TestVerdict.WRONG);
    }

    @org.junit.jupiter.api.Test
    void aWordOrderIsRightWhenItReadsAsTheSentence() {
        WordOrderQuestionHandler handler = new WordOrderQuestionHandler(new Test(), new TestQuestion());
        handler.setSegments(texts("Ich", "sehe", "die", "Katze", "die"));
        assertThat(handler.judge("[0,1,2,3,4]")).isEqualTo(TestVerdict.CORRECT);
        // the two "die" read the same
        assertThat(handler.judge("[0,1,4,3,2]")).isEqualTo(TestVerdict.CORRECT);
        assertThat(handler.judge("[1,0,2,3,4]")).isEqualTo(TestVerdict.WRONG);
        assertThat(handler.judge("[0,1,9]")).isEqualTo(TestVerdict.WRONG);
    }

    @org.junit.jupiter.api.Test
    void aWrittenAnswerIsForTheModel() {
        WritingQuestionHandler handler = new WritingQuestionHandler(new Test(), new TestQuestion());
        handler.setSampleAnswer(LanguageString.of("Der Vogel singt."));
        handler.setInstructions(LanguageString.of("Describe the bird."));
        assertThat(handler.judge("Der Vogel singt.")).isNull();
        assertThat(handler.getModelAnswerKey()).isEqualTo("Der Vogel singt.");
        assertThat(handler.getInstructionsText()).isEqualTo("Describe the bird.");
    }
}
