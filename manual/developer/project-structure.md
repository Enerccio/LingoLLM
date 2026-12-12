---
label: Project structure
order: 970
covers:
  - pom.xml
  - lingollm/src
  - rebuild.sh
  - rebuild.bat
  - lingollm/pom.xml
  - tools
  - .gitmodules
---

# Project structure

A tour of the repository: what each folder and package contains and where to look when you want to change
something. [Architecture](architecture.md) explains how the parts work together; this page is the map.

## Repository root

```
LingoLLM/
├── llm-vaadin-commons/      git submodule: the platform (users, AIs, inference, settings, trash, extensions, generic UI)
├── lingollm/                the application - a Maven project (see below)
├── llm-vaadin-commons-extensions/  git submodule: the extensions that need only the platform (Gemma 4 tools fix,
│                            model providers, ...)
├── lingollm-ios/            the iPhone app (SwiftPM package LingoKit + XcodeGen project), see The iOS app
├── manual/                  sources of this manual (Retype, Markdown)
├── docs/                    generated manual, served by GitHub Pages - don't edit by hand
├── tools/                   check_dev_docs.py (stale developer pages), tutor_avatar.py (makes the tutor's Rive file)
├── .github/workflows/
│   ├── desktop.yml          CI: tests, desktop builds for 5 platforms, release upload
│   └── server.yml           CI: WAR, Docker image (ghcr.io), release upload
├── pom.xml                  parent POM: the version of the application; aggregates the platform, the application and
│                            the extensions
├── Dockerfile               two-stage build: Maven builder → Jetty 12 image
├── docker-compose.yml       the server setup (port 8080, ./data volume, JVM options)
├── rebuild.sh, rebuild.bat  update a Docker server: pull, update the submodules, rebuild the image, restart
├── retype.yml               manual configuration (input manual/, output docs/)
├── README.md, CLAUDE.md, CONTRIBUTING.md, CHANGELOG.MD, TODO.md, LICENSE
```

| Path | Notes |
|---|---|
| `.gitmodules` | The two submodules, with URLs relative to this repository's. Clone with `--recurse-submodules` or run `git submodule update --init`. |
| `data/` | Created by `docker compose`: the data folder of the Docker server. Ignored by Git. |
| `.gitattributes` | Keeps line endings of the desktop launch scripts and of `rebuild.sh` / `rebuild.bat` (`LF` for the shell scripts, `CRLF` for the batch files). |
| `.dockerignore` | Excludes the `target/` folders, `lingollm/node_modules/` and `.idea/` from the Docker build context. |

