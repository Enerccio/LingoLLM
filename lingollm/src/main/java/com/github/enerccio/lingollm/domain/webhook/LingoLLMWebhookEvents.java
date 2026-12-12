package com.github.enerccio.lingollm.domain.webhook;

import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.StudyGrade;
import com.github.enerccio.lingollm.domain.model.LessonItemOutcome;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.TranslationSentence;
import com.github.enerccio.lingollm.domain.model.impl.DailyStatistic;
import com.github.enerccio.lingollm.domain.model.impl.DeckCard;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.ReviewRecordService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.domain.service.dto.ReviewCounts;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.ui.workspace.LanguageUIBase;
import com.github.enerccio.lingollm.ui.workspace.StudyCards;
import com.github.enerccio.llm.commons.domain.model.impl.Webhook;
import com.github.enerccio.llm.commons.domain.service.WebhookService;
import com.github.enerccio.llm.commons.domain.webhook.WebhookEventSource;
import com.github.enerccio.llm.commons.domain.webhook.WebhookEventType;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.hibernate.Hibernate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Turns what happens in LingoLLM into the webhooks' events and makes the scheduled ones (see the developer manual's page
 * Webhooks for the data of each). Called by the services, for the current user, inside their transactions: an event never
 * breaks what caused it, a failure is only logged. Without a webhook that wants the event nothing is computed. Every event
 * about a profile has its {@code profile} ({@code id}, {@code name}, {@code language}).
 */
public class LingoLLMWebhookEvents implements WebhookEventSource {

    private static final Logger log = LoggerFactory.getLogger(LingoLLMWebhookEvents.class);

    @Autowired
    @Lazy
    private WebhookService webhookService;

    @Autowired
    @Lazy
    private LanguageService languageService;

    @Autowired
    @Lazy
    private StudyService studyService;

    @Autowired
    @Lazy
    private StatisticsService statisticsService;

    @Autowired
    @Lazy
    private ReviewRecordService reviewRecordService;

    @Override
    public List<? extends WebhookEventType> eventTypes() {
        return List.of(LingoLLMWebhookEvent.values());
    }

    /** What the event needs: the webhooks that want it, then the data. */
    @FunctionalInterface
    private interface Data {
        JsonObject build() throws Exception;
    }

    private void fire(LingoLLMWebhookEvent event, LocalDate day, Data data) {
        try {
            if (webhookService.listeners(event).isEmpty()) {
                return;
            }
            webhookService.publish(event, day, data.build());
        } catch (Exception e) {
            log.warn("The webhook event {} was not queued", event.getCode(), e);
        }
    }

    private LocalDate today() {
        return statisticsService.today();
    }

    // --- what the learner does ---

    /** An answer of a card (the Study tab, a lesson's exercise, the random test of the Writing tab). */
    public void answered(Language profile, SrsEntity item, DeckCard copy, SrsDirection direction, StudyGrade grade,
                         SrsLevel before, SrsLevel after, ReviewSource source) {
        fire(LingoLLMWebhookEvent.STUDY_ANSWERED, today(), () -> {
            JsonObject data = new JsonObject();
            data.add("profile", profile(profile));
            data.add("item", item(item));
            if (copy != null) {
                data.addProperty("copy", copy.getUuid());
            }
            data.addProperty("direction", direction.name());
            data.addProperty("grade", grade.name());
            data.addProperty("correct", !grade.isFail());
            data.addProperty("levelBefore", before == null ? null : before.name());
            data.addProperty("levelAfter", after == null ? null : after.name());
            data.addProperty("source", source.name());
            return data;
        });
    }

    /** A lesson finished (with its exercises judged or without). */
    public void lessonFinished(Lesson lesson) {
        fire(LingoLLMWebhookEvent.LESSON_FINISHED, today(), () -> {
            JsonObject data = new JsonObject();
            data.add("profile", profile(lesson.getLanguage()));
            JsonObject json = new JsonObject();
            json.addProperty("id", lesson.getUuid());
            json.addProperty("title", lesson.getTitle());
            json.addProperty("kind", lesson.getKind().name());
            json.addProperty("day", lesson.getDay() == null ? null : lesson.getDay().toString());
            data.add("lesson", json);
            List<LessonItemOutcome> outcomes = lesson.getOutcomes();
            data.addProperty("items", lesson.getItems().size());
            if (outcomes != null && !outcomes.isEmpty()) {
                data.addProperty("correct", outcomes.stream().filter(o -> o != null && o.correct()).count());
                data.addProperty("judged", outcomes.stream().filter(o -> o != null).count());
            }
            return data;
        });
    }

    /** The next lesson of a topic was written overnight and waits for the learner. */
    public void topicReady(ComplexTopic topic, Lesson lesson) {
        fire(LingoLLMWebhookEvent.TOPIC_READY, today(), () -> {
            JsonObject data = new JsonObject();
            data.add("profile", profile(lesson.getLanguage()));
            JsonObject json = new JsonObject();
            json.addProperty("id", topic.getUuid());
            json.addProperty("title", topic.getTitle());
            json.addProperty("lessons", topic.getParts().size());
            data.add("topic", json);
            JsonObject ready = new JsonObject();
            ready.addProperty("id", lesson.getUuid());
            ready.addProperty("title", lesson.getTitle());
            ready.addProperty("part", lesson.getTopicPart() == null ? 1 : lesson.getTopicPart() + 1);
            data.add("lesson", ready);
            return data;
        });
    }

