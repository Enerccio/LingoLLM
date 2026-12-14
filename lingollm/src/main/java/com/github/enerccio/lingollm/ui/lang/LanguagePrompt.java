package com.github.enerccio.lingollm.ui.lang;

import com.github.enerccio.lingollm.loc.LL_L;

import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * The prompts of a language ({@link LanguageDefaults}), each with its label, the text that names its variables and
 * the accessors of its field: the settings list them for the user's own prompts of a language.
 */
public enum LanguagePrompt {
    FREE_CHAT(LL_L.LABEL_PROMPT_FREE_CHAT, LL_L.MSG_PROMPT_VARS_FREE_CHAT,
            LanguageDefaults::getFreeChatPrompt, LanguageDefaults::setFreeChatPrompt),
    LESSON_CHAT(LL_L.LABEL_PROMPT_LESSON_CHAT, LL_L.MSG_PROMPT_VARS_LESSON_CHAT,
            LanguageDefaults::getLessonChatPrompt, LanguageDefaults::setLessonChatPrompt),
    CREATE_LESSON(LL_L.LABEL_PROMPT_CREATE_LESSON, LL_L.MSG_PROMPT_VARS_CREATE_LESSON,
            LanguageDefaults::getCreateLessonPrompt, LanguageDefaults::setCreateLessonPrompt),
    PLAN_TOPIC(LL_L.LABEL_PROMPT_PLAN_TOPIC, LL_L.MSG_PROMPT_VARS_PLAN_TOPIC,
            LanguageDefaults::getPlanTopicPrompt, LanguageDefaults::setPlanTopicPrompt),
    REVISE_TOPIC(LL_L.LABEL_PROMPT_REVISE_TOPIC, LL_L.MSG_PROMPT_VARS_REVISE_TOPIC,
            LanguageDefaults::getReviseTopicPrompt, LanguageDefaults::setReviseTopicPrompt),
    REPORT_TOPIC(LL_L.LABEL_PROMPT_REPORT_TOPIC, LL_L.MSG_PROMPT_VARS_REPORT_TOPIC,
            LanguageDefaults::getReportTopicPrompt, LanguageDefaults::setReportTopicPrompt),
    SPLIT_LESSON(LL_L.LABEL_PROMPT_SPLIT_LESSON, LL_L.MSG_PROMPT_VARS_SPLIT_LESSON,
            LanguageDefaults::getSplitLessonPrompt, LanguageDefaults::setSplitLessonPrompt),
    CREATE_TEST(LL_L.LABEL_PROMPT_CREATE_TEST, LL_L.MSG_PROMPT_VARS_CREATE_TEST,
            LanguageDefaults::getCreateTestPrompt, LanguageDefaults::setCreateTestPrompt),
    ANNOTATE_TEXTS(LL_L.LABEL_PROMPT_ANNOTATE_TEXTS, LL_L.MSG_PROMPT_VARS_ANNOTATE_TEXTS,
            LanguageDefaults::getAnnotateTextsPrompt, LanguageDefaults::setAnnotateTextsPrompt),
    JUDGE_ANSWERS(LL_L.LABEL_PROMPT_JUDGE_ANSWERS, LL_L.MSG_PROMPT_VARS_JUDGE_ANSWERS,
            LanguageDefaults::getJudgeAnswersPrompt, LanguageDefaults::setJudgeAnswersPrompt),
    REVIEW_ANSWERS(LL_L.LABEL_PROMPT_REVIEW_ANSWERS, LL_L.MSG_PROMPT_VARS_REVIEW_ANSWERS,
            LanguageDefaults::getReviewAnswersPrompt, LanguageDefaults::setReviewAnswersPrompt),
    EVALUATE_GRADE_TEST(LL_L.LABEL_PROMPT_EVALUATE_GRADE_TEST, LL_L.MSG_PROMPT_VARS_EVALUATE_GRADE_TEST,
            LanguageDefaults::getEvaluateGradeTestPrompt, LanguageDefaults::setEvaluateGradeTestPrompt),
    WRITE_GRAMMAR(LL_L.LABEL_PROMPT_WRITE_GRAMMAR, LL_L.MSG_PROMPT_VARS_WRITE_GRAMMAR,
            LanguageDefaults::getWriteGrammarPrompt, LanguageDefaults::setWriteGrammarPrompt),
    WRITE_STORY(LL_L.LABEL_PROMPT_WRITE_STORY, LL_L.MSG_PROMPT_VARS_WRITE_STORY,
            LanguageDefaults::getWriteStoryPrompt, LanguageDefaults::setWriteStoryPrompt),
    WRITE_TRANSLATIONS(LL_L.LABEL_PROMPT_WRITE_TRANSLATIONS, LL_L.MSG_PROMPT_VARS_WRITE_TRANSLATIONS,
            LanguageDefaults::getWriteTranslationsPrompt, LanguageDefaults::setWriteTranslationsPrompt),
    GRADE_TRANSLATIONS(LL_L.LABEL_PROMPT_GRADE_TRANSLATIONS, LL_L.MSG_PROMPT_VARS_GRADE_TRANSLATIONS,
            LanguageDefaults::getGradeTranslationsPrompt, LanguageDefaults::setGradeTranslationsPrompt),
    HELP_TRANSLATION(LL_L.LABEL_PROMPT_HELP_TRANSLATION, LL_L.MSG_PROMPT_VARS_HELP_TRANSLATION,
            LanguageDefaults::getHelpTranslationPrompt, LanguageDefaults::setHelpTranslationPrompt),
    ASK_TRANSLATION(LL_L.LABEL_PROMPT_ASK_TRANSLATION, LL_L.MSG_PROMPT_VARS_ASK_TRANSLATION,
            LanguageDefaults::getAskTranslationPrompt, LanguageDefaults::setAskTranslationPrompt);

    private final LL_L label;
    private final LL_L variables;
    private final Function<LanguageDefaults, String> getter;
    private final BiConsumer<LanguageDefaults, String> setter;

    LanguagePrompt(LL_L label, LL_L variables, Function<LanguageDefaults, String> getter,
                   BiConsumer<LanguageDefaults, String> setter) {
        this.label = label;
        this.variables = variables;
        this.getter = getter;
        this.setter = setter;
    }

    public LL_L getLabel() {
        return label;
    }

    /** The text that names the variables of the prompt. */
    public LL_L getVariables() {
        return variables;
    }

    /** The prompt in the defaults, null when they have none. */
    public String get(LanguageDefaults defaults) {
        return defaults == null ? null : getter.apply(defaults);
    }

    public void set(LanguageDefaults defaults, String text) {
        setter.accept(defaults, text);
    }
}
