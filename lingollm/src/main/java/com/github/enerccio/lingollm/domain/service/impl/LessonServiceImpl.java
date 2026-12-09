package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.webhook.LingoLLMWebhookEvents;
import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.model.LessonItemOutcome;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.domain.service.FreeChatService;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonItemService;
import com.github.enerccio.lingollm.domain.service.SrsService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgedQuestion;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.repository.LessonRepository;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.TestService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class LessonServiceImpl extends LanguageBoundServiceImpl<Lesson, LessonRepository> implements LessonService {

    @Autowired
    private TestService testService;

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private LingoLLMWebhookEvents webhookEvents;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private WordService wordService;

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private LessonItemService lessonItemService;

    @Autowired
    private FreeChatService freeChatService;

    @Override
    @CommonTxReadOnly
    public Lesson findToday(Language language) throws Exception {
        if (language == null || language.getId() == null) {
            return null;
        }
        List<Lesson> lessons = getRepository().findByDay(currentUser, language, statisticsService.today(),
                LessonKind.DAILY);
        return lessons.isEmpty() ? null : lessons.getFirst();
    }

    @Override
    @CommonTxReadOnly
    public List<Lesson> findNewestFirst(Language language) throws Exception {
        if (language == null || language.getId() == null) {
            return List.of();
        }
        return getRepository().findNewestFirst(currentUser, language);
    }

    @Override
    @CommonTxReadOnly
    public Test findTest(Lesson lesson) throws Exception {
        Lesson loaded = lesson == null || lesson.getId() == null ? null : find(lesson.getId());
        return loaded == null || loaded.getTest() == null ? null : testService.find(loaded.getTest().getId());
    }

    @Override
    @CommonTx
    public Lesson finish(Lesson lesson) throws Exception {
        Lesson loaded = find(lesson.getId());
        if (loaded.isFinished()) {
            return loaded;
        }
        loaded.setFinished(true);
        Lesson saved = save(loaded);
        statisticsService.recordLesson(saved.getLanguage());
        webhookEvents.lessonFinished(saved);
        return saved;
    }

    @Override
    @CommonTx
    public Lesson complete(Lesson lesson, List<JudgedQuestion> judged, List<Word> defaultWords) throws Exception {
        Lesson loaded = find(lesson.getId());
        if (loaded.isFinished()) {
            return loaded;
        }
        List<LessonItemRef> items = loaded.getItems();
        List<Integer> questionItems = loaded.getQuestionItems();
        Map<Integer, List<TestVerdict>> verdicts = new HashMap<>();
        for (JudgedQuestion question : judged) {
            int ordinal = question.question().getOrdinal();
            if (ordinal >= 0 && ordinal < questionItems.size()) {
                verdicts.computeIfAbsent(questionItems.get(ordinal), index -> new ArrayList<>()).add(question.verdict());
            }
        }
        Language language = languageService.find(loaded.getLanguage().getId());
        List<SrsEntity> entities = lessonItemService.resolve(language, items, defaultWords);
        boolean movesSrs = loaded.getKind().movesSrs();
        List<LessonItemOutcome> outcomes = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            List<TestVerdict> about = verdicts.getOrDefault(i, List.of());
            boolean correct = !about.isEmpty() && !about.contains(TestVerdict.WRONG);
            SrsEntity item = entities.get(i);
            if (item == null) {
                outcomes.add(null);
            } else if (movesSrs) {
                outcomes.add(reviewed(language, item, correct, items.get(i).direction()));
            } else {
                SrsLevel level = item.getSrsLevel(items.get(i).direction());
                outcomes.add(new LessonItemOutcome(correct, level, level));
            }
        }
        loaded.setOutcomes(outcomes);
        loaded.setFinished(true);
        Lesson saved = save(loaded);
        statisticsService.recordLesson(language);
        webhookEvents.lessonFinished(saved);
        return saved;
    }

    private LessonItemOutcome reviewed(Language language, SrsEntity item, boolean correct, SrsDirection direction)
            throws Exception {
        return switch (item) {
            case Word word -> reviewed(wordService, language, word, correct, direction);
            case Glyph glyph -> reviewed(glyphService, language, glyph, correct, direction);
            case Grammar grammar -> reviewed(grammarService, language, grammar, correct, SrsDirection.FORWARD);
            default -> throw new IllegalArgumentException("Not an item of a lesson: " + item);
        };
    }

    private static <T extends SrsEntity> LessonItemOutcome reviewed(SrsService<T, ?> service, Language language, T item,
                                                                  boolean correct, SrsDirection direction)
            throws Exception {
        SrsLevel before = item.getSrsLevel(direction);
        T saved = service.review(language, item, correct, direction);
        return new LessonItemOutcome(correct, before, saved.getSrsLevel(direction));
    }

    @Override
    @CommonTxReadOnly
    public List<LessonItemRef> findMistakes(Language language, int limit) throws Exception {
        if (language == null || language.getId() == null || limit <= 0) {
            return List.of();
        }
        LocalDate since = statisticsService.today().minusDays(MISTAKE_DAYS - 1);
        Set<String> seen = new HashSet<>();
        List<LessonItemRef> mistakes = new ArrayList<>();
        for (Lesson lesson : getRepository().findNewestFirst(currentUser, language)) {
            if (lesson.getDay() == null || lesson.getDay().isBefore(since)) {
                break;
            }
            if (!lesson.isFinished()) {
                continue;
            }
            List<LessonItemRef> items = lesson.getItems();
            List<LessonItemOutcome> outcomes = lesson.getOutcomes();
            for (int i = 0; i < items.size() && i < outcomes.size(); i++) {
                LessonItemRef item = items.get(i);
                LessonItemOutcome outcome = outcomes.get(i);
                // the newest outcome of an item decides: one practised right since is no mistake any more
                if (outcome == null || !seen.add(identity(item))) {
                    continue;
                }
                if (!outcome.correct() && mistakes.size() < limit) {
                    mistakes.add(new LessonItemRef(item.type(), LessonItemRef.Role.REVIEW, item.script(), item.name(),
                            item.reading(), item.meaning(), item.direction()));
                }
            }
        }
        return mistakes;
    }

    private static String identity(LessonItemRef item) {
        return item.type() + "|" + item.script() + "|" + item.name() + "|" + item.reading() + "|" + item.direction();
    }

    @Override
    @CommonTxReadOnly
    public LessonKind nextKind(Language language) throws Exception {
        return findToday(language) == null ? LessonKind.DAILY : LessonKind.EXTRA;
    }

    /**
     * Deleting a lesson deletes (soft or hard, like the lesson) its exercises and its chat.
     */
    @Override
    @CommonTx
    public Lesson delete(Lesson lesson, boolean hard) throws Exception {
        if (lesson != null && lesson.getId() != null) {
            Lesson loaded = find(lesson.getId());
            if (loaded != null && loaded.getTest() != null) {
                Test test = testService.find(loaded.getTest().getId());
                if (test != null) {
                    testService.delete(test, hard);
                }
            }
            if (loaded != null && loaded.getChat() != null) {
                FreeChat chat = freeChatService.find(loaded.getChat().getId());
                if (chat != null) {
                    freeChatService.delete(chat, hard);
                }
            }
        }
        return super.delete(lesson, hard);
    }

}
