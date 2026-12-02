---
label: Architecture
order: 980
covers:
  - lingollm/src/main/java/com/github/enerccio/lingollm/LingoLLMConfiguration.java
  - lingollm/src/main/java/com/github/enerccio/lingollm/LingoLLMDatabase.java
  - lingollm/src/main/java/com/github/enerccio/lingollm/ui/main
  - lingollm/src/main/java/com/github/enerccio/lingollm/loc
  - lingollm/src/main/resources/META-INF/spring
  - lingollm/src/main/resources/META-INF/build-info
  - lingollm/src/main/webapp/config
---

# Architecture

LingoLLM is one Java web application running in one JVM. There is no separate frontend project and no external
database (the platform's HTTP API at `/api/v1`, with its OAuth device login at `/oauth`, is for other programs; the UI never uses it): the browser shows Vaadin components that live on the server, the components call Spring services,
and the services store everything in a single SQLite file. Calls to a model API run on background threads and push
their results to the browser. Extensions are OSGi bundles loaded into the same JVM.

LingoLLM is an application of **[LLM Vaadin Commons](https://enerccio.github.io/llm-vaadin-commons/)** (the git
submodule `llm-vaadin-commons`, package `com.github.enerccio.llm.commons`). The platform has users and logins, settings,
inference providers (AIs) and their limits, inference, prompt templates, resources, trash and cleanup, database backups,
extensions with `@Extendable` hooks, localization and the generic UI (login, administration, provider dialogs...). Its
[manual](https://enerccio.github.io/llm-vaadin-commons/) and [Javadoc](https://enerccio.github.io/llm-vaadin-commons/javadoc/)
describe all of that; this page describes what LingoLLM adds and how it is wired to the platform.

```mermaid
flowchart LR
    Browser["Browser<br/>(Vaadin client)"]
    subgraph JVM["Servlet container (Jetty 12 / Tomcat 11)"]
        direction TB
        UI["LingoLLM UI<br/>Main, workspace, language UIs"]
        PUI["Platform UI<br/>login, admin, AIs, trash"]
        Services["LingoLLM services<br/>languages, chats, tests"]
        PServices["Platform services<br/>users, AIs, inference, settings"]
        Repos["Repositories<br/>JPA / Hibernate"]
        OSGi["Apache Felix<br/>extension bundles"]
    end
    DB[("~/.lingollm/<br/>lingollm.sqlite")]
    LLM["Model API<br/>OpenAI-compatible, ..."]

    Browser <-- "HTTP + push WebSocket" --> UI
    UI --> PUI
    UI --> Services --> PServices
    Services --> Repos --> DB
    PServices --> Repos
    PServices -- "chat completions" --> LLM
    OSGi -- "decorators" --> UI
```

## The parts of LingoLLM

| Part | Where | What |
|---|---|---|
| Who the application is | `META-INF/build-info/build-info.properties` | `application-id=lingollm` (data folder `~/.lingollm`, cookie names, extension folder), name, manual link. Read by the platform's `BuildInfo`. |
| Configuration | `LingoLLMConfiguration` | The platform's `Configuration` with two development aids: `-Dreinitialize-with-sql` and `-Dlingollm-autologin` ([Database](database.md#reinitializing-for-development)). |
| Schema | `LingoLLMDatabase`, `migration/V1__initial.sql` | One migration with the platform's tables and LingoLLM's; `LingoLLMDatabase.SCHEMA` names the tables a database must have to be accepted as a restore. |
| Entities | `domain.model.impl` | `Language` (a language profile), `FreeChat`, `FreeChatMessage`, the tests (`Test`, `TestQuestionGroup`, `TestQuestion`, `TestResult`, `TestQuestionResult`), `UserSetting` (extends the platform's `BaseUserSetting`). |
| Services | `domain.service(.impl)` | `LanguageService`, `FreeChatService`, `FreeChatMessageService`, the test services, the language definitions (`LanguageDefinitionService` and its implementations), `ChatTrashPolicy`. |
| UI | `ui.main`, `ui.workspace`, `ui.lang`, `ui.dialogs`, `ui.components` | The route `Main`, the desktop and phone workspaces with their parts, the `LanguageUI` of every template, the language profile and test dialogs. |
| Texts | `loc.LL_L`, `loc.LingoLLMLocalizationBundleEN`, `loc.LingoLLMLocalizationImpl` | LingoLLM's keys on top of the platform's `L` ([Localization](#localization)). |
| Styles | `frontend/styles/shared-styles.css`, `ui.LingoLLMCssStyles` | LingoLLM's CSS classes; the stylesheet imports the platform's `platform-styles.css` first. |

## Spring wiring

The context is Spring XML (`src/main/resources/META-INF/spring`), as the platform asks of an application
([Getting started](https://enerccio.github.io/llm-vaadin-commons/getting-started/)):

| File | Defines |
|---|---|
| `application-config.xml` | Properties, annotation config, `@Configurable`, `@Async`/`@Scheduled`, AspectJ proxies; imports the files below. |
| `container-config.xml` | `localization` (`LingoLLMLocalizationImpl` with the platform's bundles and LingoLLM's texts), `configuration` (`LingoLLMConfiguration`), the session beans `sessionPoint`, `user` and `language`, the platform's `ApplicationInitializer`. |
| `datasources-config.xml` | The SQLite data source (`lingollm.sqlite`, `ReadWriteRoutingDataSource`), Flyway with `LingoLLMDatabase.SCHEMA`, the `EntityManagerFactory`, the `common` transaction manager. |
| `services-config.xml` | The platform's repositories and services (with `userSettingClass` = LingoLLM's `UserSetting`), `ChatTrashPolicy`, then LingoLLM's own repositories and services. |
| `extensions-config.xml` | `OsgiServiceImpl` and the extension service, in every profile but `test`. |

A new service or repository needs a bean in `services-config.xml`: the component scan doesn't pick up service
implementations. A new entity goes into `src/main/webapp/config/persistence.xml` (it lists the platform's entities too)
and into `V1__initial.sql`.

**UI classes** are created with `new`, annotated `@Configurable`, and get their `@Autowired` fields through AspectJ
compile-time weaving with the platform as aspect library ([AspectJ weaving](building.md#aspectj-weaving)).
`@Extendable` classes are woven at build time as well: the platform's `BuildTimeWeaver` runs in `process-classes`
(`weave-extendable` execution in the pom), so there is no agent at runtime.

**The current user** is the platform's session-scoped bean `user`. **The current language profile** is the
session-scoped bean `language` (type `Language`, defined like `user` in `container-config.xml`: only a reference with
id, uuid, template and name filled in), set by `LanguagePart`; `LanguageBoundServiceImpl` takes the language of a new
object from it ([Domain model](domain-model.md#the-language-of-the-session)).

## Startup

1. `ui/main/WebappApplicationInitializer` creates the Spring context from `application-config.xml`, registers the
   platform's listeners, configures the session cookie (`SessionCookie.configure`) and adds the platform's
   `HealthServlet` (`/health`).
2. `LingoLLMConfiguration` resolves the data folder (`~/.lingollm`, or `lingollm.data`) - after wiping it first when
   `-Dreinitialize-with-sql` is given.
3. Flyway migrates `classpath:migration`, Hibernate validates the entities against the schema.
4. Outside tests, `OsgiServiceImpl` starts Felix and loads the JARs of `~/.lingollm/extensions`.
5. `LingoLLMServlet` serves the UI; `AppShellConfig` sets push, the theme and `shared-styles.css`.

## User interface

```mermaid
flowchart TB
    Main["Main (route /)<br/>LoginCheckRoute of the platform"] --> WS["DesktopWorkspace / PhoneWorkspace"]
    WS --> LP["LanguagePart<br/>Learning"]
    WS --> UP["UserPart<br/>Settings"]
    WS --> AP["AIPart<br/>Inference Providers"]
    WS --> RP["ResourcesPart<br/>Resources"]
    WS --> TP["TrashPart<br/>Trash"]
    WS --> AdP["AdminPart<br/>Users, Backups, Cleanup, Resource Files,<br/>Jobs, GPUs, Update, Extensions"]
    LP --> LUI["LanguageUI<br/>(Japanese, German...)"]
    LP --> LCD["LanguageCreationDialog"]
```

- `Main` extends the platform's `LoginCheckRoute`: it shows the login (or the *create administrator* dialog on an empty
  installation), logs in a user from a saved login or `-Dlingollm-autologin`, and in `proceedWithLogin` sets the
  language of the interface and the theme from the user's settings, then shows the `DesktopWorkspace` or the
  `PhoneWorkspace` (both `Workspace`, which extends the platform's `BaseWorkspace`) with the build info footer.
- `LanguagePart` is the first tab: the selector of the language profiles above the `LanguageUI` of the selected
  profile's template. With no profile it opens `LanguageCreationDialog`, which can't be closed (the initial setup).
- The other parts wrap the platform's panels: the AI list and dialogs, resources, trash, users (with the platform's
  `PermissionsDialog` per user), backups, cleanup and extensions.

See [User interface](ui.md).

## Localization

UI texts are looked up through the platform's `Localization` bean by a `LocalizationKey`: the platform's keys are `L`
(`loc.getValue(L.LABEL_SAVE)`), LingoLLM's own are `LL_L` (`loc.getValue(LL_L.LABEL_LEARNING)`). The `localization`
bean is `LingoLLMLocalizationImpl` with the platform's bundles in `bundles` and LingoLLM's text bundles in `texts`
(`LingoLLMLocalizationBundleEN`, which must have a text for every `LL_L` key); it also names LingoLLM's entities for the
trash (`putDomainObject`). The names of the learnable languages and the CEFR levels are `LL_L` keys too
(`Languages.getLabel()`, `CEFR.getLabel()`).

How the language of a session is chosen, how a bundle falls back and how extensions add languages is the platform's:
see [Localization](https://enerccio.github.io/llm-vaadin-commons/localization/). Use a platform key when it has the same
English text; add an `LL_L` key only for a text the platform doesn't have.

## Files on disk

Everything is in `<user.home>/.lingollm/` (see also [The data folder](../user/administration/index.md#the-data-folder)):

| Path | |
|---|---|
| `lingollm.sqlite`, `-wal`, `-shm` | The database. |
| `secret.key` | Key for encrypted database values (API keys). |
| `db-backups/` | Database backups. |
| `data/<login>/` | Per-user files (resources, images). |
| `extensions/` | Extension JARs, their logs and verification reports. |
| `desktop/` | Desktop app only: the Jetty base and `logs/`. |

The platform's [Configuration](https://enerccio.github.io/llm-vaadin-commons/configuration/) page describes the folder
in detail.
