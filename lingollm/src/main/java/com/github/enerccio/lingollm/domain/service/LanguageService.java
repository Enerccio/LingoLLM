package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.LanguageRepository;
import com.google.gson.JsonObject;

import java.util.List;

/**
 * The language profiles of the current user.
 */
public interface LanguageService extends ExtendableService<Language, LanguageRepository> {

    /**
     * The template of the prompt that makes the model write questions of a test (any test, the questions asked for are
     * a variable of it): the one the profile has if it is set, the default of its language ({@code Languages.defaults})
     * otherwise.
     */
    String getCreateTestPrompt(Language language);

    /**
     * The template of the prompt of the second pass over the texts of the questions the model wrote (Japanese: the
     * furigana), same rules as {@link #getCreateTestPrompt}. Blank for a language whose texts need no second pass.
     */
    String getAnnotateTextsPrompt(Language language);

    /**
     * The template of the prompt that makes the model write a lesson ({@code LanguageDefaults.getCreateLessonPrompt}),
     * same rules as {@link #getCreateTestPrompt}.
     */
    String getCreateLessonPrompt(Language language);

    /**
     * The template of the prompt that makes the model plan the lessons of a topic
     * ({@code LanguageDefaults.getPlanTopicPrompt}), same rules as {@link #getCreateTestPrompt}.
     */
    String getPlanTopicPrompt(Language language);

    /**
     * The template of the prompt that makes the model revise the next lessons of a topic from the learner's results
     * ({@code LanguageDefaults.getReviseTopicPrompt}), same rules as {@link #getCreateTestPrompt}.
     */
    String getReviseTopicPrompt(Language language);

    /** The template of the prompt that has the model evaluate a finished topic, same rules as {@link #getCreateTestPrompt}. */
    String getReportTopicPrompt(Language language);

    /**
     * The template of the prompt that makes the model split a lesson of a topic into sections
     * ({@code LanguageDefaults.getSplitLessonPrompt}), same rules as {@link #getCreateTestPrompt}.
     */
    String getSplitLessonPrompt(Language language);

    /**
     * The template of the prompt that makes the model judge the answers the learner wrote
     * ({@code LanguageDefaults.getJudgeAnswersPrompt}), same rules as {@link #getCreateTestPrompt}.
     */
    String getJudgeAnswersPrompt(Language language);

    /**
     * The template of the system message of the tutor after a lesson ({@code LanguageDefaults.getLessonChatPrompt}),
     * same rules as {@link #getCreateTestPrompt}.
     */
    String getLessonChatPrompt(Language language);

    /**
     * The template of the prompt that makes the model evaluate a finished grade test
     * ({@code LanguageDefaults.getEvaluateGradeTestPrompt}), same rules as {@link #getCreateTestPrompt}.
     */
    String getEvaluateGradeTestPrompt(Language language);

    /**
     * The template of the prompt that makes the model review every answer of an attempt, <i>Grade with AI</i>
     * ({@code LanguageDefaults.getReviewAnswersPrompt}), same rules as {@link #getCreateTestPrompt}.
     */
    String getReviewAnswersPrompt(Language language);

    /**
     * The template of the prompt that makes the model write the explanation and the example sentences of a grammar
     * point ({@code LanguageDefaults.getWriteGrammarPrompt}), same rules as {@link #getCreateTestPrompt}.
     */
    String getWriteGrammarPrompt(Language language);

    /**
     * The prompt that makes the model write a short story ({@code LanguageDefaults.getWriteStoryPrompt}), same rules as
     * {@link #getCreateTestPrompt}.
     */
    String getWriteStoryPrompt(Language language);

    /**
     * The prompt that makes the model write the sentences of a translation exercise
     * ({@code LanguageDefaults.getWriteTranslationsPrompt}), same rules as {@link #getCreateTestPrompt}.
     */
    String getWriteTranslationsPrompt(Language language);

    /**
     * The prompt that makes the model grade the translations of an exercise
     * ({@code LanguageDefaults.getGradeTranslationsPrompt}), same rules as {@link #getCreateTestPrompt}.
     */
    String getGradeTranslationsPrompt(Language language);

    /**
     * The prompt that makes the model say how a part of a sentence of a translation exercise is translated
     * ({@code LanguageDefaults.getHelpTranslationPrompt}), same rules as {@link #getCreateTestPrompt}.
     */
    String getHelpTranslationPrompt(Language language);

    /**
     * The prompt of the temporary chat about a sentence of a translation exercise
     * ({@code LanguageDefaults.getAskTranslationPrompt}), same rules as {@link #getCreateTestPrompt}.
     */
    String getAskTranslationPrompt(Language language);

    /**
     * The template of the system message of a free chat ({@code LanguageDefaults.getFreeChatPrompt}), same rules as
     * {@link #getCreateTestPrompt}.
     */
    String getFreeChatPrompt(Language language);

    /**
     * Stores how a view of the profile was left ({@link Language#getViewSettings()}) under its key, on the stored
     * profile (other changes of the profile are kept); {@code null} removes it. Also set on {@code profile} when it is
     * an object of its own, so a later save of it keeps the settings.
     */
    void saveViewSettings(Language profile, String key, JsonObject settings) throws Exception;

    /**
     * The profiles made from the template of every user (not only the current one), for the work that the application
     * does in the background for each of them (the hourly synchronization with WaniKani and Bunpro).
     */
    List<Language> findAllOfEveryUser(Languages template) throws Exception;

}