The platform has its own [manual](https://enerccio.github.io/llm-vaadin-commons/) and
[Javadoc](https://enerccio.github.io/llm-vaadin-commons/javadoc/); the extensions are described in the README of their
repository.

## The application (`lingollm/`)

```
lingollm/
├── pom.xml                       dependencies (the platform and its test-jar), build plugins, the desktop profile
├── src/main/java/                application code
├── src/main/resources/           Spring XML, the Flyway migration, logback.xml, build info
├── src/main/resources-release/   WAR-only resources: the release logback.xml
├── src/main/resources-raw/       on the classpath and copied into WEB-INF/classes without filtering (`japanese/joyo.csv`, `japanese/jlpt-words.csv`)
├── src/main/webapp/config/       configuration.properties, persistence.xml
├── src/main/frontend/            CSS and the frontend modules of components for the Vaadin frontend
├── src/avatars/                  the source of the tutor's Rive file (not part of the WAR) and its credits
├── src/desktop/                  desktop launcher and launch scripts (not part of the WAR)
└── src/test/                     tests
```

## Java packages

Application code lives in `com.github.enerccio.lingollm` (paths below are relative to
`src/main/java/com/github/enerccio/lingollm/`), plus a helper tool in `com.github.enerccio.tools`. Everything not
listed here (users, AIs, inference, settings, resources, trash, backups, extensions, the generic dialogs and widgets,
`CssStyles`, `UIUtils`...) is the platform's, in `com.github.enerccio.llm.commons`.

### Top level

| File | |
|---|---|
| `LingoLLMConfiguration.java` | The `configuration` bean: the platform's `Configuration` with `-Dreinitialize-with-sql` and `-Dlingollm-autologin`. |
| `LingoLLMDatabase.java` | `SCHEMA`: the migrations and the tables a database must have (the platform's core tables and `languages`). |
| `com.github.enerccio.tools` | `GenerateFlywayDiff` (development tool, see [Database schema changes](building.md#database-schema-changes)). |

### `ui` - user interface

| Package | Files |
|---|---|
| `api` | The routes of the [HTTP API](api.md): `LanguageApiRoute` / `LanguageProfilesApi`, `NotesApiRoute` / `NotesApi`, `StudyApiRoute` / `StudyApi`, `LessonsApiRoute` / `LessonsApi`, the usage. |
| `ui.main` | `WebappApplicationInitializer` (creates the Spring context, the session cookie, `/health`), `LingoLLMServlet` (the `VaadinServlet`), `AppShellConfig` (push, theme, global CSS), `Main` (route `/`, a `LoginCheckRoute` of the platform: login, autologin, the workspace). |
| `ui.workspace` | `Workspace` (the platform's `BaseWorkspace` for LingoLLM's workspaces), `DesktopWorkspace` (tabbed, with the footer buttons), `WorkspaceComponent` (interface of its tabs), `LanguageUI` / `LanguageUIBase` (what the workspace shows for a language profile: a tab sheet of `LanguageUIComponent`s such as `TodayComponent`, `GradeUIComponent`, `FreeChatComponent`, `LessonsComponent`, `StudyComponent`, `TestsComponent`, `ExercisesComponent`, `GrammarComponent`, `WordsComponent`, `NotesComponent`, `DecksComponent` and `StatisticsComponent`; `DeckItems`, the words, glyphs and grammar points a deck can hold; `StudyCards`, the cards of a study session, for the Study tab and the HTTP API). |
| `ui.workspace.phone`, `ui.workspace.phone.parts` | `PhoneWorkspace` (an `AppLayout` with a drawer instead of the left-hand tabs), `PhoneAIPart`, `PhoneSettingsPart`, `PhoneTrashPart`. |
| `ui.workspace.parts` | One class per workspace tab: `LanguagePart` (Learning: the language selector and the `LanguageUI`), `UserPart` (Settings), `AIPart` (Inference Providers), `ResourcesPart`, `TrashPart`, `AdminPart` (users with their permissions, backups, cleanup, extensions - the platform's panels). |
| `ui.lang`, `ui.lang.languages` | The learnable languages: `LanguageDefaults` (what a new profile starts with), `LanguageIcons` (flags as SVG) and one `LanguageUI` per language (`Japanese`, `German`, `Czech`). |
| `ui.lang.languages.common` | `LanguageString` and its metadata, the data and handlers of test questions and groups (`TestQuestionHandler`, `TestQuestionGroupHandler`, implementations in `impl`). |
| `ui.lang.languages.japanese` | `Furigana`, `KanaAlignment` (the furigana from the reading of a text in kana), the Jōyō kanji list (`Joyo`, `KanjiDef`, `JlptLevel`, `SchoolGrade`), the JLPT word lists (`JlptWords`, `WordDef`, `JapaneseWord`), the kanji reading question, kana input (`RomajiKana`, `KanaInput` with the frontend module `kana-input.js`). |
| `ui.dialogs` | `LanguageCreationDialog` (a new language profile; the first-start flow), `TestGenerationDialog`, `TestDialog`, `TestResultDialog`, `GlyphDialog`, `GrammarDialog`, `WordDialog`, `LessonDialog`, `NoteDialog`, `LanguageSettingsDialog`, `ChatDialog`, `DeckPickerDialog`, `AddToDeckDialog`, `StudyDialog`, `RandomTestDialog`, `RandomTestResultDialog`. |
| `ui.components` | `MessageImages` (images of attachments), `LanguageStringComponent`, `SrsBadge`, `DirectionGroup` (the way words and glyphs go on a deck). |
| `ui.widgets` | `LanguageItem` (flag + name of a language or profile). |
| `ui` | `LingoLLMCssStyles` - LingoLLM's CSS class names (the platform's are `CssStyles`). |

### `domain.model` - entities

| File | |
|---|---|
| `LanguageBoundEntity` | Mapped superclass of everything that belongs to a language profile (`language`). |
| `ImageAttachment` | Record of a loose attachment: resource uuid and caption. |
| `impl/Language` | A language profile of a user. |
| `impl/FreeChat`, `impl/FreeChatMessage` | A free conversation and its messages (a tree through `parent`). |
| `impl/Test`, `impl/TestQuestionGroup`, `impl/TestQuestion`, `impl/TestResult`, `impl/TestQuestionResult` | A test, its questions, an attempt at it and the answers of the attempt. |
| `impl/settings/UserSetting` | The per-user settings: the platform's `BaseUserSetting` plus `lastLanguage`. |

The base classes (`BaseEntity`, `OwnedEntity`, `ExtendableEntity`, `Setting`) and the platform's entities (`User`, `AI`,
`Resource`, `Usage`, `AppSettings`...) are the platform's. Every entity, the platform's too, is listed in
`src/main/webapp/config/persistence.xml`. See [Domain model](domain-model.md).

### `domain.repository` - data access

One interface and one JPA implementation (`impl/Jpa*Repository`) per entity, built on the platform's `ExtendableRepository`
(→ `LanguageBoundRepository` for language bound entities). The beans are defined in `services-config.xml`.

### `domain.service` - business logic

| Service | Responsible for |
|---|---|
| `LanguageBoundService` | CRUD of language bound entities, lookups restricted to the current user and a language profile. |
| `LanguageService`, `FreeChatService`, `FreeChatMessageService` | Language profiles, free chats and their messages. |
| `LanguageDefinitionService` | What the application knows about one learnable language (`getLanguage()`, language string schema, `createTest` / `createGaugeTest`). `BaseLanguageDefinitionService` is the base, one implementation per language in `impl/languages`; the `Japanese` / `German` / `Czech` UI autowires its own by `@Qualifier`. |
| `TestQuestionFactoryRegistry`, `TestQuestionGroupFactoryRegistry` | The `TestQuestionFactory`s and `TestQuestionGroupFactory`s (`domain.factories`) by class name. |
| `TestService`, `TestQuestionGroupService`, `TestQuestionService`, `TestResultService`, `TestQuestionResultService` | Tests, their questions, attempts and answers (deleting a test deletes the rest). |
| `impl/ChatTrashPolicy` | The platform's `TrashPolicy` for free chat messages: they can be deleted for good, their replies move to the parent. |
| `impl/PromptData` | The values of a prompt template (`TemplateData` over a map). |
| `structured/TestDefinitionSchemaGenerator` | The JSON schema of the questions a test asks the model for. |

### `domain.collections`, `loc`

| Package | |
|---|---|
| `domain.collections` | Enums: `Languages` (the learnable languages), `CEFR`, `TestType`, `TestVerdict`, `GradedBy`. |
| `loc` | `LL_L` (LingoLLM's text keys), `LingoLLMLocalizationBundleEN` (their English texts), `LingoLLMLocalizationImpl` (the `localization` bean; names LingoLLM's entities). The platform's keys are `L`. |

## Resources and configuration

| Path | |
|---|---|
| `src/main/resources/META-INF/spring/application-config.xml` | Root of the Spring configuration; imports the files below. |
| `.../spring/container-config.xml` | Localization, configuration, the session beans `sessionPoint`, `user` and `language`, application initializer. |
| `.../spring/datasources-config.xml` | Data source, Flyway, JPA, transaction manager. |
| `.../spring/services-config.xml` | The platform's repositories and services, then LingoLLM's. |
| `.../spring/extensions-config.xml` | OSGi and the extension service (not in the `test` profile). |
| `src/main/resources/META-INF/build-info/build-info.properties` | Name, id (`lingollm`), manual link and version of the application, read by the platform's `BuildInfo`. |
| `src/main/resources/migration/V1__initial.sql` | The Flyway migration: the platform's tables and LingoLLM's. |
| `src/main/resources/logback.xml` | Logging for development (IDE, `mvn jetty:run`) - `DEBUG`. |
| `src/main/resources-release/logback.xml` | Logging packaged into the WAR instead - `INFO` (see [Packaging & releases](packaging.md#the-war)). |
| `src/main/webapp/config/configuration.properties` | Application settings (saved logins). |
| `src/main/webapp/config/persistence.xml` | The persistence unit: list of entity classes, dialect, `hbm2ddl.auto=validate`. |

## Frontend (`src/main/frontend/`)

There is no hand-written frontend application - Vaadin generates it. The sources are `styles/shared-styles.css`, which
imports the platform's `platform-styles.css` (from the platform JAR, `generated/jar-resources/`) and adds LingoLLM's
classes (language flags, the grade and test views, furigana), and the modules of components that need their own
browser code: `kana-input.js` (`KanaInput`), `lingo-avatar.js` (`LingoAvatar`) with the tutor's Rive file
`avatars/tutor.riv` (made by `tools/tutor_avatar.py` from `lingollm/src/avatars/`).

Generated and ignored by Git: `src/main/frontend/generated/`, `src/main/frontend/index.html`, the development bundle
in `src/main/bundles/`, `node_modules/`, `package.json` and the Vite configuration.

## Desktop app (`src/desktop/`)

| Path | |
|---|---|
| `java/.../desktop/DesktopLauncher.java` | The launcher: options, Jetty base in `~/.lingollm/desktop`, starts Jetty in-process, browser, tray icon, single instance. JDK only. |
| `bin/lingollm`, `bin/lingollm.bat` | Start scripts of the portable folder (bundled runtime + JVM options + `LINGOLLM_JAVA_OPTS`). |

Built only by the `desktop` profile. See [Packaging & releases](packaging.md).

## Tests (`src/test/`)

Test classes mirror the areas they cover (paths relative to `src/test/java/com/github/enerccio/lingollm/`):

| Package | |
|---|---|
| `test` | `LingoLLMTestBase` - the platform's `PlatformTestBase` (Spring context, temp data folder, login helpers, `MockLLMServer`). |
| `crud` | CRUD tests for LingoLLM's entities, built on the platform's `OwnedCrudContract` / `ExtendableCrudContract`. |
| `cleanup` | The trash of free chat messages (`ChatTrashPolicy`). |
| `db` | `-Dreinitialize-with-sql`. |
| `instruct` | `PublicAPISignatureTest`: every method of LingoLLM's `@Extendable` classes declares its `@PublicAPI`. |
| `domain`, `domain.service` | Tests, their questions and the level gauging, the Japanese annotations. |
| `loc`, `ui` | LingoLLM's texts; language strings, furigana, the Jōyō list, the test rendering. |

`src/test/resources/META-INF/spring/test-application-config.xml` is the test variant of the Spring configuration.
See [Testing](testing.md).

## Build output (`lingollm/target/`)

| Path | |
|---|---|
| `lingollm-1.0.0.war`, `lingollm-1.0.0/` | The WAR and its exploded form. |
| `classes/`, `test-classes/` | Woven classes. |
| `surefire-reports/`, `test-home/` | Test reports and test data folders. |
| `desktop/` | Desktop distribution (with `-Pdesktop`). |

## Where to find...

| I want to change... | Look at |
|---|---|
| A text in the UI | `loc/LL_L.java` (key) and the text in `loc/LingoLLMLocalizationBundleEN.java`, or reuse a key of the platform's `L` |
| The language selector or the first-start flow | `ui/workspace/parts/LanguagePart.java`, `ui/dialogs/LanguageCreationDialog.java` |
| What a language shows | `ui/lang/languages/` (one class per language), `ui/workspace/LanguageUIBase.java` |
| A new learnable language | `domain/collections/Languages.java`, `ui/lang/`, a `LanguageDefinitionService` (class in `domain/service/impl/languages` extending `BaseLanguageDefinitionService`, bean in `services-config.xml`), `ENUM_LANGUAGE_*` keys in `LL_L` |
| An entity or the schema | the entity in `domain/model/impl/`, `V1__initial.sql`, `persistence.xml` - see [Database & migrations](database.md) |
| A new service | interface in `domain/service/`, implementation in `impl/`, a bean in `services-config.xml` |
| What an extension can hook into | classes annotated `@Extendable` in `ui/` (and the platform's) |
| Global styles | `src/main/frontend/styles/shared-styles.css` and `ui/LingoLLMCssStyles.java` |
| Login, users, AIs, backups, trash | the platform (`llm-vaadin-commons/`) |
| The desktop app | `src/desktop/java/.../DesktopLauncher.java`, the `desktop` profile in `pom.xml` |