    /** The answers of a test judged for the first time. */
    public void testFinished(Language profile, TestResult result) {
        fire(LingoLLMWebhookEvent.TEST_FINISHED, today(), () -> {
            JsonObject data = new JsonObject();
            data.add("profile", profile(profile));
            Test test = (Test) Hibernate.unproxy(result.getTest());
            JsonObject json = new JsonObject();
            json.addProperty("id", test.getUuid());
            json.addProperty("name", test.getName());
            json.addProperty("type", test.getType().name());
            data.add("test", json);
            data.addProperty("resultId", result.getUuid());
            data.addProperty("score", result.getScore());
            data.addProperty("maxScore", result.getMaxScore());
            data.addProperty("questions", result.getQuestionCount());
            data.addProperty("correct", result.getCorrectCount());
            data.addProperty("partial", result.getPartialCount());
            if (result.getLevel() != null) {
                data.addProperty("level", result.getLevel().name());
            }
            return data;
        });
    }

    /** A translation exercise graded by the model. */
    public void translationGraded(Translation translation) {
        fire(LingoLLMWebhookEvent.TRANSLATION_GRADED, today(), () -> {
            JsonObject data = new JsonObject();
            data.add("profile", profile(translation.getLanguage()));
            data.addProperty("id", translation.getUuid());
            data.addProperty("topic", translation.getTopic());
            if (translation.getLevel() != null) {
                data.addProperty("level", translation.getLevel().name());
            }
            data.addProperty("score", translation.getScore());
            data.addProperty("maxScore", translation.getMaxScore());
            data.addProperty("answered", translation.getAnswered());
            JsonArray verdicts = new JsonArray();
            for (TranslationSentence sentence : translation.getSentences()) {
                verdicts.add(sentence.verdict() == null ? null : sentence.verdict().name());
            }
            data.add("verdicts", verdicts);
            data.addProperty("summary", translation.getSummary());
            return data;
        });
    }

    /**
     * A synchronization with WaniKani or Bunpro that changed something: the answers seen there and the items whose levels
     * it moved.
     */
    public void practiceSynced(Language profile, String service, int reviews, int itemsUpdated) {
        if (reviews == 0 && itemsUpdated == 0) {
            return;
        }
        fire(LingoLLMWebhookEvent.PRACTICE_SYNCED, today(), () -> {
            JsonObject data = new JsonObject();
            data.add("profile", profile(profile));
            data.addProperty("service", service);
            data.addProperty("reviews", reviews);
            data.addProperty("itemsUpdated", itemsUpdated);
            return data;
        });
    }

    // --- scheduled ---

    /**
     * The scheduled events of the current user's webhooks that are due at the time: {@code reviews.due} and
     * {@code streak.at_risk} at their hour of the day (the server's), when there is something to say, and
     * {@code summary.weekly} on Mondays about the week before. Each goes once a day (a week) to a webhook. The platform's
     * worker calls it as each user with a webhook on.
     */
    @Override
    public void runScheduled(LocalDateTime now) throws Exception {
        LocalDate today = now.toLocalDate();
        List<Webhook> due = due(LingoLLMWebhookEvent.REVIEWS_DUE, today, now);
        if (!due.isEmpty()) {
            JsonArray profiles = new JsonArray();
            int total = 0;
            for (Language profile : languageService.findAllForUser()) {
                StudyService.StudyCounts counts = counts(profile);
                if (counts.review() > 0 || counts.learn() > 0) {
                    JsonObject json = profile(profile);
                    json.addProperty("review", counts.review());
                    json.addProperty("learn", counts.learn());
                    profiles.add(json);
                    total += counts.review();
                }
            }
            if (!profiles.isEmpty()) {
                JsonObject data = new JsonObject();
                data.addProperty("review", total);
                data.add("profiles", profiles);
                webhookService.publish(LingoLLMWebhookEvent.REVIEWS_DUE, today, data, due);
            }
            mark(due, LingoLLMWebhookEvent.REVIEWS_DUE, today);
        }
        List<Webhook> risk = due(LingoLLMWebhookEvent.STREAK_AT_RISK, today, now);
        if (!risk.isEmpty()) {
            JsonArray profiles = new JsonArray();
            for (Language profile : languageService.findAllForUser()) {
                int streak = statisticsService.streak(profile);
                if (streak > 0 && !activeToday(profile)) {
                    JsonObject json = profile(profile);
                    json.addProperty("streak", streak);
                    profiles.add(json);
                }
            }
            if (!profiles.isEmpty()) {
                JsonObject data = new JsonObject();
                data.add("profiles", profiles);
                webhookService.publish(LingoLLMWebhookEvent.STREAK_AT_RISK, today, data, risk);
            }
            mark(risk, LingoLLMWebhookEvent.STREAK_AT_RISK, today);
        }
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        List<Webhook> weekly = new ArrayList<>();
        for (Webhook webhook : webhookService.listeners(LingoLLMWebhookEvent.WEEKLY_SUMMARY)) {
            if (!weekStart.toString().equals(webhook.getSentFor(LingoLLMWebhookEvent.WEEKLY_SUMMARY))) {
                weekly.add(webhook);
            }
        }
        if (!weekly.isEmpty()) {
            LocalDate from = weekStart.minusDays(7);
            webhookService.publish(LingoLLMWebhookEvent.WEEKLY_SUMMARY, from, weekly(from, today), weekly);
            mark(weekly, LingoLLMWebhookEvent.WEEKLY_SUMMARY, weekStart);
        }
    }

