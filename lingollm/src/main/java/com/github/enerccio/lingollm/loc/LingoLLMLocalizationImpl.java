package com.github.enerccio.lingollm.loc;

import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.domain.model.impl.DailyStatistic;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.ReviewRecord;
import com.github.enerccio.lingollm.domain.model.impl.Story;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.model.impl.UserNote;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.model.impl.FreeChatMessage;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionGroup;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionResult;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.llm.commons.loc.LocalizationImpl;

/**
 * The localization of LingoLLM: the platform's {@link LocalizationImpl} with the texts of {@link LL_L} (the
 * {@code texts} of the bean) and the names of LingoLLM's entities. The names of the learnable languages and of the
 * CEFR levels are the {@code getLabel()} of their enums.
 */
public class LingoLLMLocalizationImpl extends LocalizationImpl {

    public LingoLLMLocalizationImpl() {
        putDomainObject(Language.class, LL_L.LABEL_LANGUAGE_PROFILE);
        putDomainObject(FreeChat.class, LL_L.LABEL_FREE_CHAT);
        putDomainObject(FreeChatMessage.class, LL_L.ENUM_DOMAIN_MESSAGE);
        putDomainObject(Test.class, LL_L.ENUM_DOMAIN_TEST);
        putDomainObject(TestQuestion.class, LL_L.ENUM_DOMAIN_TEST_QUESTION);
        putDomainObject(TestQuestionGroup.class, LL_L.ENUM_DOMAIN_TEST_QUESTION_GROUP);
        putDomainObject(TestResult.class, LL_L.ENUM_DOMAIN_TEST_RESULT);
        putDomainObject(TestQuestionResult.class, LL_L.ENUM_DOMAIN_TEST_QUESTION_RESULT);
        putDomainObject(Glyph.class, LL_L.ENUM_DOMAIN_GLYPH);
        putDomainObject(Word.class, LL_L.ENUM_DOMAIN_WORD);
        putDomainObject(Deck.class, LL_L.ENUM_DOMAIN_DECK);
        putDomainObject(DeckCard.class, LL_L.ENUM_DOMAIN_DECK_CARD);
        putDomainObject(Grammar.class, LL_L.ENUM_DOMAIN_GRAMMAR);
        putDomainObject(DailyStatistic.class, LL_L.ENUM_DOMAIN_DAILY_STATISTIC);
        putDomainObject(Lesson.class, LL_L.ENUM_DOMAIN_LESSON);
        putDomainObject(ComplexTopic.class, LL_L.LABEL_TOPIC);
        putDomainObject(UserNote.class, LL_L.LABEL_NOTE);
        putDomainObject(ReviewRecord.class, LL_L.ENUM_DOMAIN_REVIEW_RECORD);
        putDomainObject(Story.class, LL_L.ENUM_DOMAIN_STORY);
        putDomainObject(Translation.class, LL_L.ENUM_DOMAIN_TRANSLATION);
    }
}
