---
label: Domain model
order: 960
covers:
  - lingollm/src/main/java/com/github/enerccio/lingollm/domain/model
  - lingollm/src/main/java/com/github/enerccio/lingollm/domain/service/impl/ChatTrashPolicy.java
  - lingollm/src/main/java/com/github/enerccio/lingollm/domain/service/impl/LanguageBoundServiceImpl.java
---

# Domain model

The entities LingoLLM stores, how they relate, and the rules every entity follows: identity, ownership, soft
delete, extended attributes and cleanup. LingoLLM's entities are in `domain/model/` and `domain/model/impl/`; the base
classes and the platform's entities (`User`, `AI`, `Setting`...) are in the platform (`com.github.enerccio.llm.commons`). How the tables are created and changed is in [Database & migrations](database.md).

## Names in code and UI

Some entities have a name in the UI that differs from the class. The UI and this manual use the names on the right:

| Class | Table | In the UI |
|---|---|---|
| `Language` | `languages` | Language profile |
| `Languages` (enum) | - | Language (the template of a profile) |
| `FreeChat`, `FreeChatMessage` | `free_chats`, `free_chat_messages` | Free chat, message |
| `Glyph` | `glyphs` | A character (kana, kanji) in the Writing tab |
| `Word` | `words` | A word of the vocabulary (on the cards of decks) |
| `Deck`, `DeckCard` | `decks`, `deck_cards` | Deck, a card of a deck (Decks tab) |
| `Grammar` | `grammar_points` | Grammar point (Grammar tab) |
| `UserNote` | `user_notes` | A note of the learner (Notes tab) |
| `DailyStatistic` | `daily_statistics` | A day of the Statistics tab |
| `ReviewRecord` | `review_records` | One graded answer of the review history |
| `Story` | `stories` | A story of the Fiction tab (its questions are a `Test` of the type `STORY`) |
| `Translation` | `translations` | A translation exercise of the Translations tab |
| `Test`, `TestQuestionGroup`, `TestQuestion`, `TestResult`, `TestQuestionResult` | `tests`, `test_question_groups`, `test_questions`, `test_results`, `test_question_results` | Test, its groups of questions, the questions, an attempt at it, the answers of an attempt |
| `AI`, `OpenAICompatible` (platform) | `ais`, `ais_openaicompat` | Inference provider |
| `Usage` | `usages` | Tokens sent / generated column of the Inference Providers tab |
| `Setting`, `AppSettings`, `UserSetting` | `settings` | Settings page, admin settings |
| `User` | `users` | User |
| `Resource` | `resources` | Resources tab, attachments of a message |

The language of the interface is **not** an entity: it is `loc.Language`, a record with a code.

## Overview

```mermaid
erDiagram
    User ||--o{ Language : owns
    User ||--o{ AI : owns
    AI ||--o{ Usage : "used by users"
    User ||--o{ Usage : owns
    User ||--o| UserSetting : has

    Language ||--o{ FreeChat : "language"
    Language ||--o{ FreeChatMessage : "language"
    FreeChat ||--o{ FreeChatMessage : "parentChat"
    FreeChatMessage |o--o{ FreeChatMessage : "parent / children"
    FreeChatMessage }o..o{ Resource : "attachments (uuid in JSON)"
    Language ||--o{ Test : "language"
    Language ||--o{ Glyph : "language"
    Language ||--o{ Word : "language"
    Language ||--o{ Deck : "language"
    Deck ||--o{ DeckCard : "parentDeck"
    Language ||--o{ Grammar : "language"
    Language ||--o{ UserNote : "language"
    Language ||--o{ DailyStatistic : "language"
    DeckCard }o..o| Word : "name + reading"
    DeckCard }o..o| Glyph : "script + name"
    DeckCard }o..o| Grammar : "name"
    Test ||--o{ TestQuestionGroup : "parentTest"
    Test ||--o{ TestQuestion : "parentTest"
    TestQuestionGroup ||--o{ TestQuestion : "questionGroup"
    Test ||--o{ TestResult : "test"
    TestResult ||--o{ TestQuestionResult : "testResult"
    TestQuestion ||--o{ TestQuestionResult : "question"
    UserSetting }o..o| Language : "lastLanguage (id)"
    UserSetting }o..o| AI : "defaultModel (id)"
```

Every entity except `User` has an owner, so each user has a separate set of language profiles, providers and
settings. The relationships between them never cross users. The dotted lines are not foreign keys: a message keeps the
uuids of its attachments in its extended content, and `UserSetting` keeps ids of the last profile and the default model
(weak cleanup references).

## Base classes

```mermaid
classDiagram
    class BaseEntity {
        Long id
        String uuid
        boolean deleted
        Date creation
        Date modification
    }
    class OwnedEntity {
        User owner
    }
    class ExtendableEntity {
        byte[] extendedContent
        String _fulltext
        JsonObject attributes
    }
    class LanguageBoundEntity {
        Language language
    }
    BaseEntity <|-- User
    BaseEntity <|-- OwnedEntity
    OwnedEntity <|-- Resource
    OwnedEntity <|-- ExtendableEntity
    OwnedEntity <|-- Usage
    ExtendableEntity <|-- Language
    ExtendableEntity <|-- LanguageBoundEntity
    ExtendableEntity <|-- AI
    ExtendableEntity <|-- Setting
    LanguageBoundEntity <|-- FreeChat
    LanguageBoundEntity <|-- FreeChatMessage
    LanguageBoundEntity <|-- Test
    LanguageBoundEntity <|-- TestQuestionGroup
    LanguageBoundEntity <|-- TestQuestion
    LanguageBoundEntity <|-- TestResult
    LanguageBoundEntity <|-- TestQuestionResult
    LanguageBoundEntity <|-- SrsEntity
    SrsEntity <|-- ReversibleSrsEntity
    ReversibleSrsEntity <|-- Glyph
    ReversibleSrsEntity <|-- Word
    SrsEntity <|-- Grammar
    LanguageBoundEntity <|-- DailyStatistic
    LanguageBoundEntity <|-- Deck
    LanguageBoundEntity <|-- DeckCard
    LanguageBoundEntity <|-- UserNote
    AI <|-- OpenAICompatible
    Setting <|-- AppSettings
    Setting <|-- UserSetting
```

