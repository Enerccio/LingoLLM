package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.LessonSection;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.repository.ComplexTopicRepository;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.dto.TopicStep;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The topics of the learner (the tab Topics): a plan of lessons written by the model, gone through step by step
 * ({@link #steps}). Writing them is {@link TopicGenerationService}'s.
 */
public interface ComplexTopicService extends LanguageBoundService<ComplexTopic, ComplexTopicRepository> {

    /** The most lessons a topic has (a long one is planned in batches, {@code TopicGenerationService.PLAN_BATCH}). */
    int MAX_LESSONS = 100;

    /** @return the topics of the current user in the profile, unfinished first, then the newest first */
    List<ComplexTopic> findNewestFirst(Language language) throws Exception;

    /**
     * @return the lessons of the topic in the order of its plan, one for every part; null for a part whose lesson is
     * not written yet
     */
    List<Lesson> findLessons(ComplexTopic topic) throws Exception;

    /**
     * The due cards of the profile to review after the lesson of a topic: those of earlier lessons and topics (not the
     * lesson's own items), as the Study tab orders them, at most {@link Lesson#getTopicReviews()}.
     */
    List<SrsReview> reviewCards(Lesson lesson, Date now) throws Exception;

    /** @return the topics of every user that are not finished; for the overnight preparation */
    List<ComplexTopic> findUnfinishedOfEveryUser() throws Exception;

    /**
     * Moves the learner on to the step (never back): the topic is finished when the step is the last one
     * ({@link TopicStep.Kind#DONE}).
     *
     * @return the topic as saved
     */
    ComplexTopic advance(ComplexTopic topic, int step) throws Exception;

    /**
     * The steps of the topic with its lessons ({@link #findLessons}): for every lesson, every section and then its
     * exercises (when it has any), then the review of earlier items and the translation when the lesson has them
     * ({@link Lesson#getTopicReviews()}, {@link Lesson#getTopicTranslation()}); a lesson not written yet is a {@link TopicStep.Kind#WAITING} step and nothing comes
     * after it; when every lesson is written the last step is {@link TopicStep.Kind#DONE}.
     */
    static List<TopicStep> steps(ComplexTopic topic, List<Lesson> lessons) {
        List<TopicStep> steps = new ArrayList<>();
        int count = topic.getParts().size();
        for (int part = 0; part < count; part++) {
            Lesson lesson = part < lessons.size() ? lessons.get(part) : null;
            if (lesson == null) {
                steps.add(new TopicStep(TopicStep.Kind.WAITING, part, 0));
                return steps;
            }
            List<LessonSection> sections = sectionsOf(lesson);
            for (int section = 0; section < sections.size(); section++) {
                steps.add(new TopicStep(TopicStep.Kind.PART, part, section));
                if (!questionsOf(lesson, section).isEmpty()) {
                    steps.add(new TopicStep(TopicStep.Kind.EXERCISES, part, section));
                }
            }
            if (lesson.getTopicReviews() > 0) {
                steps.add(new TopicStep(TopicStep.Kind.REVIEW, part, 0));
            }
            if (lesson.getTopicTranslation() != null) {
                steps.add(new TopicStep(TopicStep.Kind.TRANSLATE, part, 0));
            }
        }
        steps.add(new TopicStep(TopicStep.Kind.DONE, count, 0));
        return steps;
    }

    /**
     * Whether the step is the last exercises of its lesson: doing it finishes the lesson (its answers are judged and
     * its items reviewed).
     */
    static boolean finishesLesson(List<TopicStep> steps, int index) {
        TopicStep step = steps.get(index);
        if (step.kind() != TopicStep.Kind.EXERCISES) {
            return false;
        }
        for (int next = index + 1; next < steps.size(); next++) {
            TopicStep later = steps.get(next);
            if (later.lesson() != step.lesson()) {
                return true;
            }
            if (later.kind() == TopicStep.Kind.EXERCISES) {
                return false;
            }
        }
        return true;
    }

    /** The sections of the lesson; a lesson that is not split is one section of its whole explanation. */
    static List<LessonSection> sectionsOf(Lesson lesson) {
        List<LessonSection> sections = lesson.getSections();
        if (!sections.isEmpty()) {
            return sections;
        }
        List<Integer> items = new ArrayList<>();
        for (int i = 0; i < lesson.getItems().size(); i++) {
            items.add(i);
        }
        return List.of(new LessonSection(lesson.getTitle(), lesson.getExplanation(), items));
    }

    /** The ordinals of the questions of the lesson's exercises about the items of the section, in their order. */
    static List<Integer> questionsOf(Lesson lesson, int section) {
        List<LessonSection> sections = sectionsOf(lesson);
        if (section < 0 || section >= sections.size()) {
            return List.of();
        }
        List<Integer> items = sections.get(section).items();
        List<Integer> questionItems = lesson.getQuestionItems();
        List<Integer> ordinals = new ArrayList<>();
        for (int ordinal = 0; ordinal < questionItems.size(); ordinal++) {
            if (items.contains(questionItems.get(ordinal))) {
                ordinals.add(ordinal);
            }
        }
        return ordinals;
    }

    /**
     * How far the learner is in the topic, 0 to 1: the steps done of all the steps, where a lesson not written yet
     * counts as many steps as the written ones have on average (one when none is written), so the share does not jump
     * to the end while a lesson waits. 1 at {@link TopicStep.Kind#DONE}.
     *
     * @param parts how many lessons the plan has
     * @param step  the index of the step to do next
     */
    static double progress(List<TopicStep> steps, int parts, int step) {
        if (steps.isEmpty()) {
            return 0;
        }
        if (steps.get(Math.min(step, steps.size() - 1)).kind() == TopicStep.Kind.DONE) {
            return 1;
        }
        int lessonSteps = 0;
        Set<Integer> written = new HashSet<>();
        for (TopicStep each : steps) {
            if (each.kind() != TopicStep.Kind.WAITING && each.kind() != TopicStep.Kind.DONE) {
                lessonSteps++;
                written.add(each.lesson());
            }
        }
        double average = written.isEmpty() ? 1 : (double) lessonSteps / written.size();
        double total = lessonSteps + Math.max(0, parts - written.size()) * average;
        return total <= 0 ? 0 : Math.min(1, Math.min(step, lessonSteps) / total);
    }
}
