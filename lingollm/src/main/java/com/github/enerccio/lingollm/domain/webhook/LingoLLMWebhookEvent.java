package com.github.enerccio.lingollm.domain.webhook;

import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.llm.commons.domain.webhook.WebhookEventType;

/**
 * The events LingoLLM tells a user's webhooks about (the platform's {@code WebhookService}; the test {@code ping} is the
 * platform's). The code is the envelope's {@code type} and the {@code X-Lingollm-Event} header, stored in a webhook's events and
 * in the deliveries: never rename one. The data of each is made by {@link LingoLLMWebhookEvents}.
 */
public enum LingoLLMWebhookEvent implements WebhookEventType {

    STUDY_ANSWERED("study.answered", LL_L.ENUM_WEBHOOK_EVENT_STUDY_ANSWERED),
    LESSON_FINISHED("lesson.finished", LL_L.ENUM_WEBHOOK_EVENT_LESSON_FINISHED),
    TEST_FINISHED("test.finished", LL_L.ENUM_WEBHOOK_EVENT_TEST_FINISHED),
    TRANSLATION_GRADED("translation.graded", LL_L.ENUM_WEBHOOK_EVENT_TRANSLATION_GRADED),
    PRACTICE_SYNCED("practice.synced", LL_L.ENUM_WEBHOOK_EVENT_PRACTICE_SYNCED),
    TOPIC_READY("topic.ready", LL_L.ENUM_WEBHOOK_EVENT_TOPIC_READY),
    REVIEWS_DUE("reviews.due", LL_L.ENUM_WEBHOOK_EVENT_REVIEWS_DUE, 9),
    STREAK_AT_RISK("streak.at_risk", LL_L.ENUM_WEBHOOK_EVENT_STREAK_AT_RISK, 20),
    WEEKLY_SUMMARY("summary.weekly", LL_L.ENUM_WEBHOOK_EVENT_WEEKLY_SUMMARY);

    private final String code;
    private final LL_L label;
    private final Integer defaultHour;

    LingoLLMWebhookEvent(String code, LL_L label) {
        this(code, label, null);
    }

    LingoLLMWebhookEvent(String code, LL_L label, Integer defaultHour) {
        this.code = code;
        this.label = label;
        this.defaultHour = defaultHour;
    }

    @Override
    public String getCode() {
        return code;
    }

    @Override
    public LL_L getLabel() {
        return label;
    }

    /** The hour of the day of a scheduled event (a webhook may set its own), {@code null} for the others. */
    @Override
    public Integer getDefaultHour() {
        return defaultHour;
    }
}
