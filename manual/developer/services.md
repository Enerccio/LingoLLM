---
label: Services
order: 940
covers:
  - lingollm/src/main/java/com/github/enerccio/lingollm/domain/service
---

# Services

The service layer holds LingoLLM's logic: everything the UI does to data goes through a service, and services are
the main API extensions use. This page describes how services and repositories are built, how transactions and the
current user work, and what each service is for. The base classes, the transaction annotations and most services are
the platform's (`com.github.enerccio.llm.commons`); LingoLLM adds the services of what is learned.

## Layers

```mermaid
flowchart LR
    UI["UI / extensions<br/>(@Configurable, @Autowired)"] --> S["Service interface<br/>domain/service"]
    S -.-> P["Spring CGLIB proxy<br/>transactions"]
    P --> I["Service implementation<br/>domain/service/impl"]
    I --> R["Repository<br/>domain/repository/impl/Jpa*"]
    R --> EM["EntityManager<br/>(shared, transaction-bound)"]
    I --> O["other services"]
```

- **Interfaces** live in `domain/service/`, implementations in `.../impl/`. Code
  always depends on the interface.
- **Beans** are declared in `META-INF/spring/services-config.xml`. Each entity service gets its repository injected
  through the `repository` property; everything else is `@Autowired` inside the implementation.
- **Repositories** (`domain/repository/impl/Jpa*Repository`) contain the JPQL and native SQL. They are called only by
  their service.

## The generic service hierarchy

Entity services extend a generic base that matches the entity's base class:

