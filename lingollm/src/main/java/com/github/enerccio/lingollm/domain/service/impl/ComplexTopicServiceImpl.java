package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.repository.ComplexTopicRepository;
import com.github.enerccio.lingollm.domain.repository.LessonRepository;
import com.github.enerccio.lingollm.domain.service.ComplexTopicService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonItemService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.domain.service.TranslationService;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.dto.TopicStep;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ComplexTopicServiceImpl extends LanguageBoundServiceImpl<ComplexTopic, ComplexTopicRepository>
        implements ComplexTopicService {

    @Autowired
    private LessonRepository lessonRepository;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private LessonItemService lessonItemService;

    @Autowired
    private StudyService studyService;

    @Autowired
    private TranslationService translationService;

    @Override
    @CommonTxReadOnly
    public List<ComplexTopic> findNewestFirst(Language language) throws Exception {
        if (language == null || language.getId() == null) {
            return List.of();
        }
        return findAllForUser(language).stream()
                .sorted(Comparator.comparing(ComplexTopic::isFinished)
                        .thenComparing(ComplexTopic::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    @Override
    @CommonTxReadOnly
    public List<Lesson> findLessons(ComplexTopic topic) throws Exception {
        ComplexTopic loaded = topic == null || topic.getId() == null ? null : find(topic.getId());
        if (loaded == null) {
            return List.of();
        }
        int count = loaded.getParts().size();
        List<Lesson> lessons = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            lessons.add(null);
        }
        for (Lesson lesson : lessonRepository.findByTopic(loaded)) {
            Integer part = lesson.getTopicPart();
            if (part != null && part >= 0 && part < count && lessons.get(part) == null) {
                lessons.set(part, lesson);
            }
        }
        return lessons;
    }

    @Override
    @CommonTxReadOnly
    public List<SrsReview> reviewCards(Lesson lesson, Date now) throws Exception {
        int limit = lesson.getTopicReviews();
        if (limit <= 0 || lesson.getLanguage() == null) {
            return List.of();
        }
        Language profile = languageService.find(lesson.getLanguage().getId());
        Set<String> own = new HashSet<>();
        for (SrsEntity item : lessonItemService.resolve(profile, lesson.getItems(), List.of())) {
            if (item != null && item.getId() != null) {
                own.add(key(item));
            }
        }
        List<SrsReview> due = studyService.findDue(profile, now).stream()
                .filter(card -> card.copy() == null && !own.contains(key(card.item())))
                .toList();
        List<SrsReview> ordered = studyService.studyCards(due, now);
        return List.copyOf(ordered.subList(0, Math.min(limit, ordered.size())));
    }

    private static String key(SrsEntity item) {
        String type = switch (item) {
            case Word _ -> "word";
            case Glyph _ -> "glyph";
            case Grammar _ -> "grammar";
            default -> item.getClass().getName();
        };
        return type + ":" + item.getId();
    }

    @Override
    @CommonTxReadOnly
    public List<ComplexTopic> findUnfinishedOfEveryUser() throws Exception {
        return getRepository().findUnfinishedOfEveryUser();
    }

    @Override
    @CommonTx
    public ComplexTopic advance(ComplexTopic topic, int step) throws Exception {
        ComplexTopic loaded = find(topic.getId());
        if (loaded == null) {
            throw new IllegalArgumentException("No such topic");
        }
        List<TopicStep> steps = ComplexTopicService.steps(loaded, findLessons(loaded));
        int target = Math.max(loaded.getStep(), Math.min(step, steps.size() - 1));
        if (target == loaded.getStep()) {
            return loaded;
        }
        loaded.setStep(target);
        if (steps.get(target).kind() == TopicStep.Kind.DONE) {
            loaded.setFinished(true);
        }
        return save(loaded);
    }

    /** A topic goes with its lessons and their translation exercises. */
    @Override
    @CommonTx
    public ComplexTopic delete(ComplexTopic topic, boolean permanently) throws Exception {
        ComplexTopic loaded = topic == null || topic.getId() == null ? null : find(topic.getId());
        if (loaded != null) {
            for (Lesson lesson : lessonRepository.findByTopic(loaded)) {
                String translation = lesson.getTopicTranslation();
                if (translation != null) {
                    Translation exercise = translationService.findForUser(translation);
                    if (exercise != null && !exercise.isDeleted()) {
                        translationService.delete(exercise, permanently);
                    }
                }
                lessonService.delete(lesson, permanently);
            }
        }
        return super.delete(topic, permanently);
    }
}
