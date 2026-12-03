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
settings and **New language** do in the UI; the notes the same way, `NotesApiRoute` over `NotesApi` (the Notes tab).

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

## Usage

What the learner did, day by day, for a dashboard or a phone widget. `days` (query) is 1 to 366, 7 when not given;
the days are those of `StatisticsService.getClock()` (the server's zone), today last.

| Call | Scope | |
|---|---|---|
| `GET /api/v1/usage?days=7` | READ | All the profiles: `from`, `to`, `totals`, `profiles` (`uuid`, `template`, `name`, `loginStreak`, `totals`) and `days`, every day with the sums of all profiles, its `day` and under `profiles` the profiles used that day (each with its `uuid` and its counts). |
| `GET /api/v1/languages/{language}/usage?days=7` | READ | One profile: `profile` (`uuid`, `template`, `name`), `from`, `to`, `loginStreak`, `totals` and `days`. |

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

Tests: `LanguageApiTest` (profiles, usage, notes) calls `ApiDispatcher.handle` with keys made by `ApiKeyService.create` (no HTTP).