| Service base | For | Adds |
|---|---|---|
| `BaseService` / `BaseServiceImpl` | `BaseEntity` (`User`) | `find(id)`, `find(entity)` (reload), `find(uuid)` → id, `findAll()`, `findAllIds()`, `save`, `saveWithoutEvent`, `delete(entity, hard)`, `evict` |
| `OwnedService` / `OwnedServiceImpl` | `OwnedEntity` (`Resource`) | Owner-aware finders: `findAllForUser()`, `findAllIdsForUser()`, `findForUser(uuid)`, `findAll(user)`; `save` sets the owner of new entities to the current user. |
| `ExtendableService` / `ExtendableServiceImpl` | `ExtendableEntity` (most entities) | Nothing new - the repository serializes [extended attributes](domain-model.md#extendableentity---extended-attributes) on `save`. |
| `LanguageBoundService` / `LanguageBoundServiceImpl` | `LanguageBoundEntity` (`FreeChat`, `FreeChatMessage`) | `findAllForUser(language)`, `findAllIdsForUser(language)`; `save` gives a new object without a language the one of the session. |

The same three levels exist for repositories: `JpaBaseRepository` → `JpaOwnedRepository` →
`JpaExtendableRepository` (→ `JpaLanguageBoundRepository`). A repository only has to name its entity class (`getEntityClass()`) to get the generic
queries; it can override `hydrate(entity)` to post-process loaded entities.

Things to know about the generic methods:

- **`find(id)` doesn't check owner or `deleted`.** Use it for ids that come from the user's own data (a message's
  `parent`). For anything that comes from outside - a URL, an uploaded file, a backup - use
  `findForUser(uuid)`, which returns `null` for other users' and deleted entities.
- **`find(entity)` reloads.** Entities held by the UI are detached and may be stale; services usually start with
  `Language l = find(language)` before changing it.
- **`findAll*` skip deleted rows**, `find(id)` doesn't.
- **`save` returns the managed copy** (`merge`). Keep using the returned object.
- **`save` vs. `saveWithoutEvent`** - `save` serializes the extended attributes into `extendedContent`;
  `saveWithoutEvent` stores `extendedContent` as it is (used when it was copied from a backup). Both keep the `_fulltext` column
  in step with the `@Fulltextable` fields.
- **`delete(entity, false)`** soft deletes (and, in the services of entities that own other rows - language, chat, message, AI - the owned rows with it), **`delete(entity, true)`** removes the row. See
  [Soft delete](domain-model.md#baseentity---identity-and-soft-delete).

## Transactions

Transactions are declared with three meta-annotations of the platform (`domain.traits`) and applied by Spring's
`tx:annotation-driven` with **class-based (CGLIB) proxies** around each service bean (`proxy-target-class="true"`):

| Annotation | Meaning | Typical use |
|---|---|---|
| `@CommonTx` | `@Transactional("common")`, read/write | Methods that change data. |
| `@CommonTxReadOnly` | Read-only transaction | Finders, searches, reports. |
| `@NoTx` | `Propagation.NOT_SUPPORTED` - suspends any transaction | Methods that start background work or do I/O that must not run in a transaction: database backups (`VACUUM INTO`), file operations. |

The rules that follow from proxies:

- **Only calls through a bean reference are transactional.** A service calling its own method (`this.save(...)`)
  bypasses the proxy, so that method's annotation has no effect. When a service needs its own transactional method
  from a callback, it injects itself (`@Autowired private XService self`) and calls `self.save(...)` from the callback.
- **Transactions are short.** SQLite allows one writer at a time (see
  [SQLite limitations](database.md#sqlite-limitations)); a long write transaction blocks every other user's writes.
  Never call a model, wait for the UI or sleep inside a transaction. Code that streams from a model saves through the service for each
  change, so each save is its own transaction.
- **A transaction ends with the outermost annotated call.** Entities returned to the UI are detached. Lazy
  associations (`FreeChatMessage.parent`, `.parentChat`, `LanguageBoundEntity.language`) can't be navigated after
  that - reload them through the service (`find(...)`).
- Methods without an annotation run in the caller's transaction, or without one.

## The current user

Services are singletons, but the user differs per browser session. The session-scoped bean `user`
(`domain.security.model.User` behind a scoped proxy, defined in `container-config.xml`) is injected into services as

```java
@Autowired
protected User currentUser;
```

Each call on `currentUser` is resolved against the HTTP session of the current thread. It holds a copy of the
logged-in user's `id`, `login` and `fullName` - load the entity (`userService.find(currentUser.getId())`) for
anything else, such as `isAdmin()`.

Services that depend on the current user:

- `OwnedServiceImpl` - `findAllForUser`, `findForUser`, and the owner of new entities,
- `SettingService.getOrCreate(UserSetting.class)` - the user's settings,
- `LanguageBoundServiceImpl` - `findAllForUser(language)`, and the language of new objects (from the session's
  `language` bean, below),
- administrator checks: the platform's `AdminGuard.requireAdmin()`.

**The current language profile** is injected the same way: `@Autowired protected Language currentLanguage;` (the
session-scoped bean `language`, a reference with `getId()` null until `LanguagePart` selects a profile).
`LanguageBoundServiceImpl.save` sets the language of a new object that has none to `languageService.find(currentLanguage.getId())`,
as `OwnedServiceImpl.save` sets the owner. An object that already has a language, or is saved again, is left alone.

**On background threads** there is no request, so resolving `currentUser` fails with *No thread-bound request
found*. Capture the request attributes on the UI thread and enter them on the worker:

```java
RequestAttributes attributes = ThreadCopyRequestAttributes.create();             // on the UI thread

executor.submit(() -> {
    try (InRequestScope _ = new InRequestScope(attributes)) {                    // on the worker
        languageService.findAllForUser();                                         // current user resolves
    }
});
```

Code that streams from a model on a worker thread does this. Scheduled jobs (database backups) run
without any user and only use installation-wide data (`getOrCreateApp`).

## Services by area

### The platform's services

Users and logins (`UserService`, login throttling, saved logins), permissions (`PermissionService`), inference providers
(`AIService`), their limits and usage (`AILimitService`, `UsageService`), inference (`InferenceServices`,
`InferenceService`, function calls), prompt templates (`TemplateService`), settings (`SettingService`), resources
(`ResourceService`), database backups (`DatabaseBackupService`), cleanup and trash (`CleanupService`, `TrashService`
with `TrashPolicy` beans) and extensions (`OsgiService`, `ExtensionService`) are the platform's. Their rules (which are
administrator-only, what they check) are in the platform's
[Entities and services](https://enerccio.github.io/llm-vaadin-commons/entities-and-services/),
[Models and inference](https://enerccio.github.io/llm-vaadin-commons/models/) and
[Security](https://enerccio.github.io/llm-vaadin-commons/security/) pages and the Javadoc.

### LingoLLM's services

| Service | Responsible for |
|---|---|
| `LanguageService` | Language profiles of the current user. Deleting one deletes its chats, messages, tests, glyphs, words, decks, grammar and statistics. The prompt getters (`getFreeChatPrompt`...) take the profile's own text (`Language.defaults`), else the user's for the language (`UserSetting.getLanguagePrompts(Languages)`, the owner's settings), else the built-in one (`Languages.defaults`). |
| `FreeChatService`, `FreeChatMessageService` | Chats and their messages (`findByChat`: the messages of a chat, oldest first). `FreeChatService`: `findFreeNewestFirst(language)` (without the chats of lessons: no `Lesson.chat` points to them), `findMessages(chat)`, `createFreeChat(language, topic, defaultWords)` (`prompt` = the topic, `rootPrompt` from `writeRootPrompt`), `rename(chat, title)` (`FreeChat.title`, blank for none; the topic and the system message stay), and `reply(chat, ai, text, images, ChatCallback)` (`@NoTx`; `reply(chat, ai, text, callback)` without images) for every chat: saves the learner's text and images (`onSent`; the images as `attachments`, each resource linked to the message with `ResourceService.link`; a message may be only images) as a `USER` message after the last one; in the request a learner's message carries its images as `LLMAttachment`s of kind `IMAGE` when `AI.isMultimodal()` (the platform places them by `AI.getImagePlacement()`), else the note `IMAGES_NOT_SEEN` is added to its text, and an image whose resource is gone is left out; streams the answer (`rootPrompt` as the system message, the fixed user message `LanguageDefaults.CHAT_START`, then the conversation; `onChunk`) and saves it as an `ASSISTANT` message (`onReply`); with no text the model begins an empty chat or answers the learner's last message (after a failed answer), and when the model had the last word it throws `IllegalStateException`. `writeRootPrompt(language, topic, defaultWords)` renders `LanguageService.getFreeChatPrompt` (`LanguageDefaults.freeChatPrompt`) with the level, `impressions` (`Language.userGradeFineDetails`), `topic`, `knownWords` and `practiseItems` (the due reviews; both from `LessonItemService.pick` with 0 / 0 / 10 / 30);  |
| `LanguageDefinitionService` | One per learnable language (`japaneseLanguageDefinitionService`, `germanLanguageDefinitionService`): the language string schema, `createTest` / `createGaugeTest` (the model writes a test in one request, see [Domain model](domain-model.md)); `createTest` with a `TestType` and `instructions` (text added to the prompt as `{{instructions}}`, for a test as a whole: the lessons use it). Built on `BaseLanguageDefinitionService`. |
| `TestService`, `TestQuestionGroupService`, `TestQuestionService`, `TestResultService`, `TestQuestionResultService` | Tests, their questions, attempts and answers. `TestResultService.findUnfinished` / `findLatestFinished(language, type)`: the newest attempt of a type that is not finished / is. |
| `TestHistoryService` | `findAttempts(language)`: every attempt of the current user in the profile at a test that is not deleted, newest first, as `TestAttempt(result, test, questions, correct, partial)` (`judged()` when it has a score; the numbers are those the judging kept on the `TestResult`, counted from the answers when it has none); the tab Tests. |
| `GradeTestService` | `evaluate(result, definition)` reads the level from a judged grade test (null when it is not judged): the points by CEFR level, the highest level passed with every level below it passed (60 % of a level's points, `levelOf`) and the impressions of the model; `apply(language, result, definition)` also keeps the level on the `TestResult` (`level`), saves it as `Language.userGrade` and the impressions as `userGradeFineDetails` (in place of empty ones or those of an earlier grade test, else below what the learner wrote). The definition gives the levels of grade tests saved before the questions kept them. |
| `GlyphService` | The glyphs (kana, kanji) of a profile: only the ones that differ from the static data of the language are stored. `withStored(language, script, defaults)` puts the stored glyphs in the place of their defaults, `burned(language, script)` names the burned ones, `saveAll` saves several in one transaction, `setSrsLevel(language, glyphs, level)` gives several glyphs a level in one transaction (a default is stored only when the level is not `NONE`; a stored glyph is loaded again and keeps its other changes), `reset` removes a stored glyph for good. |
| `WordService` | The words of a profile, as `GlyphService`: only those that differ from the static data are stored. `withStored(language, defaults)` puts the stored words (same name and reading) in the place of their defaults, `findByNames`, `findBySrsLevel`, `saveAll`, `setSrsLevel(language, words, level)`, `reset`. |
| `StatisticsService` | The daily statistics of a profile: `recordLogin`, `recordLesson`, `recordSrsChange` (called by `SrsServiceImpl.save`, the base of the glyph, word and grammar services, when a level changed), `recordOutsideReviews(language, answers per day)` (the answers on WaniKani or Bunpro that `ReviewRecordService.recordOutside` recorded, on their days), `lastDays(language, days)`, `streak(language)` (days in a row with a login or answers outside the app), `today()`, `getClock()` (bean property `clock`; the SRS reviews use it too). |
| `SrsService` | The common interface of `GlyphService`, `WordService` and `GrammarService` (base `SrsServiceImpl`): `findDue(language, by, limit[, direction])` (stored items whose `nextReview`, or `reverseNextReview` for `REVERSE`, is at or before `by`, the longest overdue first), `review(language, item, correct[, direction])` (`grade` with `NORMAL` / `FAIL`), `restore(language, item, direction, SrsState)` (puts a level and its schedule back), `grade(language, item, StudyGrade, direction)` (moves the level of that way by the grade, `StudyGrade.apply`: fail as a wrong answer, hard keeps it, normal one stage up, easy two and schedules its next review, see [Domain model](domain-model.md); a default is stored) and `startReviews(language, item, direction)` (an item not learned that way and not scheduled is due now). Without a direction: `FORWARD`. Every `grade` is recorded in the review history (`ReviewRecordService.record`): `grade(..., source)` names where the answer was given (`ReviewSource`), the other `grade` records `STUDY`, `review` records `LESSON`. |
| `StudyService` | The Study tab (`StudyServiceImpl`): `studyCards(cards, now[, StudyCardOrder, failures])` (of `SrsReview`s: the scheduled and due ones, then the ones with a level but no schedule, each in the `StudyCardOrder` — `INSERTION` as given, `RANDOM` shuffled, `MOST_NEEDED` from the lowest level up with the same level as given, shuffled or by `failures` descending (`MOST_FAILED`); the default is most needed / random, `setRandom` for the tests; then the new ones in the order given; no burned ones), `count(cards, now)` (`StudyCounts`: `review` the reviewed cards, `learn` those never reviewed) and `count(cards, now, newCards)` (what the sessions of both sets take), `isRepeatFailed(deck)` (`Deck.repeatFailed`, else `Language.studyRepeatFailed`, else `UserSetting.studyRepeatFailed`, else yes; `isRepeatFailedByDefault(language)` without the deck), `grade(language, card, StudyGrade)` (`SrsService.grade` of the item's service; a copy, `SrsReview.isCopy()`, is graded on its `DeckCard` with the same rule and the item is left alone; returns the `SrsReview` with the saved item or copy), `now()`; `sessionCards(cards, now, newCards)` / `sessionCards(language, cards, now, newCards, order[, StudySet])` (`studyCards` with at most `newCards` new ones: the first ones, then in the order too; for `MOST_FAILED` the wrong answers per item from `ReviewRecordService.countByItem`; a `StudySet` takes only its cards, `REVIEW` the reviewed ones and `LEARN` those never reviewed, `null` both), `findDue(language, now)` (the stored items due each way: words and glyphs both, grammar forward, at most `MAX_DUE` of each), `allCards(language, deckCards, now)` (those and the deck cards, each `DeckCard` key once, a copy by its own key beside its item: the batch *All due cards*), `newCardLimit(language)` (`Language.studyNewCards`, else `DEFAULT_NEW_CARDS` = 20). `undo(language, card, before)` (`SrsService.restore`, of a copy on its card). A session is a `StudySession` (`domain.service.dto`, not a bean): the queue, the first answer of a card graded, a failed card put back `MIN_GAP`-`MAX_GAP` (2-6) cards on while repeating is on, until it is answered with anything but fail; every answer is kept with the queue before it and the `SrsState` of the card, so `undo()` takes them back newest first. Its cards are slots: `replace(card, saved)` swaps a saved copy into its own card and a saved item into every card of the item (`replace(item, saved)`), also in the kept answers. An `SrsReview` is an item, a direction and an optional `copy` (`SrsReview.of(item, deckCard)`); `level()`, `due()` and `lastReviewed()` read the copy's progress or the item's, `SrsState.of(review)` takes them; `reviewed()` (`lastReviewed() != null`) is the flag that splits the sets: only a graded answer (`SrsService.grade`, a copy's grade) sets the time, an undo puts back the one before (`null` for a first answer), and a level set any other way (dialogs, mass changes, WaniKani and Bunpro) leaves it, so existing data needs no migration. |
| `DashboardService` | The numbers of the Today tab no other tab has (`DashboardServiceImpl`, read-only): `forecast(language, now, hours)` gives a `ReviewForecast(dueNow, dueNowReverse, perHour, nextReview)` over the words, glyphs and grammar each way, from `SrsService.findReviewTimes(language, until, direction)` (the review times up to `until`, overdue ones too) and `findNextReview(language, after, direction)`; `perHour[i]` counts the reviews in (now + i h, now + i+1 h]. |
| `LessonItemService` | `pick(language, defaultWords, LessonItemRequest)` chooses what a lesson is about, so the model only gets those items: new grammar points (`NONE`, easiest CEFR level first, then in the order added), new words (the defaults the caller gives, `LanguageUI.getDefaultWords()`, and stored words, not learned yet, easiest level first, within a level in an order stable per profile), reviews (`SrsReview`: an item and its direction; words, glyphs and grammar due by the end of today, words and glyphs each way by its own schedule, the longest overdue first) and known words (guru and above, not reviewed, a sample that changes every day). `LessonItemRequest.DAILY` is 2 / 5 / 10 / 30. `resolve(language, refs, defaultWords)` finds the items `LessonItemRef`s stand for (stored word, else default, else a new unsaved word; glyph; grammar point; `null` when gone). |
| `LessonService` | The lessons of a profile: `findToday(language)` (the daily lesson of today), `findNewestFirst`, `findTest(lesson)`, `complete(lesson, judged, defaultWords)` (reviews every item by the verdicts of its questions unless the lesson is practice, keeps the outcomes, finishes and counts the lesson; see [Domain model](domain-model.md)), `findMistakes(language, limit)`, `finish(lesson)` (finished, counted by `recordLesson` once), `nextKind`; deleting a lesson deletes its test. |
| `TestJudgingService` | `judge(language, result, ai, callback)` judges an attempt: the server what `TestQuestionHandler.judge` can, the rest (written answers) the model in one `infer` request with a schema (`{"verdicts": [{"verdict", "feedback"}]}`, exactly one per answer; prompt `LanguageService.getJudgeAnswersPrompt`, asked again with the problems up to 3 times); an unanswered or "I don't know" question is `WRONG`. Saves verdicts, `gradedBy`, feedback and the score only when all are judged. Without answers for the model the callback runs before `judge` returns; `needsModel(result)` tells whether an AI is needed. Meant for the grade test too. `judgeWithModel(language, result, ai, callback)` (*Grade with AI*) sends every answer to the model: a grade test with the grade test prompt, another with `LanguageService.getReviewAnswersPrompt` (`{"questions": [{"number", "verdict", "explanation"}], "summary"}`); a server verdict stands except a wrong word order the model accepts, the explanations become the feedback and the summary `TestResult.aiSummary` (cleared again by `judge`). |
| `LessonGenerationService` | `createLesson(language, ai, kind, focus, defaultWords, callback)` (the overload without `focus` passes null) (`@NoTx`, asynchronous like `createTest`): `LessonItemService.pick` with `DAILY` less `SUGGESTED_GRAMMAR` (1) and `SUGGESTED_WORDS` (2) new items (the vetted ones), then the explanation in one `infer` request with a schema (`{"title", "explanation", "newGrammar", "newWords"}`, all required; prompt `LanguageService.getCreateLessonPrompt` with `suggest`, `suggestGrammar` / `suggestWords` (what `DAILY` still lacks, at least 1 / 2), `knownGrammar` (the grammar points of the profile), `avoidedWords` (up to 300 words learned at all) `focus` (what the learner wants the lesson to be about, trimmed, empty for none) and `notes` (`UserNoteService.findForLessonPlanner`: a list of `category`, `title`, `text`); asked again with the problems up to 3 times). What the model chose is cut to the numbers asked, without blanks, duplicates, items of the lesson or what the learner has learned (grammar by pattern, any case; words by writing and reading); one the profile has unlearned (stored, or a default word) is taught as it is, a new one becomes a `Grammar` / `Word` stored with the lesson (`storeSuggestions`, before `LessonService.save`); a lesson left with no item at all is asked for again. The new items are ordered grammar, words, reviews; then the exercises with `LanguageDefinitionService.createTest(..., TestType.LESSON, requests, instructions, ...)`: a word order and a single choice per new grammar point, a single choice per new word, per review a single choice, word order or writing in turn (a Japanese kanji: `KanjiReadingHandler`; a reverse review: a single choice for a glyph, a writing for a word, never showing the writing); the notes of each request say what it practises, the instructions name the lesson and the known words. The `Lesson` is saved at the end with the item of every question; `LessonCallback` reports the progress of the exercises, the lesson, the failure or the cancel. `createPractice(source, ai, defaultWords, callback)` makes a `PRACTICE` lesson of the items of `source` (found with `LessonItemService.resolve`, missing ones left out) with its title and explanation, asking only for the exercises; `createMistakesLesson(language, ai, defaultWords, callback)` a `MISTAKES` lesson of `LessonService.findMistakes` (up to 10), whose prompt lists them as `mistakes` instead of `reviews`. Both throw `NothingToLearnException` when no item is left. |

| `GrammarService` | The grammar points of a profile (all stored): `findByName(language, name)` (trimmed), `isDuplicate(language, grammar)` (another one has its pattern). |
| `GrammarWritingService` | `write(grammar, ai, explanation, callback)` (`@NoTx`, asynchronous like `createLesson`): one `infer` request with a schema (`{"explanation", "clue", "sentences": [{"sentence", "target", "hint", "reading", "cue", "alternatives", "nearMisses": [{"answer", "nudge"}], "translation"}]}`, `explanation` only when asked, exactly `SENTENCES` (5) sentences; prompt `LanguageService.getWriteGrammarPrompt` with `language`, `level`, `levelDescription`, `name`, `reading`, `meaning`, `grammarLevel`, `withExplanation`, `count`, `existing` (its examples and sentences) and `problems`). A problem (`GrammarWritingServiceImpl.problem`, as `/sentences/2/target: ...`) is a target whose parts are not in its sentence in order, a translation without a `**bold**` part, a Japanese target with kanji without a kana reading, a sentence it has already, or a blank clue; asked again up to `MAX_ATTEMPTS` (3) times. The explanation replaces the old one, the clue replaces it when the explanation is written or there is none, the sentences are appended; saved, then `GrammarCallback.onWritten`. |
| `UserNoteService` | The notes of a profile: `findNewestFirst(language)` (by modification, newest first) and `findForLessonPlanner(language)` (those marked `forLessonPlanner`, oldest first). |
| `DeckService` | The decks of a profile; deleting one deletes its cards (soft or hard, like the deck). |
| `DeckCardService` | The cards of the decks: `findByDeck`, `countByDeck(language)`, `removeCards(deck, cards)` (hard deletes the cards that are on that deck), `addToDeck(deck, cards)` (appends, leaves out what the deck has; the language of the deck), `addItems(deck, items, directions)` (cards of words and glyphs one per direction, of grammar points one; a reverse card starts the reverse reviews of its item), `addItems(deck, items, directions, ownProgress)` (with `ownProgress` the cards are copies: `DeckCard.ownProgress`, new, no reviews of the items started), `deleteForDeck`. |
| `WaniKaniService` | `synchronize(language, apiKey[, progress])`: reads the kanji subjects and the kanji assignments of a WaniKani account (API v2, all pages; `@NoTx`, the HTTP requests take seconds) and stores the `SrsLevel` of every Jōyō kanji whose level changed, and WaniKani's order of all its kanji (`level`, then `lesson_position`) in the profile (`JapaneseSettings.setWaniKaniKanjiOrder`, one string, saved when it changed). Then the vocabulary: the assignments of `vocabulary` and `kana_vocabulary`, the subjects of those assignments only (`/subjects?ids=`, 500 ids per request), each made a `Word` (the JLPT word written as the characters and read as one of the readings, `JlptWords.findExact`; else a word of its own with WaniKani's readings and meanings, primary first, no CEFR level; a kana-only subject is read as written) and stored through `WordService` when its level or its place in WaniKani's order (`JapaneseWord.setWaniKani`, `wanikaniOrder(level, lessonPosition)`) changed (a not-started one that is not stored yet is skipped). `SyncResult` counts both. Practice outside the app: first the review statistics (`/review_statistics?subject_types=kanji,vocabulary,kana_vocabulary`; right = `meaning_correct` + `reading_correct`, wrong = the incorrect ones, the time `data_updated_at`); each glyph and word keeps its counts (`details.wanikaniReviews`, `[right, wrong]`, `OutsidePractice`) and is stored when they change; once the profile records practice (`JapaneseSettings.WANIKANI_PRACTICE_SINCE`, set by the first synchronization, which only keeps the counts) the difference to the kept counts becomes `OutsideReview`s, recorded after the items are stored (`ReviewRecordService.recordOutside`, `ReviewSource.WANIKANI`; `SyncResult.practice`). An item without kept counts counts from zero only when it was not learned before (new on WaniKani), a count that went down records nothing. `WaniKaniException` says whether the key was refused. The optional `SyncProgress` is told every `SyncStep` (review statistics, kanji subjects, kanji assignments, storing the kanji, vocabulary assignments, vocabulary subjects, storing the words) with the objects read so far, before the first page and after every page. The base URL is the bean property `apiUrl` (tests point it to a fake server). |
| `BunproService` | `synchronize(language, apiKey[, progress])` (`@NoTx`): Bunpro has no public API, so it reads the API of Bunpro's website, `https://api.bunpro.jp/api/frontend/user_stats/srs_level_details?level=<stage>&reviewable_type=<GrammarPoint\|Vocab>&page=N&dangerously_authenticate_using_api_token=true` with `Authorization: Token token="<key>"`, for the stages beginner, adept, seasoned, expert and master, all pages (`pagy.pages`, 200 reviews a page). Each review (`reviews.data[].attributes`: `streak`, `reviewable_id`) comes with its item in `reviews.included` (`title`, `furigana` with the readings in full-width brackets after the kanji, `meaning`, `level` `JLPTn`/`Nn` or something else). `level(streak)` maps the streak 0-12 to an `SrsLevel` by stage (beginner apprentice 1-3, adept apprentice 4 / guru, seasoned master, expert enlightened, 12 burned). Grammar: matched by `details.bunproId`, else by the pattern, else made (pattern, reading when the furigana read kanji, meaning, JLPT level as CEFR); a match gets the level and only what it lacks; of two reviews with one title the higher streak wins. Vocabulary: as WaniKani's (`JlptWords.findExact`, else a word of its own with the reading and meanings split at commas outside brackets), stored when the level changed. Practice outside the app as WaniKani's, from the streak (`details.bunproStreak`, `JapaneseSettings.BUNPRO_PRACTICE_SINCE`, `ReviewSource.BUNPRO`, at the time of the synchronization): every step up a right answer, a step down one wrong answer. An answer 429 is waited out (`Retry-After`, else `retryDelay` doubled, at most a minute) and asked again up to 6 times; 401/403 is `BunproException.isUnauthorized`. `SyncProgress` gets every `SyncStep` (grammar read, grammar stored, vocabulary read, words stored) before the first page and after every page. The bean properties `apiUrl` and `retryDelay` are for tests. |
| `OutsideSyncService` | `synchronizeAll()`: every Japanese profile of every user (`LanguageService.findAllOfEveryUser(Languages.JAPANESE)`, owners not deleted) with a stored WaniKani or Bunpro key is synchronized with that service, one after another, by `synchronize(profile)`: on the calling thread, in a request context of its own (a `DetachedRequestAttributes` with the owner as `user` and the profile as the session's `language`), so the services see the owner as the current user. A failure (a refused key, the service down, an unreadable key) is logged and counted in `Round(waniKani, bunpro, failed)`; the others go on. `OutsideSyncScheduler` (bean in the Spring profile `!test`, so not in the tests) runs `synchronizeAll` two minutes after the start (`initialDelay`) and then an hour (`interval`) after each round ends. A synchronization of one profile with one service waits for the one that runs (`OutsidePractice.lock`), so a click on *Synchronize* during a background round waits for it. |
| `ReviewRecordService` | The review history (`ReviewRecord`): `record(language, item, copy, direction, grade, before, after, source)` (called by `SrsServiceImpl.grade` and, for a deck copy, by `StudyServiceImpl.grade`; the time from the statistics clock), `removeLast(language, item, copy, direction)` (deletes the newest record for good, called by `StudyServiceImpl.undo`; a copy is matched by its card), `findForItem(language, item)` (newest first, copies too), `countByItem(language, type)` (`ReviewCounts(right, wrong)` per item id, one `GROUP BY` query) `count(language, from, to[, outside])` (the days in the clock's zone; the answers given in the app, or with `outside` those of WaniKani and Bunpro, `ReviewSource.isOutside`), `recordOutside(language, source, reviews)` (a record per answer of each `OutsideReview`, forward, grade normal or fail, ending with the answer that moved the level, which alone carries `levelBefore` → `levelAfter`; the time of the review or now) and `findWrong(language, days, limit)` (the wrong answers of the last days, newest first; the mistakes of `PracticeTestService`). |
| `LearningUsageService` | `lastDays(language, days)` (1 to `MAX_DAYS`, 366): a `DailyUsage` per day up to today, oldest first, from the daily statistics, the review history (by source and kind, items started, levelled up or down, burned), the `TestResult`s and `Story`s made and the learner's chat messages (`JpaLearningUsageRepository`, one query each). Not language-bound itself (no entity); used by the usage calls of the HTTP API. |
| `StoryService` | The stories of the Fiction tab: `findNewestFirst(language)`, `findTest(story)`; deleting a story deletes its test (soft or hard, like the story). |
| `StoryWritingService` | `write(language, ai, plot, level, callback)` (`@NoTx`, asynchronous like `GrammarWritingService`): one `infer` with the schema `{"title", "story", "translation"}` and the prompt `LanguageService.getWriteStoryPrompt` (`language`, `level`, `levelDescription`, `plot`, `words` = `StoryWritingService.words(level)`, `problems`); a blank field is a problem, asked again up to `MAX_ATTEMPTS` (3). The story is saved (`onStoryWritten`), then the questions: `LanguageDefinitionService.createTest` with `TestType.STORY`, section `story`, `QUESTIONS` (5) requests at the story's level (single choice, the last one written) and instructions that carry the title and the text, so every question is answered from the story; the test is linked as `Story.test` (`onStory`). A failure of the questions leaves the story without one; `writeQuestions(story, ai, callback)` writes them again (an old test is deleted softly). |
| `TranslationService` | The exercises of the Translations tab: `findNewestFirst(language)`; `saveAnswers(translation, answers)` keeps the answers by the order of the sentences (blank is not answered); a changed answer loses its grading and the exercise its summary. Soft-deleted with the profile. |
| `TranslationExerciseService` | `write(language, ai, topic, level, count, callback)` (also with `practise`, what the sentences should use, the prompt's `practise`; a topic's lesson passes its new items) and `grade(translation, ai, callback)` (`@NoTx`, asynchronous, `onDone`): one `infer` each with a schema, asked again with the `problems` up to `MAX_ATTEMPTS` (3). Writing: `{"sentences": [{"sentence", "translation"}]}` with `LanguageService.getWriteTranslationsPrompt` (`language`, `level`, `levelDescription`, `topic`, `count`, `problems`); fewer than `count` sentences or a blank one is a problem, more are cut. Grading (every sentence answered, else `IllegalStateException`): `{"verdicts": [{"verdict", "correction", "explanation"}], "summary"}` with `getGradeTranslationsPrompt` (`language`, `level`, `levelDescription`, `topic`, `sentenceCount`, `sentences` with `number`, `sentence`, `sample`, `answer`, `problems`); the number of verdicts must match; a correct translation keeps no correction. Answers changed during the grading fail it. `help(translation, sentence, part, ai, callback)`: the learner's selected `part` of a sentence (at most `MAX_HELP_PART` characters, spaces normalized; refused for a graded exercise) with the schema `{"translation", "note"}` and `getHelpTranslationPrompt` (`language`, `level`, `levelDescription`, `topic`, `sentence`, `sample`, `part`, `problems`); the answer is added to the sentence's `helps` (a help for the same part, any case, replaces the old one) and saved, `onDone` gets the saved exercise. `ask(translation, sentence, history, question, ai, callback)` (`@NoTx`, nothing saved): one streamed request, the system message is `getAskTranslationPrompt` (`language`, `level`, `levelDescription`, `topic`, `sentence`, `sample`, `answer`, and once graded `verdict`, `correction`, `explanation`, plus the `helps`), then the `Turn`s of the chat and the question; `AskCallback` gets `onChunk`, `onReply` (the whole answer), `onError`, `onCancel`. In a Japanese profile the texts the model wrote keep their readings in brackets (stored as written); the model is shown them without (`Furigana.withoutReadings`) in the `sample` of the help and grading prompts and in the `helps`. The grading prompt gets the `helps` (`part`, `translation`) of every sentence, so the model knows what the learner did not know. |
| `ComplexTopicService` | The topics of a profile (`ComplexTopicServiceImpl`): `findNewestFirst(language)` (unfinished first), `findLessons(topic)` (in the order of the plan, null for a part not written), `findUnfinishedOfEveryUser()`, `reviewCards(lesson, now)` (the due cards of other items for the review after a lesson), `advance(topic, step)`, `delete` (with the lessons and their translations); the static `steps(topic, lessons)`, `finishesLesson(steps, index)` (the last exercises of a lesson), `sectionsOf(lesson)` and `questionsOf(lesson, section)` (the ordinals of the questions about the section's items). See [Domain model](domain-model.md). |
| `TopicGenerationService` | Writes topics (`TopicGenerationServiceImpl`, `@NoTx`, asynchronous like `createLesson`). `create(language, ai, focus, lessons, defaultWords, callback)`: the plan in one `infer` request with a schema (`{"title", "lessons": [{"title", "goal"}]}`, exactly `lessons` (1 to `MAX_LESSONS`, 5) items; prompt `LanguageService.getPlanTopicPrompt` with `focus`, `count`, `knownGrammar`, `topics` (the titles of the profile's topics) and `notes`; asked again with the problems up to `MAX_ATTEMPTS` (3) times), the topic saved (`TopicCallback.onPlanned`), then its first lesson. `writeNext(topic, ai, defaultWords, callback)` writes the first part without a lesson. A lesson is `LessonGenerationService.createLesson(..., LessonKind.TOPIC, focus, ...)` with the focus `lessonFocus(topic, part)` (the course, the part's title and goal, the titles of the parts before), then split: the explanation in blocks (`blocks`: paragraphs, a heading starts one, a fenced code block is never cut); with fewer than 4 blocks it stays one section, else one request (prompt `getSplitLessonPrompt` with `paragraphs` and `items`, both numbered; schema `{"sections": [{"title", "start", "items"}]}`, `MIN_SECTIONS` (2) to `MAX_SECTIONS` (3)): the first section starts at block 0, every next later, every item in one section at most (an item no section names goes to the last); asked again up to 3 times, then (or when the request fails) the lesson stays one section. Then the sentences to translate: `TranslationExerciseService.write` with the topic `"<topic>: <lesson>"` (the exercise's title), `practise` the new items of the lesson (the prompt's `practise`: every sentence should need some of them), the profile's level and `sentencesOf(profile)` sentences (`Language.topicSentences`, `DEFAULT_SENTENCES` 2, at most `MAX_SENTENCES` 5; none for 0; a failure leaves the lesson without them). The lesson is saved with `topic`, `topicPart`, `sections`, `topicReviews` (`reviewsOf(profile)`: `topicReviewCards`, `DEFAULT_REVIEW_CARDS` 5, at most `MAX_REVIEW_CARDS` 20) and `topicTranslation`, the topic's `error` cleared (`TopicCallback.onTopic`); a failure is kept as the topic's `error`. `prepareAll(now)` (the overnight preparation, `TopicPreparationScheduler` every hour outside the Spring profile `test`) runs `prepare(topic, now)` on every unfinished topic of every user: when the profile writes overnight (`Language.topicsOvernight`, null is on) and it is its hour (`topicHour`, `DEFAULT_HOUR` 3) or up to 3 hours after, the topic was not tried today (`prepared`) and `needsLesson` (a part is not written and every lesson written is finished), it writes the next lesson as the owner (`ProfileRequestAttributes`) with the model `ModelChooser.choose(ModelTask.LESSONS)` and waits for it (at most `PREPARE_TIMEOUT_MINUTES`, 30), then sends `topic.ready`. |
| `TopicReportService` | The report of a finished topic (`TopicReportServiceImpl`, `@NoTx`, asynchronous): `report(topic, ai, callback)` asks the model once (prompt `LanguageService.getReportTopicPrompt` with `title`, `focus`, `lessons` (each written lesson: `number`, `title`, `goal`, `score` / `maxScore` of its newest judged attempt, `known` and `mistakes` from its `outcomes` (item and meaning), `translation` when it is graded: `score`, `maxScore`, `summary`, `wrong`: `sentence`, `answer`, `correction`) and `topics` (the other topics); schema `{"summary", "strengths", "weaknesses", "repeat", "nextTopic"}`), asked again with the problems (a blank `summary` or `nextTopic`) up to `MAX_ATTEMPTS` (3) times; the lists lose blanks and repeats and are cut to `MAX_POINTS` (5) and `MAX_REPEAT` (10). The report is kept as `ComplexTopic.report` and `TopicCallback.onTopic` gets the topic; a failure keeps the report before. |
| `PracticeTestService` | The test of **Take new test** in the tab Tests. `pick(language)` (`@CommonTxReadOnly`): the items the learner has practised (a word or glyph each direction whose level is not `NONE`, grammar points), at most `QUESTIONS` (10) `SrsReview`s: first the recent mistakes (`ReviewRecordService.findWrong(language, MISTAKE_DAYS, ...)`, at most `MISTAKES` (4), the newest first, each item and direction once), then grammar points, words and glyphs in turn, each kind in a weighted random order (`weightedOrder`: key `u^(1/w)`, `w = 1/(1 + stage)`, so lower SRS levels come earlier). `create(language, ai, name, callback)` (`@NoTx`): `NothingToLearnException` when nothing is picked, else the questions a lesson reviews the items with (`LessonGenerationServiceImpl.exercises`, role `REVIEW`, section `practice`) and `LanguageDefinitionService.createTest` with `TestType.REGULAR` and instructions that name the learner's level and up to `KNOWN_WORDS` (30) words at guru level or above. No SRS level moves. |
| `TestQuestionFactoryRegistry`, `TestQuestionGroupFactoryRegistry` | The question and group factories by class name; extensions register theirs. |
| `LessonChatService` | `chatFor(lesson)`: the chat of the lesson, made the first time (a `FreeChat` whose `prompt` is the lesson title and `rootPrompt` is `LanguageService.getLessonChatPrompt` rendered with the level, `lessonTitle`, `lessonItems` and the `mistakes` of the outcomes; linked as `Lesson.chat`). The conversation goes through `FreeChatService.reply`. |
| `ChatTrashPolicy` | Not a service: the platform's `TrashPolicy` for free chat messages (see [Trash](domain-model.md#the-platforms-entities)). |

### Inference from LingoLLM

`BaseLanguageDefinitionService` renders the prompts of `LanguageDefaults` with `TemplateService.processTemplate` and a
`PromptData` (a `TemplateData` over a map of values). The platform's template macros win over map keys of the same
name, so a template reads a value that clashes with a macro (`description`) as `{{this.description}}`. The requests
use `InferenceService.stream(payload, null, schema, null, callback)`: the stream is pulled, so the callback calls
`controller.continueInference()` after each chunk, collects the text and checks it against the schema at the end
(problems are reported with their JSON Pointer, `/questions/0/type: ...`, and sent back to the model).

### Callbacks and threads

Callbacks run on worker threads: UI code in them must use `ui.access(...)`, and service calls need the request scope
shown [above](#the-current-user).

## Writing a new service

1. Interface in `domain/service/`; for an entity extend `ExtendableService<Entity, EntityRepository>`.
2. Implementation in `domain/service/impl/` extending `ExtendableServiceImpl<...>`; repository extending
   `JpaExtendableRepository<Entity>` with `getEntityClass()`.
3. Beans in `services-config.xml`:

   ```xml
   <bean id="notebookRepository" class="com.github.enerccio.lingollm.domain.repository.impl.JpaNotebookRepository">
       <property name="entityManager" ref="em"/>
   </bean>

   <bean class="com.github.enerccio.lingollm.domain.service.impl.NotebookServiceImpl">
       <property name="repository" ref="notebookRepository" />
   </bean>
   ```

4. Annotate every public method: `@CommonTx`, `@CommonTxReadOnly` or `@NoTx`.
5. Use `currentUser` for ownership, `findForUser(uuid)` for anything coming from outside, and call
   `AdminGuard.requireAdmin()` for administrator operations - hiding a button in the UI is not a permission check.
6. Keep the class non-final with public methods (CGLIB proxies subclass it).
7. Test it on top of `LingoLLMTestBase` (see [Testing](testing.md)).

Extensions can't add beans to the application context. They keep their logic in their own classes annotated
`@Configurable` (plugins are compiled with the AspectJ compiler too), which get the application's services
`@Autowired`. Transactions then come from the application services they
call. See
[Plugin development](plugins/index.md).