### `BaseEntity` - identity and soft delete

| Field | Column | |
|---|---|---|
| `id` | `id` | Database key, generated by Hibernate (`GenerationType.AUTO`, a `<table>_SEQ` table per hierarchy). Used for relations and inside one installation only. |
| `uuid` | `uuid` (unique) | Stable identity, set on the first save. Used wherever an entity leaves the database or must be found again: URLs (`/view/<uuid>`), backups, exports, imports, extension data. |
| `deleted` | `is_deleted` | Soft delete flag. |
| `creation`, `modification` | | Set by the repository on save. Messages of a chat are ordered by `creation`. |

`equals` and `hashCode` use the `id`, so don't put unsaved entities into hash-based collections.

**Soft delete.** `delete(entity, false)` - the normal delete - only sets `deleted = true`. All finder queries skip
deleted rows, so to the application the entity is gone, but the row stays and other rows can still point at it. The
administrator's *Cleanup* page later purges deleted rows that nothing needs any more (see [Cleanup references](https://enerccio.github.io/llm-vaadin-commons/entities-and-services/#cleanup-references)).
`delete(entity, true)` removes the row right away; it is used where nothing can reference the row, e.g. replaced
messages during a backup restore.

**A soft delete takes the dependent rows with it.** The services whose entities own other rows override `delete` and,
when it is not a hard delete, soft delete those rows first (the `OWNED_BY` / `OWNS` rows of the
[cleanup references](https://enerccio.github.io/llm-vaadin-commons/entities-and-services/#cleanup-references)), so the trash and the cleanup see the whole group deleted:

| Deleted | Also deleted |
|---|---|
| `Language` | its `FreeChat`s, `FreeChatMessage`s, `Test`s, `TestQuestionGroup`s, `TestQuestion`s, `TestResult`s, `TestQuestionResult`s, `Glyph`s, `Word`s, `Deck`s, `DeckCard`s, `Grammar` points, `DailyStatistic`s and `UserNote`s (`LanguageBoundService.softDeleteForLanguage`) |
| `FreeChat` | its `FreeChatMessage`s (`FreeChatMessageService.softDeleteForChat`) |
| `FreeChatMessage` | nothing: the messages below it stay, whoever deletes a message in the middle of a chat has to move them to its parent |
| `Test` | its `TestQuestionGroup`s, `TestQuestion`s, `TestResult`s and `TestQuestionResult`s, soft or hard like the test (`deleteForTest` of their services) |
| `TestResult` | its `TestQuestion`s, soft or hard (`TestQuestionResultService.deleteForTestResult`) |
| `AI` | its `Usage`s |

Objects that only *reference* the deleted one (a default model, the last language profile) are not deleted. A hard
delete does not cascade. Code that adds an entity owned by another one has to add it to the cascade, or the owned
rows stay live while their owner is in the trash.

### `OwnedEntity` - ownership

`owner` (column `userId`) is the user the entity belongs to; `null` for installation-wide rows (`AppSettings`).
`OwnedServiceImpl.save` fills it with the current user when a new entity has no owner. Lookups that start from
user input go through the owner-aware finders:

| Method | Returns |
|---|---|
| `findAllForUser()`, `findAllIdsForUser()` | Non-deleted entities of the current user. |
| `findForUser(uuid)` | The entity with this uuid if it belongs to the current user and isn't deleted, otherwise `null`. |
| `find(id)` | Any entity, regardless of owner and `deleted` - only for ids taken from the user's own data. |

### `ExtendableEntity` - extended attributes

Most of an entity's data is not in table columns but in one JSON document stored in the `extendedContent` blob. Two
kinds of fields end up there:

- fields annotated `@ExtendedAttribute` (they are also `@Transient`, so Hibernate ignores them), and
- `attributes`, a free-form `JsonObject` for extensions. Its keys are stored with the prefix `attributes_` next to
  the other fields. Any `JsonObject` field can be stored this way (so can a POJO, see *Types*) with `@ExtendedAttribute(inject = true,
  injectPrefix = "name")`; `Language.languageSpecificData` does (keys `languageSpecificData_*`), `attributes` is the same
  mechanism.

```json
{
  "note": "evening class",
  "defaults": "{...}",
  "languageSpecificData_kana": "hiragana",
  "attributes_myplugin": { "reviews": [ ... ] }
}
```

`ExtendableEntityListener` converts between the fields and the document:

- **Load** (`@PostLoad`): the JSON is parsed and the fields are set. Supported field types are `String`, numbers,
  `Boolean`, `Date` (ISO-8601 instant in UTC, e.g. `2026-10-09T08:15:30.123Z`; values in the old `yyyy.MM.dd'Z'HH:mm:ss.SSS` format, written in the server's time zone, are still read), enums (by name) and for `inject = true` a `JsonObject` or any class Gson can read (below).
- **Injected POJOs**: an `inject = true` field may also be a class (or a list, map...): it is converted with Gson; an object is flattened by its top-level properties (`prefix_name`), nested parts stay structured, and a value that is not an object (a list) is stored under the plain prefix. A field absent from the content keeps its default value.
- **Types**: the values are written with `toString()`, so a field can't be a collection. A list is kept as a JSON string
  in a `String` field with typed accessors, like `FreeChatMessage.attachments` (`getAttachments()` / `setAttachments(...)`, a JSON
  array of `ImageAttachment(resource uuid, caption)`).
- **Save**: `JpaExtendableRepository.save` serializes the fields into `extendedContent` before the entity is written.

Because the fields are `@Transient`, Hibernate's dirty checking doesn't see them. **A change to an extended attribute
is only stored by calling the service's `save`.** Changing it on a managed entity and letting the transaction commit
does nothing.

`saveWithoutEvent` writes `extendedContent` as it is, without serializing the fields first. It is used when
`extendedContent` was set directly - copying the JSON of a backup into a restored entity - and must not be overwritten
by the (empty) fields. The repository then reads the fields back from the JSON and rebuilds `_fulltext` from them.

## Language profiles and free chats

### `Language` (language profile)

| Field | Stored | |
|---|---|---|
| `language` | column (by name) | The template, `Languages` (`JAPANESE`, `GERMAN`): flag, defaults and the `LanguageUI` factory. Renaming a constant breaks existing data. |
| `nameOverride` | column | The name the user gave the profile. |
| `note` | extended attribute | Free text shown below the name. |
| `userGrade` | extended attribute | The level the user says they have, `CEFR` (`A1`...`C2`, in `domain.collections`; `getDescription()` is a short text for the model). Null until set. |
| `userGradeFineDetails` | extended attribute | Free text on top of the grade (what the user can and cannot do). |
| `defaults` | injected extended attribute (`defaults_*`) | `LanguageDefaults` with the texts (prompt templates) of the profile. A text that is null or blank means the user's prompt for the language (`UserSetting.languagePrompts`, edited in Settings → Prompts), else the default of the language (`Languages.defaults`); `LanguageService` (e.g. `getGaugeTestPrompt`) resolves it. |
| `languageSpecificData` | injected `JsonObject` | Whatever the language's own UI keeps (progress, settings), stored as `languageSpecificData_*`. |
| `model` | extended attribute | The uuid of the AI that writes everything for the profile (`ModelChooser` takes it after the model of the task, before the user's), null for the user's models. |
| `taskModels` | injected `JsonObject` | The uuid of the AI of each `ModelTask` that has its own (`getTaskModel` / `setTaskModel`, through `TaskModels`), stored as `taskModels_<task key>`. |
| `syncedAnswers` | extended attribute | The ids of the last 300 grades the HTTP API took (`StudyApi`), so a grade a phone sends twice is graded once. |
| `viewSettings` | injected `JsonObject` | How the tabs were left, one JSON object per view key (`ViewSettings`, `LanguageService.saveViewSettings`), stored as `viewSettings_*`. |

### `LanguageBoundEntity`, `FreeChat`, `FreeChatMessage`

`LanguageBoundEntity` is a mapped superclass of `ExtendableEntity` with a lazy `language` (column `language_id`, `OWNED_BY`:
the object is purged with its profile). `LanguageBoundService` adds `findAllForUser(language)` and
`findAllIdsForUser(language)`, and `LanguageBoundServiceImpl.save` gives a **new** object without a language the one of the
session, see below.

| Entity | Table | Fields |
|---|---|---|
| `FreeChat` | `free_chats` | `rootPrompt` (the system message, written once when the chat starts: `FreeChatService.writeRootPrompt` for a free chat, `LessonChatService.chatFor` for the chat of a lesson), `prompt` (what the learner wants to talk about; the lesson title for the chat of a lesson), `title` (the name the learner gave the chat, null when never renamed; `nameOrTopic()` is the title, else the prompt) (extended attributes). |
| `FreeChatMessage` | `free_chat_messages` | `parentChat` (`OWNED_BY`; a column that cleanup sets to null before the purge, so it is nullable), `parent` (the message it answers, `OWNED_BY`; null for the first message), `role` (`LLMRole` `USER`, the learner, or `ASSISTANT`, the model; null reads as `USER`), `contents` and `attachments` (extended attributes). |

Tests are language bound too:

| Entity | Table | Fields |
|---|---|---|
| `Test` | `tests` | `type` (`TestType`, column `test_type`: `GRADE` for the test that gauges the level, `REGULAR` otherwise), `name`, `description` (extended attributes). |
| `TestQuestionGroup` | `test_question_groups` | `parentTest` (`OWNED_BY`), `ordinal` (column, the order in the test), `factory` (extended attribute: class name of the `TestQuestionGroupFactory`, resolved by `TestQuestionGroupFactoryRegistry`). What the group shows to all its questions (a text to read, instructions) is kept by its handler under `$groupData` in the attributes. |
| `TestQuestion` | `test_questions` | `parentTest` (`OWNED_BY`), `questionGroup` (`OWNED_BY`), `ordinal` (column, the order in the group; a test is shown by the ordinal of the group, then of the question), `testQuestionFactory` (extended attribute: class name of the `TestQuestionFactory` that handles the question, resolved by `TestQuestionFactoryRegistry`), `level` (extended attribute: the `CEFR` level the question was written for, from
`TestQuestionRequest.level`; null for questions written without one). |
| `TestResult` | `test_results` | `test` (`OWNED_BY`), `finished` (column: the attempt is created when the test is started and its answers are recorded as they are given, so an unfinished one can be continued), `score`, `maxScore`, `questionCount`, `correctCount`, `partialCount` (set when the answers are judged, so a list of attempts needs not load the answers), `level` (the level a grade test shows, set by `GradeTestService.apply`), `impressions` (the model's, grade tests) (extended attributes). One attempt at a test. |
| `TestQuestionResult` | `test_question_results` | `testResult` (`OWNED_BY`), `question` (`OWNED_BY`), `answer`, `verdict` (`TestVerdict`: CORRECT, PARTIAL, WRONG), `gradedBy` (`GradedBy`: SERVER when the server compared the answer with `TestQuestion.answers`, LLM when the model judged it) and `feedback` (extended attributes). |

What the model writes for a test: every `TestQuestionHandler` returns the JSON schema of its question data
(`getLlmSchema()`, built from the data class with `@LLMField`; override it when the question needs something else) and a
name for the kind (`getLlmTypeName()`, the simple class name). `TestDefinitionSchemaGenerator.generate(handlers)`
(`domain.service.structured`) combines them into the schema of an object with a `questions` list whose items are
`oneOf` the kinds, told apart by the `type` property (a constant, the first property). The order of the list is the order
of the questions; groups are not part of the schema yet.

`Test.reasoning` (extended attribute) keeps what the model reasoned while it wrote the test, for debugging or a curious
user. `BaseLanguageDefinitionService.createTest` writes a test and `createGaugeTest` is the level gauging test
(`gaugeQuestionRequests`: 6 reading and 15 other questions, subclasses add more through `questionsBetweenSections` /
`questionsAtEnd`). Every `TestQuestionRequest` has a kind and a CEFR `level` (spread evenly over A1-C2 in a section by
`spreadLevels`). The whole test is one request, so the model sees it at once (different topics, rising levels) and the
instructions are sent once: the generic prompt of `LanguageDefaults`
(`getCreateTestPrompt`) is rendered with `TemplateService.processTemplate` (Handlebars; `{{kinds}}` the description each handler gives of its kind, `{{questions}}` is the JSON list
of the requests, `{{problems}}` what was wrong with the last answer), and
the platform's `InferenceService.stream` is called with the schema of the kinds of the test (a `oneOf` when there are
several; every text in it is `getLanguageStringSchema()`, by default only the required `rawString`, as
`customizeLanguageStringSchema` makes it: no optional `metadata`, which the strict structured outputs of the Anthropic API
reject as a grammar too large, `TestSchemaTest`) and exactly as many items as requests. The answer is
checked (schema, the kind and order asked for, `setLlmData` of the handler, the rules of the language); an answer that fails
is asked for again up to `MAX_ATTEMPTS` times, then the test fails. A language whose texts need more than the plain text
(Japanese: furigana) has a second pass: after the questions are accepted, the texts that `needsAnnotation` go to the model with the
prompt `LanguageDefaults.getAnnotateTextsPrompt` and the schema `annotatedTextSchema` (Japanese: every text again in
kana, `{"reading": "..."}`, with only the kanji replaced by their reading), `readAnnotatedText` checks them (Japanese:
`KanaAlignment` lines the reading up with the text, everything that is not a kanji is an anchor, and every run of kanji
gets the kana between its anchors as furigana; the `wholeWords`, the `targetKanji` of the questions, are one run each) and puts the metadata into the texts. Then the questions are saved as a `Test`,
one `TestQuestionGroup` and the `TestQuestion`s; a failed or cancelled generation saves nothing.

`findByTest` / `findByTestResult` of the services list the children (they refuse a parent of another user). The deletes cascade
as in the table above, hard or soft. A hard delete is a bulk statement; a soft delete loads the rows that are not deleted
yet and deletes them one by one (`JpaLanguageBoundRepository.softDeleteWhere`), so each gets the platform's restore point
of the transaction (`ExtendableEntity.deletedIn`, `RestorePoints`), which a bulk `UPDATE` can't write into the
extended content. A restore brings back the rows of the same restore point: a chat deleted on its own before its profile
stays in the trash when the profile comes back (without a mark its messages would block the restore).

`FreeChatMessage` attachments are **loose**: the JSON holds `ImageAttachment(resource uuid, caption)`, there is no foreign key to `Resource`,
so deleting or replacing a resource never touches a message (and cleanup does not know the link). The images the learner sends in a
chat are such attachments (empty caption); `FreeChatService.reply` also links each resource to its message (`ResourceService.link`,
bookkeeping shown in the Resources tab) and sends them to a multimodal model. The messages of a chat form a
tree through `parent` like the parts of a Marginalia story; deleting a message permanently moves its children to its parent
(`ChatTrashPolicy`). `FreeChatMessageService.findByChat` lists the messages of a chat, oldest first.

### `Glyph` (characters of a script)

A `Glyph` is one character the learner practises in the Writing tab of a profile: a hiragana, a katakana, a kanji (later
hanja, Greek letters...).

| Field | Stored | |
|---|---|---|
| `name` | column | The character itself, the key of the glyph within its profile and script. |
| `script` | column (by name) | `GlyphScript` (`HIRAGANA`, `KATAKANA`, `KANJI`, `HANJA`, `GREEK`, in `domain.collections`). |
| `srsLevel` | column (by name) | `SrsLevel`: the stages of a spaced repetition system as WaniKani has them, `NONE` (0), `APPRENTICE_1`...`4`, `GURU_1`, `GURU_2`, `MASTER`, `ENLIGHTENED`, `BURNED` (9); `ofStage(int)` maps a WaniKani `srs_stage`. A column, so the burned kanji are one query (`GlyphService.burned`). |
| `reading` | extended attribute | The main reading: the romanization of a kana, the first on (else kun) reading of a kanji. |
| `details` | injected `JsonObject` (`details_*`) | What the script adds. A kanji keeps `on` (katakana), `kun` (hiragana, `-` before the okurigana), `meanings` and `words` (the words written with it, plain strings for now) as string arrays; `KanjiGlyph` reads and writes them. |

**Only what differs from the static data is stored.** The characters of a script come from the language (`Kana` for the
71 hiragana and katakana, `Joyo` for the 2136 Jōyō kanji); `Kana.glyph` and `KanjiGlyph.of` make the default glyph of one
(not stored, `isStored()` false, level `NONE`). `GlyphService.withStored(language, script, defaults)` replaces the defaults
by the stored glyphs of the same name, so the UI merges one page of the list at a time and never loads all of it. A glyph
is stored when the learner edits it (`GlyphDialog`) or a WaniKani synchronization gives it a level; `GlyphService.reset`
removes it **hard** (it is only a copy of the static data, so the trash has nothing to keep) and the default shows again.
`WaniKaniService.synchronize` stores only the kanji whose level changes.

### `Word` (vocabulary)

A `Word` is one word of the vocabulary of a profile. It follows `Glyph`: the words come from the static data of the
language and a word is stored only when the learner changed it. There is no UI for words yet.

| Field | Stored | |
|---|---|---|
| `name` | column | How the word is written (for Japanese the usual form, 足 for 足; 脚). |
| `reading` | column | How it is read (for Japanese the usual kana reading), empty for a language written as it is read. With `name` the key of a word within a profile (`getKey()`): 明日 is two words, あした and あす. |
| `level` | column (by name) | `CEFR`, how hard the word is; `null` when not known. A column, so the words of a level can be queried. |
| `srsLevel` | column (by name) | `SrsLevel`, as for glyphs. |
| `details` | injected `JsonObject` (`details_*`) | The `meanings` (`getMeanings`, string array) and what the language adds: a Japanese word keeps its other `forms`, other `readings` and its `jlpt` level (1-5); `JapaneseWord` reads and writes them. |

**Japanese words** come from the JLPT word lists in `resources-raw/japanese/jlpt-words.csv` (N5 to N1, about 8000 words;
MIT, taken from [elzup/jlpt-word-list](https://github.com/elzup/jlpt-word-list), unofficial lists derived from Jonathan
Waller's, see `jlpt-words.LICENSE`). The five lists are merged into one file with a `jlpt` column; a word in several
lists keeps its easiest level, and rows with the same usual form and reading are one word (キロ as kilogram and
kilometre). `JlptWords` loads it lazily (`all`, `byLevel`, `lookup(text)` by any form or reading with the `～` of
suffixes ignored, `find(expression, reading)`, `level(text)`); `JapaneseWord.of` makes the default word (not stored,
level `NONE`) with `level` = `JlptLevel.toCefr()`: N5 A1, N4 A2, N3 B1, N2 B2, N1 C1. That mapping is an approximation:
there is no official one, and it fits vocabulary (the sizes of the lists) better than the whole language.
`WordService.withStored(language, defaults)` replaces the defaults by the stored words with the same name and reading;
`setSrsLevel` and `reset` work as for glyphs. A word is also stored when a WaniKani or Bunpro synchronization gives it a
level; vocabulary the JLPT lists do not have becomes a stored word of its own (no default; `level` `null`, or from
Bunpro's JLPT level when it has one).

### `Grammar` (grammar points)

A `Grammar` is one grammar point of a profile. Unlike words and glyphs there is no static data: every grammar point is
stored (made by the learner, later imported) and deleted softly to the trash.

| Field | Stored | |
|---|---|---|
| `name` | column | The pattern, unique within a profile (`GrammarService.findByName`, `isDuplicate`; the dialog checks it, the database does not). |
| `level` | column (by name) | `CEFR`, `null` when not known. |
| `srsLevel` | column (by name) | `SrsLevel`, as for glyphs and words. |
| `reading`, `meaning`, `explanation` | extended attributes | How the pattern is read (for Japanese the kana), what it means (short), how it is used. |
| `clue` | extended attribute | One sentence in the learned language about what the grammar point expresses, key words in `**bold**`: the last hint of a grammar review (written by `GrammarWritingService`, editable in the dialog). |
| `details` | injected `JsonObject` (`details_*`) | The `examples` (`getExamples`, string array), the `sentences` (`getSentences` / `setSentences`: `GrammarSentence(sentence, target, translation, hint, reading, cue, alternatives, nearMisses)` objects: the target copied from the sentence, the parts of grammar split in it separated by `…` and found in order (`parts()`, `segments()`, `isValid()`); the translation with the words of the target in `**bold**` (`translationPieces()`); `hint` the dictionary form of the word to change; `reading` (Japanese kana) and `alternatives` also accepted by `matches`; `cue` the label in the blank; `nearMisses` (`NearMiss(answer, nudge)`, `nearMiss(answer)`) answers that are another grammar point; written by `GrammarWritingService`, blanked by the grammar reviews) and what a language or an import adds (`bunproId`, the id of the Bunpro grammar point a synchronization matches it by). |

### SRS levels and `DailyStatistic`

`Glyph`, `Word` and `Grammar` extend `SrsEntity` (a `@MappedSuperclass` of `LanguageBoundEntity`): the `srsLevel`
column, and the level the row was loaded with (`@PostLoad`; `NONE` for a new one, the level of a default). Their
services extend `SrsServiceImpl`, whose `save` counts a save whose level changed (`isSrsLevelChanged`) with
`StatisticsService.recordSrsChange`, then takes the new level as the saved one (`srsLevelSaved`). So every way of
changing a level is counted the same: the dialogs, `setSrsLevel` (a mass change), a WaniKani synchronization; storing a
default without a level (only its reading changed) is not a change.

`SrsEntity` also has the columns `nextReview` and `lastReviewed` (timestamps). A review in a lesson
(`SrsService.review(language, item, correct)`) moves the level, a right answer one stage up (`SrsLevel.next`, `NONE`
starts at `APPRENTICE_1`), a wrong one down as WaniKani does (`afterMiss`: an apprentice level one stage, guru and above
two, never below `APPRENTICE_1`), and schedules the next review after the interval of the new level
(`SrsLevel.getInterval`: 4 hours at `APPRENTICE_1` up to 120 days at `ENLIGHTENED`; none for `NONE` and `BURNED`). An item
whose level was set any other way (dialogs, mass change, WaniKani) has no `nextReview`: it counts as known at its level
but is never due until a lesson reviews it. The time comes from the clock of `StatisticsService`.

Words and glyphs are practised both ways (`SrsDirection`): `FORWARD` (writing → reading, what WaniKani reviews; the
columns above) and `REVERSE` (reading → writing). `Glyph` and `Word` extend `ReversibleSrsEntity` (a
`@MappedSuperclass` of `SrsEntity`), which adds the columns `reverseSrsLevel`, `reverseNextReview` and
`reverseLastReviewed`, and its own loaded level, so `isSrsLevelChanged` (and the statistics) count a change of either.
`SrsEntity` has the accessors by direction (`getSrsLevel(direction)`, `getNextReview(direction)`, ... ; `isReversible()`);
on `Grammar` the reverse level is always `NONE` and setting it throws. `SrsService.review(language, item, correct,
direction)` moves the level of that way, `findDue(language, by, limit, direction)` finds by its schedule (nothing reverse
for grammar), and `startReviews(language, item, direction)` makes an item that is `NONE` that way and unscheduled due
now (storing a default). WaniKani sets only the forward level; the reverse one starts when the item is put on a deck the
reverse way (`DeckCardService.addItems`).

A `DailyStatistic` is one day of one profile: `day` (a `LocalDate` stored as ISO text by the platform's
`LocalDateConverter`), `logins`, `lessons`, `wordSrsChanges`, `glyphSrsChanges`, `grammarSrsChanges` (columns), and the
glyph changes per script in `details` (`glyphSrsChanges_KANJI`...), as are the answers given on WaniKani or Bunpro
that a synchronization recorded, on the day they were given (`details.outsideReviews`, `getOutsideReviews`).
`StatisticsService` makes the row of the day on its first event (`recordLogin`, `recordLesson` for the lessons to come,
`recordSrsChange`, `recordOutsideReviews(language, answers per day)`, called by `ReviewRecordService.recordOutside`);
`lastDays(language, n)` gives every day of the period with zeros for the days without a row (rows of one day are added
up), `streak` the active days (`isActive`: a login or answers outside the app; `DailyStatisticRepository.findActiveDays`
filters the rows, the answers being an extended attribute) in a row up to today, or up to yesterday while today has none. The day comes from the service's `Clock`
(the server's zone; tests set a fixed one).

A `ReviewRecord` (table `review_records`) is one graded answer: `itemType` (`DeckCardType`) and `itemId` (a loose link
to the word, glyph or grammar point; null for a deck copy of a default item), `copyId` (the `DeckCard` of a copy with
its own progress), `direction`, `grade` (`StudyGrade`), `correct` (not `FAIL`), `levelBefore`, `levelAfter`,
`reviewed` (the statistics clock) and `source` (`ReviewSource`: `STUDY`, `LESSON`, `RANDOM_TEST`; `WANIKANI` and `BUNPRO` for practice outside the app that a synchronization saw, `isOutside()`). All real columns:
the history is counted in SQL (`ReviewRecordService.countByItem`, `count`), which extended attributes would not allow.
The items keep only their current level; the history is what a filter by accuracy or a scheduler needs later.

A `Story` (table `stories`) is a story of the Fiction tab: `title` and `level` (`CEFR`) as columns, `test` (the
questions, `@CleanupReference(OWNS)`, null until written), and `plot`, `text` (Markdown; Japanese with readings in
brackets) and `translation` as extended attributes.

A `Translation` (table `translations`, `V2__translations.sql`) is an exercise of the Translations tab: `topic` and
`level` (`CEFR`) as columns; the sentences (`getSentences`/`setSentences`, a list of `TranslationSentence`: the English
`sentence`, a good translation `sample`, the learner's `answer`, the `verdict` (`TestVerdict`), a `correction` and an
`explanation`, and the `helps`: `TranslationHelp(part, translation, note)`, what the learner asked the model while
translating, kept through answers and grading) are the extended attribute `details` (injected as `details_sentences`), the `summary` of the grading
another. `getAnswered()` counts the answered sentences, `isGraded()` is true when every sentence has a verdict,
`getScore()` gives 2 points for a correct translation and 1 for a partly correct one (`getMaxScore()` = 2 per sentence).

### `Lesson`

A `Lesson` (table `lessons`) is a lesson the model wrote: `day` (`LocalDate`, `LocalDateConverter`), `kind`
(`LessonKind`: `DAILY`, one per day, `EXTRA`, `PRACTICE` (new exercises of an earlier lesson), `MISTAKES` or `TOPIC`
(a lesson of a `ComplexTopic`); `DAILY`, `EXTRA` and `TOPIC` `movesSrs()`), `topic` (the `ComplexTopic` of a `TOPIC`
lesson, `@CleanupReference(OWNED_BY)`), `chat` (the `FreeChat` with the tutor after the lesson, null until it starts,
`@CleanupReference(OWNS)`), `test` (the exercises, a `Test` of the type `TestType.LESSON`,
`@CleanupReference(OWNS)`), `finished` (columns); `title`, `explanation` (Markdown) and the injected `details` (extended
attributes). `details` holds `items`, what the lesson is about as loose links (`LessonItemRef`: `type` `WORD` / `GLYPH`
/ `GRAMMAR`, `role` `NEW` / `REVIEW`, `script`, `name`, `reading`, `meaning`, `direction`, stored only when `REVERSE`;
as a deck card, not a foreign key), and
`questionItems`, for every question of the test by its ordinal the index of the item it practises, and once finished
`outcomes` (`LessonItemOutcome`: `correct`, the SRS level `before` and `after`, in the order of the items); a lesson of a
topic also `topicPart` (its index in the topic's plan), `topicReviews` (how many due cards it reviews after its
exercises), `topicTranslation` (the uuid of its `Translation`, a loose link) and `sections` (`LessonSection`: `title`, `text`, the Markdown
of the section, and `items`, the indexes of the items it teaches; the questions about those items are its
exercises). `LessonService`
finds today's daily lesson (`findToday`) and the lessons newest first; `complete(lesson, judged, defaultWords)` finds
the items (`LessonItemService.resolve`: a new word that is not stored comes from its default in `defaultWords`, a glyph
or grammar point that is gone is `null` and has a `null` outcome), reviews every item when the kind `movesSrs()`
(`SrsService.review` in the `direction` of the item; right when none of its questions is `WRONG`, so `PARTIAL` counts as right; practice keeps the
level, `before` equals `after`), keeps the outcomes, sets `finished` and counts the lesson with
`StatisticsService.recordLesson`; a finished lesson is left alone, so a repeated attempt at its test changes nothing.
`findMistakes(language, limit)` goes through the finished lessons of the last `MISTAKE_DAYS` (14) days newest first: the
newest outcome of an item (and way) decides, the wrong ones are returned as `REVIEW` refs. `finish` only finishes and counts.
Deleting a lesson deletes its test and its chat.

### `ComplexTopic`

A `ComplexTopic` (table `complex_topics`) is a topic of the Topics tab: a few lessons the model planned together about
what the learner chose. `finished` (a column: the overnight preparation reads the unfinished topics of every user) and
extended attributes: `title`, `focus` (the learner's words), `step` (the index of the step to do next), `error` (why
the next lesson could not be written the last time, null once one is), `prepared` (the ISO day the overnight
preparation last tried it) and the injected `details` with `parts` (`ComplexTopic.Part`: `title` and `goal` of every
lesson of the plan) and, once the model evaluated the finished topic, `report` (`ComplexTopic.Report`: `summary`,
`strengths`, `weaknesses`, `repeat`, `nextTopic`). Its lessons are `Lesson`s of the kind `TOPIC` that name it (`topic`, `topicPart`); a part without
one is not written yet. `ComplexTopicService.steps(topic, lessons)` (static) turns them into `TopicStep`s: for every
lesson every section (`PART`) and its exercises (`EXERCISES`, when the section has questions), then `REVIEW` (when
`topicReviews` > 0) and `TRANSLATE` (when it has a translation), a lesson not written yet
`WAITING` with nothing after it, at the end `DONE`; a lesson that is not split is one section
(`ComplexTopicService.sectionsOf`). `findLessons(topic)` gives the lessons in the order of the plan (null for a part not
written), `reviewCards(lesson, now)` the due cards of the review (`StudyService.findDue` without deck copies and
without the lesson's own items, in the order of `studyCards`, at most `topicReviews`), `advance(topic, step)` moves the
learner on (never back; `DONE` finishes the topic) and deleting a topic deletes its lessons and their translations.
`Language` keeps `topicsOvernight`, `topicHour`, `topicReviewCards` and `topicSentences` (extended attributes).

The answers of a test are judged by `TestJudgingService` ([Services](services.md)): `TestQuestionHandler.judge(answer)`
compares with the stored answer (`SingleChoiceHandler` and its subclasses: the index; `MultipleChoiceHandler`: the
exact set is `CORRECT`, some correct ones `PARTIAL`; `WordOrderQuestionHandler`: the placed segments read as the
sentence), `null` means the model judges it against `getModelAnswerKey()` (`WritingQuestionHandler`: the sample
answer). The verdicts go to `TestQuestionResult.verdict` / `gradedBy` (`SERVER`, `LLM`) / `feedback`, the score
(2 points `CORRECT`, 1 `PARTIAL`) to `TestResult.score` / `maxScore`. The judge prompt gets the level of every
question. A grade test goes to the model whole, in one request (`LanguageService.getEvaluateGradeTestPrompt`; each
question as plain text: `getContextText`, `getChoiceTexts`, `getCorrectAnswerText`, `describeAnswer` of its handler, the
server's verdict): the model judges the written answers, may accept a wrong answer of a handler that
`hasOtherCorrectAnswers` (a word order) but not change another verdict of the server, explains every question (the
explanation becomes the `feedback` of every answer) and writes the impressions (`TestResult.impressions`). `GradeTestService` reads the
learner's level from a judged grade test: the points of the questions of each level, a level passed with at least 60 %
of them (`PASS_SHARE`), the level the highest passed with all below passed (`levelOf`; A1 at least). A grade test saved
before the questions kept their levels takes them from `LanguageDefinitionService.getGaugeTestLevels()` (the levels of
the language's grade test in order) when it has as many questions. Lessons are written by
`LessonGenerationService`, see [Services](services.md).

### `UserNote`

A `UserNote` (`title` column; `category` (`NoteCategory`: `GRAMMAR`, `WORDS`, `OTHER`), `text` and
`forLessonPlanner` extended attributes) is a note of the learner in a profile. `UserNoteService.findNewestFirst`
lists them for the Notes tab; `findForLessonPlanner` the marked ones, oldest first, which
`LessonGenerationServiceImpl.createLesson` gives the lesson prompt as `notes` (`category` as
`NoteCategory.getPromptName()`, `title`, `text` on one line). Filtering is done in Java: a profile has few notes.

### `Deck` and `DeckCard`

A `Deck` (`name` column, `description`, `repeatFailed`, `studyOrder` and `studyTieOrder` extended attributes; the
order of a session, `StudyCardOrder`, `null` is most needed / random, the profile has the same two for *All due cards*) is a set of cards the learner puts
together in a profile and studies in the Study tab (`repeatFailed`: whether a failed card comes again in a session;
`null` takes the profile's `Language.studyRepeatFailed`, then `UserSetting.studyRepeatFailed`; the profile also has the
extended attributes `studyNewCards`, how many new cards a session takes, and `kanaInput`, whether Japanese answers have
kana input, and `onyomiHiragana`, whether the on'yomi of kanji are shown in hiragana (`isOnyomiInHiragana()`; only
shown so: `KanjiGlyph.getOn(glyph, hiragana)` / `shownReading` for `GlyphCard`, `GlyphDialog` and `StudyDialog`, the
glyphs keep katakana, `KanjiGlyph.storedReading` turns a reading typed in hiragana back), all edited in
`LanguageSettingsDialog`; `kanaInput` also by the `KanaInputToggle` of an answer field). A
`DeckCard` is one card: `parentDeck` (`@CleanupReference(OWNED_BY)`), `ordinal`, and a **loose link** to what it stands
for, `type` (`DeckCardType`: `WORD`, `GLYPH` or `GRAMMAR`) with `name` and `reading` for a word, `script` and `name` for
a glyph, `name` (the pattern) for a grammar point, and the `direction` of a word or glyph (`SrsDirection`, `null` read as
`FORWARD`). Not a foreign key: words and glyphs are usually defaults of the language with no row, and a card keeps
pointing at its word or glyph when the learner changes or resets it. `DeckCard.of(word, direction)` / `of(glyph,
direction)` / `of(grammar)` make a card, `getKey()` is what it links to and which way (a forward card has the key cards
had before directions; unsaved cards compare by it), `getItemKey()` the key of its item whichever way. A card with
`ownProgress` (extended attribute) is a *copy*: its SRS level and schedule are its own extended attributes
(`ownLevel`, `ownNextReview` and `ownLastReviewed`, the times as epoch milliseconds), it starts as new, and studying it
never touches the item (`StudyService.grade` / `undo`). It has the same key as a linked card of the item, so a deck has
an item one way or the other.
`DeckCardService.addToDeck(deck, cards)` appends cards in one transaction and leaves out the ones the deck has (by key,
also twice among the new ones); `addItems(deck, items, directions)` makes the cards of words, glyphs (one per direction)
and grammar points (one) and starts the reverse reviews of the items with a reverse card (`SrsService.startReviews`); `findByDeck` lists them in order,
`countByDeck(language)` counts the cards of every deck in one query. Deleting a deck deletes its cards, soft or hard
like the deck (`DeckServiceImpl.delete`); a single card is removed hard.

### The language of the session

The session-scoped bean `language` (type `Language`, `scope="session"` with a scoped proxy in `container-config.xml`, like
the `user` bean) is only a **reference**: `LanguagePart` fills id, uuid, template and name when the user picks a profile and
clears them when there is none. Code that needs the profile loads the entity by `getId()` through `LanguageService`.
The last profile is also stored in `UserSetting.lastLanguage` so the next login opens it.

```java
@Autowired
private Language currentLanguage; // session bean, id is null until a profile is selected
```

Background threads have no session, see [Background work and push](ui.md#background-work-and-push): the proxy resolves only in a
request or after `ThreadCopyRequestAttributes`.

## The platform's entities

`User`, `Permission`, `AI` (inference providers, `OpenAICompatible` and the AIs of extensions), `Usage` (tokens a user
used with an AI) and the limits of shared AIs, `Setting` / `AppSettings`, `Resource` and the cleanup and trash
machinery are the platform's: see [Entities and services](https://enerccio.github.io/llm-vaadin-commons/entities-and-services/)
and [Models and inference](https://enerccio.github.io/llm-vaadin-commons/models/). What LingoLLM adds to them:

- **`UserSetting`** extends the platform's `BaseUserSetting` (default model, theme, language of the interface) with
  `lastLanguage` (the id of the last language profile, `@CleanupReference(WEAK)`), so the next login opens it, and
  `taskModels` (the uuid of the AI of each `ModelTask`, as in `Language`). It is
  the setting class of the platform's `SettingService` (`userSettingClass` in `services-config.xml`), so
  `settingService.getOrCreate(UserSetting.class)` returns it.
- **Permissions.** Whether a user who is not an administrator may create AIs is the per-user permission
  `PermissionType.CREATE_AI` (Admin → Users → *Permissions*), not an installation-wide setting.
- **Cleanup references.** `LanguageBoundEntity.language`, `FreeChatMessage.parentChat` and `.parent` and the parents of
  the tests are `OWNED_BY`: deleting a language profile deletes (and purging it purges) its chats, messages and tests.
  `UserSetting.lastLanguage` is `WEAK`.
- **Trash.** Free chat messages can be deleted for good from the trash: `ChatTrashPolicy` (a `TrashPolicy` bean)
  names `FreeChatMessage` as permanently deletable and, before the delete, moves the replies of the selected messages -
  deleted ones too - to the nearest ancestor that is not selected, so removing a chain of messages keeps the messages
  below it connected. A restored message whose replies were moved does not get them back.

## Adding a field or an entity

**A field on an existing entity:**

1. Decide where it lives. Prefer an extended attribute (`@ExtendedAttribute @Transient`) - no migration, backed up
   automatically. Use a column only when you need to query, sort or join on it.
2. For a column: add a migration (`V1__initial.sql` is frozen) (see [Database & migrations](database.md));
   Hibernate validates the schema on start. Extend the backup / restore code if the value should survive a backup.
3. For a reference to another entity: think about its cleanup policy and annotate it if `STRONG` isn't right.
   Soft references (ids) must be annotated with `target` or `targetClassField`, otherwise cleanup may purge the
   referenced row.
4. Save it through the service's `save` (not `saveWithoutEvent`).
5. If its text should be found by a search, annotate it `@Fulltextable`; `ExtendableEntityListener` then collects it into
   `_fulltext` (there is no search UI yet). Existing rows need a migration that refills `_fulltext`.

**A new entity:**

1. Extend `ExtendableEntity` (or `OwnedEntity` if it never needs extended data) and annotate the references.
2. List the class in `src/main/webapp/config/persistence.xml` - unlisted classes are ignored.
3. Create the table, its `<table>_SEQ` table and indexes in a new migration (`V1__initial.sql` is frozen).
4. Add a repository (`JpaExtendableRepository` subclass) and a service (`ExtendableServiceImpl` subclass), and
   define both beans in `services-config.xml`. Name it for the trash in `LingoLLMLocalizationImpl` (`putDomainObject`).
5. Add a CRUD test based on `ExtendableCrudContract` (see [Testing](testing.md)).
6. If it belongs to a language profile, extend `LanguageBoundEntity`, use `JpaLanguageBoundRepository` and `LanguageBoundServiceImpl`.
