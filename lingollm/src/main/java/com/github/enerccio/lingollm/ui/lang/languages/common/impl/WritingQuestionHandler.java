package com.github.enerccio.lingollm.ui.lang.languages.common.impl;

import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.KanaInput;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.ui.lang.languages.common.LanguageString;
import com.github.enerccio.lingollm.ui.lang.languages.common.TestQuestionHandler;
import com.github.enerccio.llm.commons.loc.L;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.textfield.TextArea;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Configurable;

/**
 * The learner writes an answer of their own. There is no single right answer to compare with, the model grades it
 * ({@code GradedBy.LLM}) against the sample answer. In a Japanese profile the field has kana input ({@link KanaInput}).
 */
@Configurable
public class WritingQuestionHandler extends TestQuestionHandler<WritingQuestionData> {

    private static final Logger log = LoggerFactory.getLogger(WritingQuestionHandler.class);

    @Autowired
    private LanguageService languageService;

    @Override
    public String getLlmDescription() {
        return "The learner writes an answer of their own, \"sampleAnswer\" is one good answer.";
    }

    private TextArea answerField;

    public WritingQuestionHandler(Test test, TestQuestion testQuestion) {
        super(test, testQuestion);
    }

    @Override
    protected WritingQuestionData createEmpty() {
        return new WritingQuestionData();
    }

    @Override
    protected Class<WritingQuestionData> getType() {
        return WritingQuestionData.class;
    }

    @Override
    protected void check(WritingQuestionData data) {
        if (data.getSampleAnswer() == null) {
            throw new IllegalArgumentException("A writing question needs a sample answer");
        }
    }

    public void setSampleAnswer(LanguageString sampleAnswer) {
        WritingQuestionData data = getTestData(getType());
        data.setSampleAnswer(sampleAnswer);
        setTestData(data);
    }

    /** The sample answer: the model judges what the learner wrote against it. */
    @Override
    public String getModelAnswerKey() {
        WritingQuestionData data = getTestData(getType());
        return data.getSampleAnswer() == null ? null : data.getSampleAnswer().getRawString();
    }

    @Override
    public Component render() {
        answerField = new TextArea(loc.getValue(LL_L.LABEL_YOUR_ANSWER));
        answerField.setWidthFull();
        answerField.setMinRows(3);
        try {
            KanaInput.apply(answerField, test == null || test.getLanguage() == null ? null
                    : languageService.find(test.getLanguage()));
        } catch (Exception e) {
            log.warn("The profile of the test could not be loaded, no kana input", e);
        }
        return renderQuestion(answerField);
    }

    /**
     * @return what the learner wrote, null when nothing
     */
    @Override
    public String getAnswer() {
        return answerField == null ? null : StringUtils.trimToNull(answerField.getValue());
    }

    @Override
    public void setAnswer(String answer) {
        if (answerField != null && answer != null) {
            answerField.setValue(answer);
        }
    }
}
