package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;

import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.LanguageRepository;
import com.github.enerccio.lingollm.domain.service.FreeChatMessageService;
import com.github.enerccio.lingollm.domain.service.FreeChatService;
import com.github.enerccio.lingollm.domain.service.DeckCardService;
import com.github.enerccio.lingollm.domain.service.DeckService;
import com.github.enerccio.lingollm.domain.service.UserNoteService;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.ReviewRecordService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.StoryService;
import com.github.enerccio.lingollm.domain.service.TranslationService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.TestQuestionGroupService;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.TestService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.ui.lang.LanguageDefaults;
import com.github.enerccio.lingollm.domain.model.impl.settings.UserSetting;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

import com.google.gson.JsonObject;

import java.util.List;
import java.util.function.Function;

public class LanguageServiceImpl extends ExtendableServiceImpl<Language, LanguageRepository> implements LanguageService {

    private static final Logger log = LoggerFactory.getLogger(LanguageServiceImpl.class);

    @Autowired
    private SettingService settingService;

    @Autowired
    private FreeChatService chatService;

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private WordService wordService;

    @Autowired
    private DeckService deckService;

    @Autowired
    private UserNoteService noteService;

    @Autowired
    private DeckCardService deckCardService;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private ReviewRecordService reviewRecordService;

    @Autowired
    private StoryService storyService;

    @Autowired
    private TranslationService translationService;

    @Autowired
    private FreeChatMessageService messageService;

    @Autowired
    private TestService testService;

    @Autowired
    @Lazy
    private LessonService lessonService;

    @Autowired
    private TestQuestionGroupService testQuestionGroupService;

    @Autowired
    private TestQuestionService testQuestionService;

    @Autowired
    private TestResultService testResultService;

    @Autowired
    private TestQuestionResultService testQuestionResultService;

    @Override
    public String getCreateTestPrompt(Language language) {
        return resolve(language, LanguageDefaults::getCreateTestPrompt);
    }

    @Override
    public String getAnnotateTextsPrompt(Language language) {
        return resolve(language, LanguageDefaults::getAnnotateTextsPrompt);
    }

    @Override
    public String getCreateLessonPrompt(Language language) {
        return resolve(language, LanguageDefaults::getCreateLessonPrompt);
    }

    @Override
    public String getPlanTopicPrompt(Language language) {
        return resolve(language, LanguageDefaults::getPlanTopicPrompt);
    }

    @Override
    public String getReviseTopicPrompt(Language language) {
        return resolve(language, LanguageDefaults::getReviseTopicPrompt);
    }

    @Override
    public String getReportTopicPrompt(Language language) {
        return resolve(language, LanguageDefaults::getReportTopicPrompt);
    }

    @Override
    public String getSplitLessonPrompt(Language language) {
        return resolve(language, LanguageDefaults::getSplitLessonPrompt);
    }

    @Override
    public String getJudgeAnswersPrompt(Language language) {
        return resolve(language, LanguageDefaults::getJudgeAnswersPrompt);
    }

    @Override
    public String getLessonChatPrompt(Language language) {
        return resolve(language, LanguageDefaults::getLessonChatPrompt);
    }

    @Override
    public String getEvaluateGradeTestPrompt(Language language) {
        return resolve(language, LanguageDefaults::getEvaluateGradeTestPrompt);
    }

    @Override
    public String getReviewAnswersPrompt(Language language) {
        return resolve(language, LanguageDefaults::getReviewAnswersPrompt);
    }

    @Override
    public String getWriteGrammarPrompt(Language language) {
        return resolve(language, LanguageDefaults::getWriteGrammarPrompt);
    }

    @Override
    public String getWriteStoryPrompt(Language language) {
        return resolve(language, LanguageDefaults::getWriteStoryPrompt);
    }

    @Override
    public String getWriteTranslationsPrompt(Language language) {
        return resolve(language, LanguageDefaults::getWriteTranslationsPrompt);
    }

    @Override
    public String getGradeTranslationsPrompt(Language language) {
        return resolve(language, LanguageDefaults::getGradeTranslationsPrompt);
    }

    @Override
    public String getHelpTranslationPrompt(Language language) {
        return resolve(language, LanguageDefaults::getHelpTranslationPrompt);
    }

    @Override
    public String getAskTranslationPrompt(Language language) {
        return resolve(language, LanguageDefaults::getAskTranslationPrompt);
    }

    @Override
    public String getFreeChatPrompt(Language language) {
        return resolve(language, LanguageDefaults::getFreeChatPrompt);
    }

    /**
     * What the profile set, else what its owner set for its language in the settings ({@link UserSetting}), else the
     * built-in prompt of its language.
     */
    private String resolve(Language language, Function<LanguageDefaults, String> text) {
        String own = language.getDefaults() == null ? null : text.apply(language.getDefaults());
        if (StringUtils.isNotBlank(own)) {
            return own;
        }
        if (language.getLanguage() == null) {
            return null;
        }
        try {
            User owner = language.getOwner() != null ? language.getOwner() : currentUser;
            UserSetting setting = owner == null ? null : settingService.find(UserSetting.class, owner);
            String users = setting == null ? null : text.apply(setting.getLanguagePrompts(language.getLanguage()));
            if (StringUtils.isNotBlank(users)) {
                return users;
            }
        } catch (Exception e) {
            log.warn("The prompts of the user could not be read, the built-in one is used", e);
        }
        return text.apply(language.getLanguage().defaults);
    }

    @Override
    @CommonTx
    public void saveViewSettings(Language profile, String key, JsonObject settings) throws Exception {
        if (profile == null || profile.getId() == null || key == null) {
            return;
        }
        Language stored = find(profile.getId());
        if (stored == null) {
            return;
        }
        put(stored, key, settings);
        save(stored);
        if (stored != profile) {
            put(profile, key, settings);
        }
    }

    private static void put(Language language, String key, JsonObject settings) {
        if (language.getViewSettings() == null) {
            language.setViewSettings(new JsonObject());
        }
        if (settings == null) {
            language.getViewSettings().remove(key);
        } else {
            language.getViewSettings().add(key, settings.deepCopy());
        }
    }

    /**
     * A soft delete takes everything that belongs to the profile with it (one bulk update per kind, the rows are not
     * loaded).
     */
    @Override
    @CommonTx
    public Language delete(Language language, boolean hard) throws Exception {
        if (!hard && language != null && language.getId() != null) {
            storyService.softDeleteForLanguage(language);
            translationService.softDeleteForLanguage(language);
            lessonService.softDeleteForLanguage(language);
            messageService.softDeleteForLanguage(language);
            chatService.softDeleteForLanguage(language);
            testQuestionResultService.softDeleteForLanguage(language);
            testResultService.softDeleteForLanguage(language);
            testQuestionService.softDeleteForLanguage(language);
            testQuestionGroupService.softDeleteForLanguage(language);
            testService.softDeleteForLanguage(language);
            glyphService.softDeleteForLanguage(language);
            wordService.softDeleteForLanguage(language);
            deckCardService.softDeleteForLanguage(language);
            deckService.softDeleteForLanguage(language);
            grammarService.softDeleteForLanguage(language);
            statisticsService.softDeleteForLanguage(language);
            reviewRecordService.softDeleteForLanguage(language);
            noteService.softDeleteForLanguage(language);
        }
        return super.delete(language, hard);
    }

    @Override
    @CommonTxReadOnly
    public List<Language> findAllOfEveryUser(Languages template) throws Exception {
        return getRepository().findAllOfEveryUser(template);
    }

}
