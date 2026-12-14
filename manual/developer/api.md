---
label: HTTP API
order: 905
covers:
  - lingollm/src/main/java/com/github/enerccio/lingollm/api
  - lingollm/src/main/java/com/github/enerccio/lingollm/domain/service/LearningUsageService.java
  - lingollm/src/main/java/com/github/enerccio/lingollm/domain/service/impl/LearningUsageServiceImpl.java
  - lingollm/src/main/java/com/github/enerccio/lingollm/domain/service/dto/DailyUsage.java
  - lingollm/src/main/java/com/github/enerccio/lingollm/domain/repository/LearningUsageRepository.java
  - lingollm/src/main/java/com/github/enerccio/lingollm/domain/repository/impl/JpaLearningUsageRepository.java
---

# HTTP API

LingoLLM's calls for other programs (a phone app, scripts) are routes on the platform's HTTP API at **`/api/v1`**: JSON
over HTTP with `Authorization: Bearer <credential>`, a key from **Settings → API keys** or the token of a device signed
in with the device login. Keys, scopes, the device login, errors and the OpenAPI description
(`GET /api/v1/openapi.json`, which lists LingoLLM's calls too) are the platform's; see its
[HTTP API](https://enerccio.github.io/llm-vaadin-commons/api/) page. The UI never uses the API: it calls the services
directly.

A route is an `ApiRoute` bean in `services-config.xml`. The language profiles are one class, `LanguageApiRoute`, made
once per `Operation` (`<constructor-arg value="LIST" />`...), over `LanguageProfilesApi`, which does what the profile
settings and **New language** do in the UI; the notes the same way, `NotesApiRoute` over `NotesApi` (the Notes tab); reviews `StudyApiRoute` over `StudyApi` (the
Study tab) and lessons `LessonsApiRoute` over `LessonsApi` (the Lessons tab). The [iOS app](ios-app.md) uses these.

## Language profiles

| Call | Scope | |
|---|---|---|
| `GET /api/v1/language-templates` | READ | The languages a profile can be made for: `id` (`JAPANESE`, `GERMAN`, `CZECH`) and `name` (in the user's interface language). |
| `GET /api/v1/languages` | READ | The user's profiles. |
| `GET /api/v1/languages/{language}` | READ | One profile by its uuid; 404 for a profile the user does not have or deleted. |
| `POST /api/v1/languages` | WRITE | Makes a profile: `template` and `name` are required, the other writable fields may be given. 201 with the profile. |
| `PATCH /api/v1/languages/{language}` | WRITE | Changes the fields the body names; `null` clears one. The profile. |
| `DELETE /api/v1/languages/{language}` | WRITE | Deletes the profile with everything in it to the trash (`LanguageService.delete(profile, false)`) and forgets it as the last profile; `{"uuid": ..., "deleted": true}`. |

A profile:

```json
{
  "uuid": "6b1f...", "template": "JAPANESE", "name": "日本語", "note": null,
  "level": "B1", "levelDetails": null, "model": "a03c...",
  "models": {"chat": null, "lessons": null, "tests": "a03c...", "grading": null, "stories": null, "grammar": null},
  "studyRepeatFailed": null, "studyNewCards": 7, "kanaInput": true, "onyomiHiragana": false,
  "lastUsed": false, "created": "2026-12-02T16:28:36Z", "modified": "2026-12-02T16:28:36Z"
}
```

| Field | Writable | |
|---|---|---|
| `uuid`, `created`, `modified` | no | ISO instants. |
| `template` | on `POST` | A `Languages` constant; a `PATCH` may send it back unchanged, a different one is a 400. |
| `name` | yes | Required, not blank (trimmed). |
| `note`, `levelDetails` | yes | Free text (`Language.note`, `userGradeFineDetails`). |
| `level` | yes | A `CEFR` constant (`A1`...`C2`), `Language.userGrade`. |
| `model` | yes | The uuid of an AI the user can use (`AIService.findAllForUser`), `null` for the default model; another uuid is a 400. |
| `models` | yes | An object from a task (`ModelTask.getKey()`: `chat`, `lessons`, `tests`, `grading`, `stories`, `grammar`) to the uuid of an AI for it, `null` for the model of the profile (`Language.getTaskModel`). Read: every task. A `PATCH` sets only the tasks it names; `"models": null` clears all; an unknown task or uuid is a 400. |
| `studyRepeatFailed` | yes | `null` follows the user's setting. |
| `studyNewCards` | yes | `null` for the default, 0 for none; not negative. |
| `kanaInput` | yes | Japanese only (`true` is stored as `null`, on); `null` for the other languages, where a value is a 400. |
| `onyomiHiragana` | yes | Japanese only: the on'yomi shown in hiragana (`Language.onyomiHiragana`; `false` is stored as `null`, off); `null` for the other languages, where a value is a 400. |
| `lastUsed` | no | Whether it is the profile the UI opens at login (`UserSetting.lastLanguage`). |

A body that is not a JSON object, an unknown field or a wrong value is a 400 and changes nothing: every field is checked
before any is set. The read-only fields are accepted unchanged, so a client can send back the object it read. The
platform's route description has no schema for a JSON body (`ApiDocs.Body` is `NONE`, `COMMAND` or `JAR`), so the
fields are listed in the descriptions of the calls.

## Notes

The notes of the Notes tab (`UserNote`), always under their profile: a note of another profile (or user) is a 404 as
an unknown one.

| Call | Scope | |
|---|---|---|
| `GET /api/v1/languages/{language}/notes` | READ | The notes of the profile, the newest change first (`UserNoteService.findNewestFirst`); `?category=GRAMMAR` (or `WORDS`, `OTHER`) keeps one category. |
| `GET /api/v1/languages/{language}/notes/{note}` | READ | One note by its uuid. |
| `POST /api/v1/languages/{language}/notes` | WRITE | Writes a note in the profile: `title` is required. 201 with the note. |
| `PATCH /api/v1/languages/{language}/notes/{note}` | WRITE | Changes the fields the body names; `null` clears `text`. The note. |
| `DELETE /api/v1/languages/{language}/notes/{note}` | WRITE | To the trash; `{"uuid": ..., "deleted": true}`. |

A note:

```json
{
  "uuid": "91d2...", "title": "Dativ", "category": "GRAMMAR", "text": "mit, nach, aus...",
  "forLessonPlanner": true, "created": "2026-12-02T16:28:36Z", "modified": "2026-12-02T16:28:36Z"
}
```

| Field | Writable | |
|---|---|---|
| `uuid`, `created`, `modified` | no | Accepted unchanged in a body. |
| `title` | yes | Required, not blank (trimmed), at most 255 characters. |
| `category` | yes | A `NoteCategory` constant; `OTHER` when not given or `null`. |
| `text` | yes | Markdown, as the note dialog writes it; blank is `null`. |
| `forLessonPlanner` | yes | Whether the model gets the note when it writes a daily or extra lesson (`UserNoteService.findForLessonPlanner`); `false` by default. |

The checks are those of the profiles: every field first, so a wrong one changes nothing.

## Study

The SRS reviews of the Study tab, made for a client that studies **offline**: it fetches a whole session, grades the
cards itself and sends the grades later. `StudyApi` builds the sessions like `StudyComponent` does (`StudyCards`, which
both use, makes the cards of a deck or of *All due cards*; `StudyService.sessionCards` the order and the new cards).

| Call | Scope | |
|---|---|---|
| `GET /api/v1/languages/{language}/study` | READ | The batches: `newCards` (the profile's new cards a session) and `decks`, *All due cards* first (`deck` `null`), then every deck: `deck`, `name`, `cards`, `review` (the cards of a session of the set *review*), `learn` (of the set *learn*); `due` and `new` repeat them for older apps. |
| `GET /api/v1/languages/{language}/study/session?deck=&set=` | READ | A session of a deck (without `deck`: *All due cards*) and a set (`StudySet`: `learn` the cards never reviewed, `review` those reviewed before that are due; without `set` both, an unknown one is a 400): `deck`, `set`, `name`, `repeatFailed`, `kanaInput`, `kanaTable` (`RomajiKana.tableJson()`, Japanese with kana input only), `created` and `cards` in the order to study. |
| `POST /api/v1/languages/{language}/study/answers` | WRITE | Grades: `{"answers": [{"id", "card", "grade", "answered"}]}`, at most 500, in their order. Each result has `id` and `status`: `graded` (with `before` and `after`), `duplicate` or `unknown`. |
| `POST /api/v1/languages/{language}/study/undo` | WRITE | Takes a grade back: `{"card", "before"}` puts the card's level and schedule back as `before` was. 404 for an unknown card. |

A card has `id` (URL-safe Base64 of `C` + the uuid of a copied card or `K` + the deck card's key; stable while the card
exists), `type` (`WORD`, `GLYPH`, `GRAMMAR`), `script`, `direction`, `copy`, `item`, `kind`, `prompt`, `front` and
`back` (the lines `StudyDialog.front`/`back` show), `level` and `levelLabel`, `before` (`level`, `nextReview`,
`lastReviewed`: what an undo sends back), and for grammar `grammar`: `name`, `reading`, `meaning`, `clue`,
`explanation` and `sentences` for the typed review (`sentence`, `segments` with the `blank` ones, `answer`,
`translation` pieces, `hint`, `reading`, `cue`, `alternatives`, `nearMisses` with `answer` and `nudge`). The client
checks a typed answer itself (as `GrammarSentence.matches`/`nearMiss` do).

**Grades sent twice.** A client keeps an answer until the server took it, so a lost reply sends it again. The ids of
the last 300 graded answers are kept in the profile (`Language.syncedAnswers`, an extended attribute); an answer with
one of them is a `duplicate` and changes nothing. A grade is put on the card when it arrives: the next review counts from
then, not from `answered` (which only has to be an ISO instant). An `unknown` card (deleted since, or not due any more
in a deck) is skipped. Undo looks for the card in the due cards first, then among all stored words, glyphs and grammar
points, since a graded card is usually no longer due.

## Lessons

The lessons of the Lessons tab. Writing a lesson and judging the answers take the model a while, so they are **jobs**:
the call answers 202 with the job, which the client asks for until it is `done`, `failed` or `cancelled`. The jobs are
kept in memory (`LessonsApi`, an hour after they end), so a restart of the server forgets them; the lesson itself is
saved as in the UI.

| Call | Scope | |
|---|---|---|
| `GET /api/v1/languages/{language}/lessons` | READ | `today` (the uuid of today's lesson, or `null`), `nextKind` (the kind **Next lesson** would write), `mistakes` (how many items wait for a mistakes lesson) and `lessons`, the newest first. |
| `GET /api/v1/languages/{language}/lessons/{lesson}` | READ | One lesson, with its exercises and the last attempt. |
| `POST /api/v1/languages/{language}/lessons` | WRITE | Writes a lesson: `kind` (`NEXT`, `MISTAKES`, `PRACTICE`), `source` and `focus` (for practice), `model` (an AI's uuid; else the model of the task, else the only one). 202 with the job; 409 when there is nothing to learn or no model. |
| `PUT /api/v1/languages/{language}/lessons/{lesson}/answers` | WRITE | Records answers: `{"answers": [{"question", "answer", "dontKnow"}]}` into the open attempt (a finished attempt starts a new one). The lesson. |
| `POST /api/v1/languages/{language}/lessons/{lesson}/check` | WRITE | Records one answer (`{"question", "answer", "dontKnow"}`) into the open attempt and says at once what can be judged without the model: `question`, `verdict` (`CORRECT`, `PARTIAL`, `WRONG`; `null` for a written answer, which the model judges at the end), `correct` (the correct answer as text), `yours`, `otherOrders` (a word order that may be right too: the model decides). The guided topics of the phone answer with it. |
| `POST /api/v1/languages/{language}/lessons/{lesson}/finish` | WRITE | Finishes the attempt and judges it (202 with the job); the lesson is completed when the judging ends (`LessonService.complete`). 409 without an open attempt. |
| `GET /api/v1/languages/{language}/lesson-jobs/{job}` | READ | A job: `id`, `type` (`WRITE`, `JUDGE`; `TOPIC`, `REPORT` and `GRADE` of the topics and translations below), `state` (`working`, `done`, `failed`, `cancelled`), `done`, `total`, `lesson`, `subject` (the topic or translation of the job), `error`. |
| `DELETE /api/v1/languages/{language}/lesson-jobs/{job}` | WRITE | Stops a job; the job. |

A lesson has the fields of the list (`uuid`, `title`, `kind`, `kindLabel`, `day`, `finished`, `items`, `created`) and
`explanation` (Markdown), `itemList` (`type`, `role`, `script`, `name`, `reading`, `meaning`, `direction` and, after
judging, `outcome` with `correct`, `before`, `after`), `exercises` and `attempt` (`finished`, `judged`, `score`,
`maxScore`, `correct`, `partial`, `summary`). `exercises` has `groups` (`instructions`, `text`) and `questions`: `uuid`,
`group`, `kind` (`SINGLE`, `MULTIPLE`, `ORDER`, `WRITING`, or `UNSUPPORTED` for an exercise type the API does not know),
`instructions`, `passage`, `target`, `choices` (`index`, `text`, shuffled) or `segments` (shuffled), the recorded
`answer` and `dontKnow`, and after judging `result` (`verdict`, `feedback`, `correct`, `yours`, `gradedBy`: `SERVER` from the stored answer, `LLM` by the model). An answer is the text
the exercise type stores: the index of a choice, the indexes joined with commas, the pieces in order, or the text written.
The texts of an exercise are `{"text", "annotations": [{"type", "start", "end", "value"}]}` (furigana and the like, by
UTF-16 offsets), read from the stored test data; a kanji reading question leaves out the furigana of the kanji asked.

## Topics

The Topics tab, as the guided view of the phone goes through a topic (`TopicsApi`). A topic is a list of **steps**
(`ComplexTopicService.steps`): for each written lesson, per section a `PART` (its text) and, when it has questions,
`EXERCISES`; then `REVIEW` and `TRANSLATE` when the lesson has them; `WAITING` for a lesson not written yet; `DONE` at
the end. The client shows the step `step` and moves on with `advance`; it never goes back.

| Call | Scope | |
|---|---|---|
| `GET /api/v1/languages/{language}/topics` | READ | `maxLessons` and `topics`, unfinished first: `uuid`, `title`, `focus`, `lessons`, `lesson` (the index the learner is at), `finished`, `status` (`LESSON`, `WAITING`, `FAILED`, `FINISHED`), `progress` (0 to 1), `created`. |
| `GET /api/v1/languages/{language}/topics/{topic}` | READ | The topic (below). |
| `POST /api/v1/languages/{language}/topics` | WRITE | Plans a topic: `focus`, `lessons` (1 to `maxLessons`, 100; 3), `model`. 202 with a `TOPIC` job whose `subject` is the topic once planned; while a long plan is written in batches its `done` / `total` count the lessons planned, then the exercises of the first lesson; the job ends when the first lesson is written. |
| `POST /api/v1/languages/{language}/topics/{topic}/advance` | WRITE | `{"step": n}`, the step after the current one; a step already reached changes nothing (a reply lost and the call sent again), a step further on is a 400. The topic. |
| `GET /api/v1/languages/{language}/topics/{topic}/review` | READ | `?lesson=` (the index of the lesson; the current step's when not given): the due cards to review after it as a study session (as `study/session`), graded with `study/answers`. |
| `POST /api/v1/languages/{language}/topics/{topic}/write` | WRITE | Writes the next lesson now instead of overnight (`model` optional). 202 with a `TOPIC` job; 409 when no lesson is needed. |
| `POST /api/v1/languages/{language}/topics/{topic}/report` | WRITE | Writes the report of a finished topic, again if there is one (`model` optional). 202 with a `REPORT` job; 409 for a topic not finished. |

A topic has the fields of the list and `step`, `error` (why the next lesson could not be written), `overnight`, `steps`
(`kind`, `lesson`, `section`, `finishesLesson`: the last exercises of a lesson, whose `finish` judges and completes it,
and `progress` at the start of the step), `parts` (the plan: `title`, `goal` and, once written, `lesson` (uuid),
`lessonTitle`, `finished`, `score`, `maxScore`, `reviews`, `translation` (uuid) and `sections` with `title`, `text`
(Markdown) and `questions`, the uuids of the section's questions in the lesson) and `report` (`summary`, `strengths`,
`weaknesses`, `repeat`, `nextTopic`) once written. The exercises of a step are answered with the lesson's `check` and
judged with its `finish`.

## Translations

A translation exercise of the Translations tab (`TranslationsApi`); a topic's lesson names its sentences to translate.

| Call | Scope | |
|---|---|---|
| `GET /api/v1/languages/{language}/translations/{translation}` | READ | `uuid`, `topic`, `level`, `graded`, `score`, `maxScore`, `summary`, `created` and `sentences`: `sentence`, the learner's `answer` and, once graded, `verdict`, `correction`, `explanation` and `sample` (not before, so it gives nothing away). |
| `PUT /api/v1/languages/{language}/translations/{translation}/answers` | WRITE | `{"answers": ["...", null]}` in the order of the sentences (`null` or blank: not answered); 409 once the exercise is graded (its answers and grading stay). The exercise. |
| `POST /api/v1/languages/{language}/translations/{translation}/grade` | WRITE | Has the model grade them (`model` optional): 202 with a `GRADE` job. 409 while a sentence has no answer or once it is graded. |

## Usage

What the learner did, day by day, for a dashboard or a phone widget. `days` (query) is 1 to 366, 7 when not given;
the days are those of `StatisticsService.getClock()` (the server's zone), today last.

| Call | Scope | |
|---|---|---|
| `GET /api/v1/usage?days=7` | READ | All the profiles: `from`, `to`, `totals`, `profiles` (`uuid`, `template`, `name`, `loginStreak` (days in a row with a login or answers on WaniKani / Bunpro), `totals`) and `days`, every day with the sums of all profiles, its `day` and under `profiles` the profiles used that day (each with its `uuid` and its counts). |
| `GET /api/v1/languages/{language}/usage?days=7` | READ | One profile: `profile` (`uuid`, `template`, `name`), `from`, `to`, `loginStreak` (days in a row with a login or answers on WaniKani / Bunpro), `totals` and `days`. |

The counts of a day or a period:

| Field | From | |
|---|---|---|
| `logins`, `lessons` | `DailyStatistic` | Sessions that opened the profile; finished lessons. |
| `srsChanges` | `DailyStatistic` | `total`, `words`, `grammar` and `glyphs` by script (`KANJI`...): items whose SRS level changed. |
| `reviews` | `ReviewRecord` | `right`, `wrong`, `total` of the graded answers (Study tab, lessons, random tests, practice on WaniKani / Bunpro). |
| `reviewsBySource`, `reviewsByType` | `ReviewRecord` | The same by `ReviewSource` (`STUDY`, `LESSON`, `RANDOM_TEST`, and the practice on `WANIKANI` and `BUNPRO` their synchronizations saw) and by `DeckCardType` (`WORD`, `GLYPH`, `GRAMMAR`); the ones without answers are left out. |
| `learned` | `ReviewRecord` | `started` (answers that took an item from `NONE`: learned for the first time), `levelUps`, `levelDowns`, `burned`. |
| `tests` | `TestResult.creation` | Tests started (any kind). |
| `stories` | `Story.creation` | Stories written. |
| `chatMessages` | `FreeChatMessage` | Messages the learner wrote (role `USER`), free chats and the chats of lessons. |

`LearningUsageService.lastDays(profile, days)` builds the `DailyUsage` of every day (zeros for a day without anything);
`JpaLearningUsageRepository` reads only the columns it needs (the messages whole: the role is an extended attribute).
The review history starts when the records began, so older days count only the daily statistics.

Tests: `LanguageApiTest` (profiles, usage, notes) and `StudyLessonsApiTest` (a session graded once and taken back; a
lesson read, answered and finished) call `ApiDispatcher.handle` with keys made by `ApiKeyService.create` (no HTTP).
