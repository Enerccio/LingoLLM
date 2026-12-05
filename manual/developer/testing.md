---
label: Testing
order: 890
covers:
  - lingollm/src/test
  - lingollm/pom.xml
---

# Testing

LingoLLM's tests are integration tests first: most of them start the real Spring XML configuration against a
throwaway SQLite database and talk to a fake OpenAI-compatible server. They need no network, no model and no API key,
and they run in CI on every push and pull request. The test infrastructure (test base, fake model server, CRUD
contracts, log capture) is the platform's and comes from its test-jar (`llm-vaadin-commons` with
`<classifier>tests</classifier>`); its own [Testing](https://enerccio.github.io/llm-vaadin-commons/testing/) page
describes it in full. The platform's features (users, AIs, inference, settings, backups, extensions) are tested in the
platform; LingoLLM tests what it adds.

All test code is in `lingollm/src/test/java/com/github/enerccio/lingollm/`; paths below are relative to it.

## Running the tests

From `lingollm/` (with the platform installed in `~/.m2`) or from the root with `-pl lingollm -am`:

```sh
mvn test                                     # all tests
mvn test -Dvaadin.skip=true                  # without preparing the frontend
mvn test -Dtest=LanguageCrudTest             # one class
mvn test -Dtest='*CrudTest'                  # a pattern
mvn test -Dtest='LocalizationTest#name'      # one method
```

Surefire is configured in `pom.xml` with:

| Setting | Why |
|---|---|
| `forkCount` = `test.forks` (2), `reuseForks` | One Spring context and database per test JVM: the `@Configurable` aspect is one per JVM. |
| `spring.profiles.active=test` | Leaves out OSGi (`extensions-config.xml`), which needs a web context. |
| `lingollm.test.home=target/test-home` | Folder for the test databases (`ctx-*`). |
| `lingollm.test.woven=true` | The classes are woven; `PublicAPISignatureTest` relies on it. |
| `lingollm.staleSaves` = `test.staleSaves` (`fail`) | A save from a copy of an entity older than its row fails the test; `-Dtest.staleSaves=log` only logs it. |

Reports are written to `target/surefire-reports/`; the CI job uploads them as an artifact when a test fails.

In IntelliJ IDEA the tests run like any JUnit test, as long as the classes are compiled with AspectJ (see
[Building from source](building.md#aspectj-weaving)) and the VM options have `-Dspring.profiles.active=test`.

## What is covered

| Package | Tests | What they check |
|---|---|---|
| `crud` | `*CrudTest`, `TestCascadeTest` | Create, update, soft and hard delete, owner isolation and extended attributes of LingoLLM's entities (on the platform's `OwnedCrudContract` / `ExtendableCrudContract`); a new chat gets the language of the session; `languageSpecificData`; loose attachments and the parent chain of messages; deleting a test deletes its questions, attempts and answers. |
| `cleanup` | `CleanupTrashTest` | The soft delete cascade (profile → chats → messages), the purge, restore with and without the deleted parent, restore points (what was deleted before the profile stays deleted), permanent delete of messages moving their replies to the parent (`ChatTrashPolicy`). |
| `db` | `ReinitializeWithSqlTest` | `-Dreinitialize-with-sql`: the wipe, what stays, the script, refusals that delete nothing. |
| `domain`, `domain.service.impl` | `LevelGaugeTestTest`, `TestAttemptTest`, `TestDefinitionSchemaGeneratorTest`, `TestSchemaTest`, `TestQuestion*Test`, `GaugeTestRequestsTest`, `JapaneseAnnotationTest`, `GlyphServiceTest`, `WordServiceTest`, `DeckServiceTest`, `ReverseSrsTest`, `StudyGradeTest`, `StatisticsServiceTest`, `WaniKaniSyncTest`, `BunproSyncTest`, `ReviewHistoryTest`, `StoryWritingTest`, `TranslationExerciseTest` | Writing a test with the mock model (the request, schema problems, stopping), attempts, the schema of the questions (no optional property in the test of any language), the question factories and handlers, the annotations of Japanese text; glyphs and words over their static data, decks, the reverse SRS (reviews, start, lessons, deck cards both ways), the daily statistics (a fixed clock), the WaniKani synchronization (a fake API). |
| `loc` | `LocalizationTest` | LingoLLM's texts on top of the platform's, every `LL_L` key has an English text, `UserSetting` is LingoLLM's, the names of the languages, levels and entities. |
| `ui`, `ui.lang.languages` | `LanguageStringComponentTest`, `TestRenderingTest`, `LanguageStringTest`, `FuriganaTest`, `JoyoTest`, `JlptWordsTest`, `WritingComponentTest`, `DecksComponentTest`, `StudyComponentTest`, `TodayComponentTest`, `ExercisesComponentTest`, `NotesComponentTest`, `GrammarReviewTest`, `LanguageSettingsDialogTest`, `RomajiKanaTest`, `RandomTestTest`, `GrammarComponentTest`, `GrammarDialogTest`, `StatisticsComponentTest`, `TranslationsComponentTest`, `TranslationDialogHelpTest`, `TranslationChatDialogTest` | Language strings and their annotations, the components of test questions, the Jōyō list, the JLPT word lists, the Writing tab, the Decks tab, the Study tab, the Today tab (order of the tabs, next step, forecast, progress), the Exercises tab and Grade with AI, the Notes tab, grammar written by the model and its typed reviews, the profile settings, romaji to kana, the random test of the Writing tab, the Grammar tab and its dialog, the Statistics tab. |
| `instruct` | `PublicAPISignatureTest` | The [`@PublicAPI`](plugins/extendable.md#the-public-api) of every method of LingoLLM's `@Extendable` classes (the platform's `PublicAPISignatureContract`). |

Not covered: the workspaces and `LanguagePart` (they need a UI session), extension loading on a real OSGi framework
(tested in the platform), and the desktop launcher (the [CI smoke test](packaging.md#continuous-integration) checks
that the packaged app starts).

## LingoLLMTestBase

`test/LingoLLMTestBase` is the platform's `PlatformTestBase` with LingoLLM's context:
`src/test/resources/META-INF/spring/test-application-config.xml` imports the production `application-config.xml` and
adds the platform's `TestContextPostProcessor` (a new data folder `target/test-home/ctx-<random>/` per context, cheap
password hashes). Everything else is the production wiring. The base class gives you:

| Member | |
|---|---|
| `userService`, `permissionService`, `aiService`, `inferenceServices` | Autowired services; autowire any other bean in your test. |
| `currentUser` | The session-scoped `User` bean - the "logged in" user of the test. |
| `llm` | A scenario of the shared `MockLLMServer` for this test method. |
| `uniqueName(prefix)` | `prefix-1a2b3c4d`, for names that must not collide with other tests. |
| `createUser()`, `createUser(login, password, admin)` | Saves a user. |
| `setPermission(user, type, granted)` | Gives or takes a permission (`PermissionType.CREATE_AI`...). |
| `loginAs(user)`, `login()`, `loginAdmin()` | Makes a user the current user. Admin-only services (cleanup, backups, user delete / unlock / clear password, extension install) need `loginAdmin()`. |
| `createAI()` | Saves an OpenAI-compatible inference provider pointing to `llm`. |

Each test method runs in its own mock HTTP request and session, so session-scoped beans (`user`, `language`) start
empty: call `login()` and set the language profile before using a service that needs them.

The context, and with it the database, is shared by all test classes of a JVM. Create the data a test needs in the
test with unique names and assert on what you created, not on totals. `@DirtiesContext` gives a test a new context
and database, at the cost of a few seconds.

## The fake LLM server

`MockLLMServer` (`com.github.enerccio.llm.commons.test.llm`) is an OpenAI-compatible server on `127.0.0.1`; each test
gets its own scenario (`llm`) with its own base URL. Program answers with `llm.reply("text")`,
`llm.enqueue(MockLLMResponse...)`, `llm.respondWith(request -> ...)` or `llm.fallback(...)`, and inspect what was sent
with `llm.lastCompletionRequest()`, `llm.awaitCompletionRequests(n, timeout)` and `request.getPromptText()`. A test
that writes a level test answers with the JSON of the questions (see `LevelGaugeTestTest`).

Capture errors a test causes on purpose with the platform's `ExpectedLog.capture(SomeClass.class)`.

## Checklist for a new test

- Name it `<Subject>Test` and put it in the package of the area it tests; Surefire runs every `*Test` class.
- Extend `LingoLLMTestBase` only when you need Spring; pure units need no base.
- Create your own data with unique names; don't depend on what other tests left in the shared database.
- Don't call real models or other network services - program `llm` instead.
- Assert with AssertJ.
- A new entity gets a CRUD contract test.
- A new or changed method of an `@Extendable` class: run `PublicAPISignatureTest` and update the annotation.
- Run `mvn test` before opening a pull request - CI runs the same command.
