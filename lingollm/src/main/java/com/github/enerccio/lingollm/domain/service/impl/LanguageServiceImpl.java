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
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.TestQuestionGroupService;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.TestService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.lingollm.ui.lang.LanguageDefaults;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

import java.util.function.Function;

public class LanguageServiceImpl extends ExtendableServiceImpl<Language, LanguageRepository> implements LanguageService {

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
    public String getFreeChatPrompt(Language language) {
        return resolve(language, LanguageDefaults::getFreeChatPrompt);
    }

    /** What the profile set, the default of its language when it did not. */
    private static String resolve(Language language, Function<LanguageDefaults, String> text) {
        String own = language.getDefaults() == null ? null : text.apply(language.getDefaults());
        if (StringUtils.isNotBlank(own)) {
            return own;
        }
        return language.getLanguage() == null ? null : text.apply(language.getLanguage().defaults);
    }

    /**
     * A soft delete takes everything that belongs to the profile with it (one bulk update per kind, the rows are not
     * loaded).
     */
    @Override
    @CommonTx
    public Language delete(Language language, boolean hard) throws Exception {
        if (!hard && language != null && language.getId() != null) {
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
            noteService.softDeleteForLanguage(language);
        }
        return super.delete(language, hard);
    }

}
