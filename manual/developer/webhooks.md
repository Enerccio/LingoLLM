---
label: Webhooks
order: 904
covers:
  - lingollm/src/main/java/com/github/enerccio/lingollm/domain/webhook
  - lingollm/src/main/resources/migration/V3__webhooks.sql
verified: dd5b148
---

# Webhooks

LingoLLM tells other programs what a learner does: the user's webhooks (**Settings → Webhooks**, the platform's
`WebhooksView`) get a `POST` of each event. The webhooks are the platform's (llm-vaadin-commons, its
[Webhooks](https://enerccio.github.io/llm-vaadin-commons/webhooks/) page: storing, the envelope, signing, retries, the
permission `NOTIFICATIONS`, the actor of an API call); LingoLLM gives the events: `LingoLLMWebhookEvent` (the codes, a
`WebhookEventType` enum) and `LingoLLMWebhookEvents` (the `WebhookEventSource` bean, which makes their data and the
scheduled ones). The tables `webhooks` and `webhook_deliveries` are migration `V3__webhooks.sql`.

```json
{"id": "6f1c…", "type": "study.answered", "version": 1, "createdAt": "2026-12-09T08:31:02.114Z", "user": "alex",
 "day": "2026-12-09",
 "data": {"profile": {"id": "…", "name": "German at work", "language": "GERMAN"},
          "item": {"type": "WORD", "id": "…", "name": "Katze", "reading": ""}, "direction": "FORWARD",
          "grade": "NORMAL", "correct": true, "levelBefore": "NONE", "levelAfter": "APPRENTICE_1", "source": "STUDY"}}
```

The headers are `X-Lingollm-Event`, `X-Lingollm-Delivery`, `X-Lingollm-Timestamp` and `X-Lingollm-Signature`
(`sha256=` and the hex HMAC-SHA256 of `timestamp + "." + body`, the secret's UTF-8 bytes as the key). An event of a
change made through the API or MCP has `actor` (the key that made it). Every event about a profile has `profile`
(`id`, `name` (the profile's own name, may be null), `language`: the template, `Languages`).

## Events

| Code | When | `data` |
|---|---|---|
| `study.answered` | a graded answer: the Study tab, a lesson's exercise, the random test of the Writing tab (`ReviewRecordServiceImpl.record`; an undo sends nothing) | `item` (`type` WORD/GLYPH/GRAMMAR, `id`, `name`, `reading` or `meaning`), `copy` (the deck card of a copy), `direction`, `grade`, `correct`, `levelBefore`, `levelAfter`, `source` (`ReviewSource`) |
| `lesson.finished` | `LessonService.finish` or `complete` (once) | `lesson` (`id`, `title`, `kind`, `day`), `items`, and for a completed one `judged` and `correct` |
| `test.finished` | the first judging of a test's answers (`TestJudgingServiceImpl.judge`; judging them again with the model sends nothing) | `test` (`id`, `name`, `type`), `resultId`, `score`, `maxScore`, `questions`, `correct`, `partial`, `level` (a grade test) |
| `translation.graded` | the model graded a translation exercise | `id`, `topic`, `level`, `score`, `maxScore`, `answered`, `verdicts` (one per sentence), `summary` |
| `practice.synced` | a WaniKani or Bunpro synchronization (by hand or the hourly one) that saw answers or moved levels | `service` (`WaniKani`, `Bunpro`), `reviews` (the answers there), `itemsUpdated` |
| `topic.ready` | the overnight preparation wrote the next lesson of a topic (`TopicGenerationService.prepare`) | `topic` (`id`, `title`, `lessons`: how many the plan has), `lesson` (`id`, `title`, `part`: its number in the topic, from 1) |
| `reviews.due` | once a day at the webhook's hour (9 by default), when a profile has something to study | `review` (all profiles), `profiles` (each with `review` and `learn`, as *All due cards* counts them) |
| `streak.at_risk` | once a day at the webhook's hour (20 by default), when a profile has a day streak and nothing done today | `profiles` (each with `streak`) |
| `summary.weekly` | once a week, from Monday | `from`, `to` (the Monday and Sunday before), `profiles` (each with `daysActive`, `lessons`, `answers`, `correct`, `outsideReviews`, `streak`); the envelope's `day` is `from` |

The hours are the server's (`StatisticsService.today()` and the worker's clock). The scheduled events are made by
`runScheduled`, which the platform's `WebhookWorker` calls every minute as each user with a webhook on; each goes
once a day (a week) to a webhook (`Webhook.getSentFor`). An event is made inside the service's transaction and only
when a webhook wants it; a failure is logged and never breaks what caused it.

## Tests

`LingoLLMWebhookTest` (a receiver on the loopback): the events and their hours, a card answered, a lesson finished
once, the data of a test, a translation and a synchronization, reviews waiting at their hour once a day, a streak at
risk and the week's summary. The platform's `WebhookTest` covers signing, retries and the permission.