    /** The webhooks that want the event, whose hour has come today and that did not get it today. */
    private List<Webhook> due(LingoLLMWebhookEvent event, LocalDate today, LocalDateTime now) throws Exception {
        List<Webhook> due = new ArrayList<>();
        for (Webhook webhook : webhookService.listeners(event)) {
            Integer hour = webhook.getHour(event);
            if (hour != null && now.getHour() >= hour && !today.toString().equals(webhook.getSentFor(event))) {
                due.add(webhook);
            }
        }
        return due;
    }

    private void mark(List<Webhook> webhooks, LingoLLMWebhookEvent event, LocalDate key) throws Exception {
        for (Webhook webhook : webhooks) {
            webhook.setSentFor(event, key.toString());
            webhookService.saveMarks(webhook);
        }
    }

    /** The reviews and new items of <i>All due cards</i> of the profile, as the Study tab counts them. */
    private StudyService.StudyCounts counts(Language profile) throws Exception {
        LanguageUIBase owner = (LanguageUIBase) profile.getLanguage().create(null);
        owner.setLanguage(profile);
        StudyCards cards = new StudyCards(owner);
        Date now = studyService.now();
        List<SrsReview> all = studyService.allCards(profile, cards.allDeckCards(), now);
        return studyService.count(all, now, studyService.newCardLimit(profile));
    }

    private boolean activeToday(Language profile) throws Exception {
        List<DailyStatistic> days = statisticsService.lastDays(profile, 1);
        return !days.isEmpty() && days.getLast().isActive();
    }

    /** The seven days from the day, per profile. */
    JsonObject weekly(LocalDate from, LocalDate today) throws Exception {
        LocalDate to = from.plusDays(6);
        JsonObject data = new JsonObject();
        data.addProperty("from", from.toString());
        data.addProperty("to", to.toString());
        JsonArray profiles = new JsonArray();
        int span = (int) (today.toEpochDay() - from.toEpochDay()) + 1;
        for (Language profile : languageService.findAllForUser()) {
            int active = 0;
            int lessons = 0;
            int outside = 0;
            for (DailyStatistic day : statisticsService.lastDays(profile, span)) {
                if (!day.getDay().isBefore(from) && !day.getDay().isAfter(to)) {
                    active += day.isActive() ? 1 : 0;
                    lessons += day.getLessons();
                    outside += day.getOutsideReviews();
                }
            }
            ReviewCounts answers = reviewRecordService.count(profile, from, to);
            JsonObject json = profile(profile);
            json.addProperty("daysActive", active);
            json.addProperty("lessons", lessons);
            json.addProperty("answers", answers.total());
            json.addProperty("correct", answers.right());
            json.addProperty("outsideReviews", outside);
            json.addProperty("streak", statisticsService.streak(profile));
            profiles.add(json);
        }
        data.add("profiles", profiles);
        return data;
    }

    // --- the data ---

    private JsonObject profile(Language profile) throws Exception {
        // the session's profile is only a reference: the name comes from the stored one
        Language loaded = profile.getId() != null ? languageService.find(profile.getId()) : profile;
        if (loaded == null) {
            loaded = profile;
        }
        JsonObject json = new JsonObject();
        json.addProperty("id", loaded.getUuid());
        json.addProperty("name", loaded.getNameOverride());
        json.addProperty("language", loaded.getLanguage() == null ? null : loaded.getLanguage().name());
        return json;
    }

    private static JsonObject item(SrsEntity item) {
        JsonObject json = new JsonObject();
        SrsEntity plain = (SrsEntity) Hibernate.unproxy(item);
        switch (plain) {
            case Word word -> {
                json.addProperty("type", "WORD");
                json.addProperty("name", word.getName());
                json.addProperty("reading", word.getReading());
            }
            case Glyph glyph -> {
                json.addProperty("type", "GLYPH");
                json.addProperty("name", glyph.getName());
                json.addProperty("reading", glyph.getReading());
            }
            case Grammar grammar -> {
                json.addProperty("type", "GRAMMAR");
                json.addProperty("name", grammar.getName());
                json.addProperty("meaning", grammar.getMeaning());
            }
            default -> json.addProperty("type", plain.getClass().getSimpleName().toUpperCase());
        }
        json.addProperty("id", plain.getUuid());
        return json;
    }
}
