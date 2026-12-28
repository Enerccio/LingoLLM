---
label: User interface
order: 910
covers:
  - lingollm/src/main/java/com/github/enerccio/lingollm/ui
---

# User interface

LingoLLM's UI is written in Java with [Vaadin Flow](https://vaadin.com/docs/latest/flow) 25: the component tree
lives on the server, the browser renders it with Vaadin's web components (Lumo theme, dark color scheme) and sends
events back over HTTP and a push WebSocket. The hand-written frontend code is one CSS file and the frontend modules
of a few components (kana input, the tutor). This page
explains how the UI code is organized and the conventions to follow when you change it. The code is in `ui/`. The
generic parts (login, the dialogs of users, AIs and limits, the trash grid, the admin panels, `HTabSheet`,
`ConfirmDialog`, `Notification`, `UIUtils`...) are the platform's; see its
[User interface](https://enerccio.github.io/llm-vaadin-commons/ui/) page.

## Structure

```mermaid
flowchart TB
    subgraph routes["Route"]
        Main["Main  /"]
    end
    Main --> WS["Workspace<br/>DesktopWorkspace / PhoneWorkspace"]
    WS --> LP["LanguagePart - Learning"]
    WS --> UP["UserPart - Settings"]
    WS --> AP["AIPart - Inference Providers"]
    WS --> RP["ResourcesPart - Resources"]
    WS --> TP["TrashPart - Trash"]
    WS --> AdP["AdminPart"]
    LP --> LUI["LanguageUI<br/>(Japanese, German)"]
    LP --> LCD["LanguageCreationDialog"]
    AP --> AD["AIDialog (platform)"]
    AdP --> Users["Users tab<br/>UserDialog, PermissionsDialog (platform)"]
    AdP --> DB["DatabaseBackupPanel (platform)"]
    AdP --> Cl["CleanupPanel (platform)"]
    AdP --> Ext["Extensions tab"]
```

| Package | Contents |
|---|---|
| `ui.main` | `AppShellConfig`, `LingoLLMServlet`, `WebappApplicationInitializer`, `Main` (a `LoginCheckRoute` of the platform). |
| `ui.workspace` | `Workspace` (the platform's `BaseWorkspace`), `DesktopWorkspace`, `WorkspaceComponent` (a tab), `LanguageUI` / `LanguageUIBase` (a tab sheet of `LanguageUIComponent`s: `TodayComponent`, `LessonsComponent`, `TopicsComponent`, `StudyComponent`, `GradeUIComponent`, `TestsComponent`, `ExercisesComponent`, `FreeChatComponent`, `FictionComponent`, `TranslationsComponent`, `GrammarComponent`, `WordsComponent`, `NotesComponent`, `DecksComponent`, `StatisticsComponent`), `DeckItems`, `StudyCards` (the cards of a deck or of *All due cards* to study, also for `StudyApi`), `LoginStatistics`, `ModelChooser` (`choose(task)` also without a UI, for the HTTP API). |
| `ui.workspace.parts` | One class per tab (the admin panels are the platform's). |
| `ui.workspace.phone`, `.parts` | `PhoneWorkspace` and the phone specific tabs. |
| `ui.lang`, `ui.lang.languages` | The learnable languages: defaults, flags, one `LanguageUI` each. |
| `ui.dialogs` | `LanguageCreationDialog`, `TestGenerationDialog`, `TestDialog`, `LessonDialog`, `TopicDialog`, `TopicWriting`, `ChatDialog`, `GlyphDialog`, `GrammarDialog`, `WordDialog`, `DeckPickerDialog`, `AddToDeckDialog`, `StudyDialog`, `LanguageSettingsDialog`, `NoteDialog`, `StepProgressDialog`. |
| `ui.components` | `MessageImages`, `LanguageStringComponent`, `SrsBadge`, `DirectionGroup`. |
| `ui.widgets` | `LanguageItem`. |
| `ui` | `LingoLLMCssStyles`. |

## The shell, routes and login

- `AppShellConfig` (`AppShellConfigurator`) sets up the page once: `@Push`, Lumo stylesheet, `@ColorScheme(DARK)`,
  full-viewport body, `shared-styles.css`, page title, PWA metadata.
- `LingoLLMServlet` is the `VaadinServlet` mapped to `/*` (with `asyncSupported` for push).
- There is one route, `/` → `Main`, which extends the platform's `LoginCheckRoute`.

`LoginCheckRoute` runs in the route's constructor (`showLogin()`); the platform's
[Security](https://enerccio.github.io/llm-vaadin-commons/security/) page describes logins, saved logins and the
throttling of failed logins:

1. On an empty installation it opens `UserDialog` in *first time* mode (create the administrator) and reloads.
2. Otherwise it asks `authenticatedSessionUser()`, overridden by `Main`: the user already logged in this session (the
   page was reloaded, e.g. by the language selector), else the user of the start argument `-Dlingollm-autologin=<login>`
   (`LingoLLMConfiguration.AUTOLOGIN_PROPERTY`, desktop launcher option `--lingollm-autologin`) when it exists, is not
   deleted or locked and has **no password** (`Main.autologinUser`; with a password the login screen is shown). Then
   the platform tries the *Save login* cookies.
3. Otherwise it shows a `LoginOverlay` (`PermissiveLoginOverlay` - allows empty passwords to reach the server-side
   check) with the *Save login* checkbox.
   The check passes the client address to `UserService.authenticate`, which throttles failed logins per address.
4. After a successful login it calls `VaadinService.reinitializeSession` (new session id) and the subclass's
   `proceedWithLogin(login)`. `Main`'s fills the session-scoped `user` bean, registers the login with
   `SessionManager.userLoggedIn`, sets the language of the session and the theme (`ThemeSwitch.apply`) from the user's
   settings, builds the workspace, registers it (`sessionPoint.setWorkspace`), adds the `BuildInfoFooter` and calls
   `restoreAutosaved()`.

Logout deletes the cookies, closes the Vaadin session, invalidates the HTTP session and redirects to the context
root. Cookie names include the context path and the route class.

## Building blocks

### Classes that build components

Most UI classes are **not** Vaadin components themselves. They are plain classes with a `create()` method that builds
and returns the component tree, and keep references to the fields they need later:

```java
@Configurable
@Extendable
public class LanguagePart implements WorkspaceComponent {

    @Autowired
    private Localization loc;

    @Autowired
    private LanguageService languageService;

    private ComboBox<Language> languageCombo;

    @Override
    public Component create() throws Exception {
        VerticalLayout layout = new VerticalLayout();
        ...
        return layout;
    }

    @Override
    public void refresh() throws Exception { ... }
}
```

This shape is deliberate:

- **`@Configurable`** - the class is created with `new`, and the AspectJ-woven configurer injects its `@Autowired`
  fields (services, `Localization`, the session `User` and `Language`). See [AspectJ weaving](building.md#aspectj-weaving).
- **`@Extendable`** - the class is woven at build time (the platform's `BuildTimeWeaver`) so extensions can run code before and after any of its
  methods and read its local variables (see [Extensions](#extension-points)). Small methods with descriptive local
  variable names (`menu`, `toolbar`, `headerLayout`) are what make a class easy to extend.

Dialogs (`LanguageCreationDialog`, `TestDialog`, the platform's `AIDialog`...) extend Vaadin's `Dialog` but follow the same pattern:
construct, call `create()`, then `open()`.

### The workspace

`Workspace` is the interface of the top-level layout shown after login (`create`, `refresh`, `setNavigationLocked`,
`isNavigationLocked`, `getOnLogout`, `setOnLogout`). It extends the platform's `BaseWorkspace` (`Restorable`,
`LLMInteract`) with no-op `storeState`, `restoreState`, `autosave` and `restoreAutosaved`. `Main`, the parts, `ApplicationPoint` and `SessionInformation`
only depend on this interface. `DesktopWorkspace` is the implementation (`@Configurable`, `@Extendable`): it builds an
`HTabSheet` (tabs on the left, a footer with *Admin*, the language selector, *Change Password*, *Logout*) and creates all tab components up
front. Each tab is a `WorkspaceComponent`:

| Method | Called |
|---|---|
| `create()` | Once, when the workspace is built. |
| `refresh()` | To reload data (after login, after changes elsewhere). |
| `onTabSwitched()` | When the tab becomes active - parts reload their lists here. |
| `onTabClosed()` | When another tab is selected. |

`Workspace.setNavigationLocked(true)` disables the other tabs and the *Admin* and *Logout* buttons, so the user can't
leave the active tab. `UserPart` locks it while the settings have unsaved changes: it listens to every `HasValue`
in its layout (extension settings panels included) and unlocks on *Save*, *Discard Changes* or `refresh()`.

`Main.proceedWithLogin` picks `PhoneWorkspace` instead when the body of the page is narrower than 768 px
(`UIUtils.PHONE_MAX_WIDTH_PX`). The choice is made once per login: resizing or rotating the device
does not switch the workspace until the page is reloaded. `PhoneWorkspace` replaces the left-hand tab sheet with an
`AppLayout`: the parts are listed in a drawer whose footer holds the language selector, *Change Password* and *Logout*,
and the active part fills the screen. **There is no *Admin* button and no `AdminPart`** on a phone; the services still
check `AdminGuard.requireAdmin()` themselves. The user manual describes this in [Using LingoLLM on a
phone](../user/phone.md). `PhoneAIPart`, `PhoneTrashPart` and `PhoneSettingsPart` are phone specific; `LanguagePart` and
`ResourcesPart` are shared.

### The Learning tab and the language profiles

`LanguagePart` is the first tab. Its header is a `ComboBox<Language>` of the user's profiles (rendered by `LanguageItem`:
flag, name, note), a gear that opens `LanguageSettingsDialog(profile, onSaved, onDeleted)` (`openSettingsDialog`) and
a **+** button that opens `LanguageCreationDialog`. Below it is the component of the `LanguageUI`
that the template of the selected profile creates, `Languages.create(workspace)`.

- `refresh()` loads the profiles, selects the open one, or the one in `UserSetting.lastLanguage`, or the first; with no
  profile it clears the session language and opens `LanguageCreationDialog` with `setFirstTime(true)` once - the dialog
  has no cancel button and does not close on Esc or a click outside (the initial setup).
- `LanguageSettingsDialog` (package `ui.dialogs`) edits the name and note, `Language.model` (a `ComboBox<AI>` of
  `AIService.findAllForUser()`, stored as the uuid of the AI, empty for `null`; the placeholder names the user's default
  model), `Language.studyRepeatFailed` (a `Select`:
  default / yes / no), `studyNewCards` (an `IntegerField`, empty for the default) and for a Japanese profile
  `kanaInput` (a check box; on is stored as `null`) and `onyomiHiragana` (a check box; off is stored as `null`). Saved, `selectLanguage(saved, false)` updates the selector and the
  tabs. **Delete profile** (confirmed) calls `LanguageService.delete(profile, false)`, which soft-deletes everything of
  the profile; `profileDeleted` clears `UserSetting.lastLanguage` when it was that profile and refreshes, so another
  profile opens or `LanguageCreationDialog` asks for a new one.
- `selectLanguage(language, remember)` is the one place a profile is chosen. It fills the session-scoped `language`
  bean (`selectSessionLanguage`), optionally saves `UserSetting.lastLanguage`, and creates the `LanguageUI` if the
  profile changed (`onTabClosed` of the previous one first).
- Every selection change goes through the session bean, so services of language bound entities
  (`LanguageBoundServiceImpl.save`) put what the user creates into the selected profile.

A `LanguageUI` (`getIcon`, `getLanguage`, `setLanguage`, plus the `WorkspaceComponent` methods) is the screen set of one
language. `LanguageUIBase` supplies the plumbing (a tab per `LanguageUIComponent` of `createComponents()` in the platform's
`TabDock`, id = the simple class name of the component; detachable on a desktop, `TabDock(false)` on a `PhoneWorkspace`;
no tab is closable or minimizable); `Japanese`, `German` and `Czech`
extend it and are the place to add exercises (`Japanese` adds the Writing tab). A language with words or glyphs gives
them through `getGlyphScripts()`, `getDefaultGlyphs(script)` and `getDefaultWords()` (the static data, none by default;
`Japanese`: the kana, the Jōyō kanji and the JLPT words), which the Decks tab offers. To add a language: a constant in `Languages` (flag from `LanguageIcons`, defaults from
`LanguageDefaults`, the `LanguageUI` constructor, its label key), its `ENUM_LANGUAGE_*` key in `LL_L` and its text in
`LingoLLMLocalizationBundleEN`, and a `LanguageDefinitionService` bean.

### The grade test and the test dialog

`GradeUIComponent.takeGradeTest()` picks the AI with `ModelChooser` for `ModelTask.TESTS` (the first of the
session's profile's `getTaskModel(task)` and `model`, `UserSetting.getTaskModel(task)` and `defaultModel` the user can
use, else a fallback model the caller gives, else the only AI, or a `ListSelectDialog`; every caller names its
`ModelTask`: `CHAT` for free and lesson chats, `LESSONS`, `TESTS`, `GRADING` for every judging and grading, `STORIES`,
`GRAMMAR`), then `generate`: it opens the modal `TestGenerationDialog` (it blocks the rest of the UI; a progress
bar, "written / left" and **Stop Generation**) and calls `LanguageDefinitionService.createGaugeTest` (one request
for the whole test; `TestCallback.onProgress(done, total)` counts questions, 0 at the start and all when they are accepted, and moves the bar; the definition comes
from `LanguageUIBase.getDefinition()`). The callbacks run on a thread of the inference, so they go through `ui.access`
inside `InRequestScope`; a generation number makes the answer of a stopped generation harmless (a test that arrives after
the stop is deleted).

The test that was written is started with `TestResultService.start(test)`, which creates the `TestResult` at once
(`finished = false`), and opened in a `TestDialog(test, result)`. With a result the dialog records the answer of a question
when it is left (**Next**, **Previous**, the close button; `TestQuestionResultService.record` writes the first answer and
rewrites it when the learner goes back) and sets `finished` on **Finish**. A dialog opened on a result with answers puts
them back (`TestQuestionHandler.setAnswer`, the opposite of `getAnswer`) and starts at the first question without one. While
`TestResultService.findUnfinished(language, TestType.GRADE)` finds an attempt, `GradeUIComponent` shows **Continue Grade
Test** and **Discard Grade Test** (a hard delete of the test, which takes its attempts and answers with it) instead of
**Take Grade Test**; `TestDialog.setOnClose` makes it look again when the dialog is closed.

**Finish** (`TestDialog.setOnFinish`) judges the attempt as the lesson dialog does: the model is chosen with
`ModelChooser` (a grade test always needs it, `TestJudgingService.needsModel`) and a `TestGenerationDialog` titled
**Judging the answers** shows the request. The judged attempt goes to `GradeTestService.apply(language, result,
definition)`, which saves the level it shows as `Language.userGrade` and the impressions of the model as
`userGradeFineDetails`; `LanguageUIBase.gradeSaved` then updates the tabs and a `TestResultDialog` opens. When the newest
finished grade test (`TestResultService.findLatestFinished`) has no score (the judging failed or was stopped) **Evaluate
Grade Test** judges it again; when it has one, a line under the level shows `GradeTestService.evaluate` (the level and
the points by level) with **Show Result**, which opens the dialog again.

`TestResultDialog(test, result, evaluation)` (sized as `TestDialog.sizeForScreen(dialog)`) shows the level and the points
(the score for a test that is not a grade test, `evaluation` null) and the impressions, then a `test-result-item` per question: the verdict with the level of the question, the question
rendered by its handler with the learner's answer put back (`setAnswer`) and the element disabled, the learner's answer
and the correct one as text (`TestQuestionHandler.describeAnswer`, `getCorrectAnswerText`) and the explanation of the
model (`TestQuestionResult.feedback`, in a `test-result-explanation`).

The handlers never show what the learner picks from in the order the model wrote it (the model puts the correct choice
first, the parts of a sentence in order): `TestQuestionHandler.shuffledIndexes(size)` gives a random order other than the
stored one, used for the choices of `SingleChoiceHandler` / `MultipleChoiceHandler` (the values stay the stored indexes,
so the answers and their judging don't change) and the segments of `WordOrderQuestionHandler`.

`TestDialog` loads the questions (`TestQuestionService.findByTest`), makes a handler per question with the
`TestQuestionFactoryRegistry`, renders each once (`TestQuestionHandler.render()`; the handler keeps its inputs and
`getAnswer()` reads them) and shows one at a time with the output of `TestQuestionGroupHandler.render()` above it. An
**I don't know** check box disables the rendered question and the answer becomes `dontKnow`. The size is set from Java
(`sizeForScreen`: the whole screen when the body is narrower than 768 px, as for the choice of the workspace): in
Vaadin 25 the overlay is inside the shadow DOM of the dialog, so a style sheet rule can't size it.

`LanguageStringComponent` draws a `LanguageString`: the metadata of a kind with an `Annotator` (furigana as `ruby`)
over the text it covers. An `AnnotationFilter` hides annotations - `KanjiReadingHandler` hides the furigana over its
target kanji with `Furigana.hideOver`. The text goes into the DOM as text nodes, never as HTML.

Text the model writes in Markdown (chat answers, lesson and grammar explanations) has the readings it put in brackets
after Japanese words (`普段（ふだん）`, `起（お）きる`). `Furigana.bracketsToRuby` turns them into `<ruby>` before the
text goes to a `Markdown` component, whose sanitizer keeps `ruby`, `rt` and `rp`. The reading must be kana and fit the
word that ends at the bracket: a run of kanji, or kanji with okurigana whose kana are in the reading at their places
(`食べ物（たべもの）` gets た over 食 and もの over 物). The longest such word wins, so a particle stays outside. Other
brackets and code between backticks stay as they are. `ChatDialog` keeps the raw streamed text and converts all of it
on every chunk, so a reading shows as furigana once its closing bracket arrives.

An `AnnotationConcealer` draws an annotation covered instead (class `annotation-concealed`, the `rt` is transparent on a
grey field) until the learner clicks it (a DOM listener on the `ruby` removes the class). A component takes the concealer
of its UI when it is made (`LanguageStringComponent.setDefaultConcealer(ui, concealer)`, kept as component data of the
`UI`), so the handlers of the questions need not know about it. `LanguageUIBase.createAnnotationConcealer()` gives it
(null by default) and `updateAnnotationConcealer()` sets it on `create`, `refresh`, `onTabSwitched` and
`profileSaved`; `Japanese` returns `Furigana.concealBurned(burned kanji)` when the profile hides what is burned
(`JapaneseSettings.isHideBurned`): the furigana over a word is covered when all of its kanji are burned.

### The Writing tab (Japanese)

`Japanese.createComponents()` adds `WritingComponent` (package `ui.lang.languages.japanese`) after the tabs of the base:
a `TabSheet` with **Hiragana**, **Katakana** and **Kanji**. Each is a filter field over a CSS grid of `GlyphCard`s
(`glyph-cards`: `repeat(auto-fill, minmax(...))`, so as many cards fit in a row as the width allows; the kanji cards are
wider). The list is always the whole static data (`Kana.of(script)`, `Joyo.all()`), filtered by character, reading or
meaning; with the `SrsFilters` of the list set (`isActive`) the whole filtered list is merged with the stored glyphs
first and matched (`SrsFilters.matcher(language, GLYPH)`); `WritingComponent.PAGE_SIZE` (120) cards at a time are made from it, merged with the stored glyphs
(`GlyphService.withStored`), and **Show more** adds the next page (all the kana fit in the first). A card shows the
character, the condensed readings (a kana: the romanization; a kanji: the first two on and kun readings), for a kanji the
first meanings, and the SRS level as a badge coloured by its group of stages (`srs-apprentice`, `srs-guru`...); the
tooltip has all of it. A click or Enter opens `GlyphDialog` (reading, SRS level, for a kanji also on, kun, meanings and
words; **Reset to default** for a stored glyph). An unstored glyph has no id, so `Glyph.equals` compares the script and
the character instead (`BaseEntity` compares ids, which would make all the defaults equal). The kanji toolbar has a
`Select<KanjiOrder>` (**Sort by**) and a direction button: `KanjiOrder` (`JOYO`, `FREQUENCY`, `GRADE`, `JLPT`, `STROKES`,
`WANIKANI`) gives `comparator(descending, wanikani)` of the `KanjiDef`s (a key per order, missing values last in both
directions, ties by `Joyo.BY_FREQUENCY`; `WANIKANI` takes the positions of `JapaneseSettings.getWaniKaniKanjiOrder`,
which the WaniKani synchronization fills), and the list is sorted before it is paged. Both are view settings of the
kanji list (`order`, `descending`).

**Mass change** (next to the filter) turns on the selection mode of the list: every card shows a check box in its corner
(`GlyphCard.setSelectionMode`; a click on the card ticks it instead of opening the editor, the selected cards are
framed) and a bar shows how many are selected, **Select all** / **Select none** (the cards shown so far) and an SRS level
with **Set SRS level**, which calls `GlyphService.setSrsLevel(language, glyphs, level)` and loads the list again. The mode
stays on until the button is clicked again; the selection is dropped when the list is loaded again (filter, change).

**Random test** (next to it) opens a `RandomTestDialog` (`ui.dialogs`) over every glyph of the script as the learner
has it (`GlyphService.withStored` over all the defaults): a `CheckboxGroup<SrsLevel>`, a `DirectionGroup`, the days
since the last practice (`IntegerField`, empty for any) and the number of cards (`DEFAULT_COUNT` 20), repeat failed
(`StudyService.isRepeatFailedByDefault`). The static `candidates(items, levels, ways, days, now)` gives an
`SrsReview` per item and way (reverse only for reversible items) whose level that way is chosen and whose
`getLastReviewed(way)` is missing or older; `pick(cards, count, random)` shuffles and cuts them. **Start** opens a
`StudyDialog` with `setPractice(onFinished)`: no answer calls `StudyService.grade` / `undo`, and when the session is
finished `onFinished` gets `StudySession.failedCards()` (the cards whose first answer was fail, kept through undo);
**Failed cards** in the footer calls it again. It opens `RandomTestResultDialog`: the failed cards as `SrsBadge`
chips, **Lower their SRS level** (`lower()`, once: `StudyService.grade(..., FAIL)` each way, a default failed both ways
graded as the glyph stored by the first) and **Add to deck** (`AddToDeckDialog` with the failed glyphs,
`setInitialDirections` the tested ways; after adding, the defaults the deck stored are swapped for the stored glyphs
and the levels lowered).

The Kanji tab has the settings of the profile on top, kept in `Language.languageSpecificData` by `JapaneseSettings`:
**Hide the meanings and furigana of burned kanji** (`hideBurned`; the meanings on the cards of burned kanji show a hint until clicked, the click does not open the editor)
and the WaniKani API key (`wanikaniApiKey`, encrypted with `Configuration.encrypt`; never sent back to the browser, the
field only says that one is stored). **Synchronize with WaniKani** runs `WaniKaniService.synchronize` on a virtual thread
in `InRequestScope` and shows the result through `ui.access`. Meanwhile the modal `StepProgressDialog` (no button, closed
when the synchronization ends) shows the step that runs: the `SyncProgress` callback of the service reports each
`SyncStep` with the objects read so far, and every report is shown through `ui.access`.

The mass bar also has **Add to deck**: the `AddToDeckDialog` with the selected glyphs.

### The Tests tab

`TestsComponent` lists `TestHistoryService.findAttempts(language)`: every `TestResult` of the profile at a test that is
not deleted, newest first (`TestResultService.findAll`), as a `TestAttempt` with its `Test`, the number of questions and
the answers judged `CORRECT` / `PARTIAL`: kept on the `TestResult` by the judging (`questionCount`, `correctCount`,
`partialCount`), counted from the answers for an attempt judged before. The level of a grade test is `TestResult.level`
(evaluated for one without it); the evaluation for the dialog is made when **Show Result** is clicked. Columns: date, `TestType.getLabel()`, name, result (*Not finished*, *Not
judged*, the points; a judged grade test also its level), right answers, and **Show
Result**, enabled for judged attempts, which opens `TestResultDialog(test, result, evaluation)` (the evaluation is null for
other tests: the dialog then shows the score). The impressions of a grade test are the item details of its row, shown
from the start.

**Take new test** (above the table) writes a test of what the learner has practised: `newTest` warns
(`MSG_NOTHING_PRACTISED`) when `PracticeTestService.pick` is empty, else `ModelChooser`, a `TestGenerationDialog`
titled **Writing the test** and `PracticeTestService.create`; the saved test is opened at once (`take`: a
`TestDialog` over a new `TestResultService.start` attempt), and finishing it runs `grade` with the model of
`ModelTask.GRADING` (`ModelChooser` with the model that wrote the test as the fallback):
`TestJudgingService.judgeWithModel` (every answer graded and explained, the summary written), then the
`TestResultDialog`. The callbacks run through `ui.access` when the thread doesn't hold the session. The button of a
row at a `TestType.REGULAR` test is **Continue** while the attempt is unfinished (`take` with that attempt, the model
chosen when it is finished) and **Grade with AI** when it is finished but not judged (`grade`, model chosen first);
every other row has **Show Result**.

`TestResultDialog` offers **Grade with AI** (`canGradeWithAi`: a finished attempt, not at a grade test, without
`TestResult.aiSummary`): `ModelChooser`, a `TestGenerationDialog` titled **Judging the answers**, then
`TestJudgingService.judgeWithModel`; the callback (through `ui.access` when the thread doesn't hold the session) reloads
the attempt, refills the dialog (the summary is shown in place of the impressions) and calls `setOnGraded`, which the
Tests and Exercises tabs use to refresh.

`ExercisesComponent` (the tab **Exercises**, after Tests) is a `TreeGrid` over an
`AbstractBackEndHierarchicalDataProvider`. The top rows are the attempts: per lesson of
`LessonService.findNewestFirst` with a test (`findTest`) that has questions, every `TestResultService.findByTest`
attempt newest first, or one row without an attempt. A `Row` with `testQuestion == null` is such an attempt
(`attempt()`, `number` = the number of questions, which is the child count). Its children are loaded on the first
expand (`childrenOf`, cached until `refresh`): every question with the answer of
`TestQuestionResultService.findByTestResult`, the question text (`getInstructionsText()` and `getContextText()` of its
handler) and the answer text (`describeAnswer`). Columns: lesson (hierarchy column), date, number, level, question,
answer (*Not answered yet*, *I don't know*), verdict (an attempt's points or *Not finished* / *Not judged*; a question's
verdict with `TEXT_SUCCESS` / `TEXT_ERROR`), an icon when the model graded the attempt, and **Show Result** (judged
attempts) opening `TestResultDialog`. `refresh` keeps the expanded attempts expanded (by result id).

### The Notes tab

`NotesComponent` (after Words) lists `UserNoteService.findNewestFirst`, filtered by a `Select` of `NoteCategory` (empty
for all): title, category, `preview` (the text on one line, at most `PREVIEW_LENGTH` characters), a `Checkbox` that
saves `forLessonPlanner` at once (`setForLessonPlanner`), the date of the change and a delete button (to the trash).
**New note** and a click on a row open `NoteDialog(note, language, onChange)`: title (required), category, text,
**Send to the lesson planner**; Save, Delete (existing notes) and Cancel.

### The Grammar tab

`LanguageUIBase.createComponents()` adds `GrammarComponent` for every language, before the Decks tab: a filter
(pattern, reading, meaning; on a `ListDataProvider`), the `SrsFilters` and **New grammar point** over a `Grid<Grammar>` of all the grammar
points of the profile (`GrammarComponent.ORDER`: CEFR level, unknown last, then the pattern), or a hint when there are
none. A click on a row, or the button, opens `GrammarDialog` (package `ui.dialogs`): pattern (required, unique in the
profile through `GrammarService.isDuplicate`; the field shows the error), reading, meaning, CEFR level, SRS level,
explanation and examples (a `TextArea`, one per line). Saving loads an existing grammar point again first; **Delete**
asks and deletes softly. `refresh()` loads the list again (profile changed, tab entered, dialog saved). The grid is
multi-select: **Add to deck** (enabled while rows are checked) opens the `AddToDeckDialog` with them.
The Words grid gets the columns of the language from `LanguageUIBase.addWordColumns(grid)` (none by default;
`Japanese`: **WaniKani**, key `wanikani`, the level from `JapaneseWord.getWaniKani`, sorted by WaniKani's order).

A language adds controls to the toolbar through `LanguageUIBase.createGrammarTools(onChanged)` (a `ToolbarPart`:
`create()` once, `refresh()` on every `refresh()` of the tab; `null` by default). `Japanese` returns `BunproSyncPart`:
the Bunpro API key (`JapaneseSettings.bunproApiKey`, encrypted like the WaniKani key, never sent back) and **Synchronize
with Bunpro**, which runs `BunproService.synchronize` on a virtual thread with the `StepProgressDialog`, as the WaniKani
synchronization of the Writing tab does, and loads the grid again when it worked.

For a stored grammar point `GrammarDialog` lists the marked sentences under **Sentences for reviews**
(`GrammarSentenceView.sentence`: the parts of the target `TEXT_SEMIBOLD` `TEXT_PRIMARY`; hint, reading, cue,
alternatives and near misses in brackets; `GrammarSentenceView.translation` below; a remove button; **Save** stores the
list with `Grammar.setSentences` and the **Clue** field with `setClue`). **Add sentence** (a `Details` with a
`FormLayout`) appends a `GrammarSentence` written by hand when `isValid()` (alternatives separated by `;`). **Write with
AI** and **More sentences**: `ModelChooser`, a `TestGenerationDialog` titled **Writing the grammar point**, then
`GrammarWritingService.write(grammar, ai, explanation, callback)`; the callback (through `ui.access`) puts the new
explanation and clue into their fields and appends the new sentences.

**Write missing sentences** (toolbar of `GrammarComponent`): `withoutSentences()` (the profile's grammar points with no
sentences, in grid order), `ModelChooser`, then `GrammarWritingService.write` for each in turn (`explanation` when the
point has none) with a `TestGenerationDialog` (status and progress); a failure is logged and listed at the end, Stop
cancels the current request and the rest. **Write missing definitions** is the same run (`writeMissing(Missing)`:
`Missing.SENTENCES` / `DEFINITIONS` name what is lacking and the texts) over the points without an explanation, with
`explanation` always on. The **No definition** checkbox (view setting `noDefinition`) filters the grid to those points.

### The Words tab

`LanguageUIBase.createComponents()` adds `WordsComponent` for every language, after the Grammar tab. Its rows are
`DeckItems.words(owner)` (the defaults of `getDefaultWords()` with the stored words in their place, then the stored
words the defaults lack, e.g. from WaniKani), sorted by `WordsComponent.ORDER` (CEFR level, unknown last, then writing
and reading) in a multi-select `Grid<Word>` on a `ListDataProvider`: word, reading, meanings, level, `SrsBadge`, next
review, then the reverse level and next review; the word, level, SRS and next review columns sort. Filters: text
(writing, reading, any meaning), a CEFR `ComboBox`, the `SrsFilters` and **Only words I study** (either SRS level not
`NONE`).

`SrsFilters` (package `ui.components`, shared by the Words, Grammar and Writing tabs) is two `ComboBox`es: the
`SrsStage` (`NOT_LEARNED`, `APPRENTICE`, `GURU`, `MASTER`, `ENLIGHTENED`, `BURNED`; a word or glyph matches when either
way is in it, `NOT_LEARNED` only when neither way is learned) and the `ReviewAccuracy` (`NOT_REVIEWED`, `BELOW_50`,
`BELOW_75`, `BELOW_90`, `AT_LEAST_90` of `ReviewCounts.percentRight()`). `matcher(language, type)` reads
`ReviewRecordService.countByItem(language, type)` once (only when the accuracy is set; an unstored default has no
reviews) and returns the `Predicate<SrsEntity>` the tab adds to its own filter; `matcher(stage, accuracy, counts)` is
the same without the service, for the tests; `bind(view)` keeps both in a `ViewSettings` (`srsStage`, `rightAnswers`).

`ViewSettings` (package `ui.components`) keeps how a view was left in the profile: `Language.viewSettings` (an injected
`JsonObject`, `viewSettings_*` attributes) holds one JSON object per view key (`workspace`, `words`, `grammar`,
`writing`, `writing.hiragana` / `.katakana` / `.kanji`, `notes`, `statistics`, `tests`). A view makes one with
`new ViewSettings(owner::getLanguage, key)`, binds its controls (`text`, `bool`, `choice` of an enum by name, `integer`,
`value` with its own JSON mapping, `sort` of a `Grid` by column keys, `custom` for state it keeps itself and reports with
`changed(name, json)`), then calls `restore()` once the controls are built: each gets its stored value (one that no
longer fits, such as an enum constant that is gone, throws and is skipped). Value change listeners fire while
restoring; a view whose refresh is expensive skips it while `isRestoring()` and refreshes once after. Every later change
is stored at once with `LanguageService.saveViewSettings(profile, key, values)`, which loads the profile, sets the key
and saves it (other changes are kept) and sets it on the given object too. `LanguageUIBase.create` keeps the dock's
layout (`workspace.dock`, `TabDock.getLayout`, stored on every drag) and the tab each sheet shows (`workspace.tabs`,
`TabDock.storeState`, not stored while the profile has no level), restores both and then calls `updateTabs`; the
`workspace.tab` of older profiles (one simple class name) is still selected. A component gets `onEnter`/`onLeave` when
its sheet starts or stops showing it (several are entered at once when they sit in different sheets), and all visible
ones when the Learning tab is entered or left. **Add to
deck** (enabled while rows are checked) opens the `AddToDeckDialog` with them. A click, or **New word**, opens `WordDialog` (package `ui.dialogs`) with
the keys of the defaults: writing and reading are fixed for an existing word (they are its `getKey()`), required and
checked against the defaults and the stored words (`ERROR_WORD_EXISTS`) for a new one; meanings (comma list, as in
`GlyphDialog.split`), CEFR level and both SRS levels (`GlyphDialog.srsCombo`; the glyph dialog has both too). Saving loads a stored word again first and stores a default.
**Reset to default** (`WordService.reset`, hard delete) is offered for a stored word that has a default,
**Delete** (soft, asks first) for a word of the learner's own.

### The Today tab

`LanguageUIBase.createComponents()` adds the tabs in the order `TodayComponent`, `LessonsComponent`, `TopicsComponent`, `StudyComponent`,
`GradeUIComponent`, `TestsComponent`, `ExercisesComponent`, `FreeChatComponent`, `FictionComponent`, `TranslationsComponent`, `GrammarComponent`, `WordsComponent`, `NotesComponent`, `DecksComponent`,
`StatisticsComponent`; a language adds its own after them (Japanese: Writing). The first tab is selected, except while
the profile has no level: `updateTabs()` then disables every tab but the grade one (`TabDock.setTabsEnabled`, which
also freezes dragging) and selects it. Tabs reach each other
through `component(Class)` (the tab of the type, `null` when the language has none) and `show(Class)` (also selects it,
in whichever sheet it is, when it is enabled).

`TodayComponent` only reads; `refresh()` (also `onEnter`, and after a study session it started) rebuilds a `Scroller`
of `TODAY_SECTION`s (`LingoLLMCssStyles.TODAY*`):

- the next step, a large primary button: the `StudyComponent.batches()` batch with the most cards to review
  (`StudyCounts.review`, `StudyComponent.study(batch, StudySet.REVIEW, afterClose)`, `MSG_REVIEW_CARDS`), else the one
  with the most new items to learn (`StudySet.LEARN`, `MSG_LEARN_ITEMS`), else today's lesson to write or finish (`show(LessonsComponent.class)`,
  `LessonsComponent.open`), else **Practise my mistakes** (`LessonService.findMistakes`), else `MSG_ALL_DONE`; then,
  for the first unfinished topic whose step is a section or its exercises, `MSG_CONTINUE_TOPIC` (`show(TopicsComponent.class)`,
  `TopicsComponent.open`); under it the next review of the forecast;
- stat tiles (the `STAT_TILE` classes of the Statistics tab): the reviews due now and the new items to learn of
  `StudyComponent.allBatch()` (`StudyCounts.review` / `learn`; a click starts that session),
  `StatisticsService.streak`, the CEFR level (a click shows `GradeUIComponent`), lessons and SRS
  changes of `lastDays(language, 1)`;
- up to three decks to study (most reviews, then most new items first; **Learn new items** and **Review** each),
  today's and the last finished lesson, the mistakes, the three newest free chats
  (`FreeChatComponent.open`);
- the progress (`progress()`, rows of `Progress(kind, direction, groups)`) of the words, the glyphs of each script and
  the grammar from `DeckItems`, counted by SRS group (`group(level)`: the apprentice and guru stages together) with
  `srs-badge` chips, each way for reversible items (the reverse row once something is learned that way);
- the forecast of `DashboardService.forecast(language, now, 24)`: a `TODAY_FORECAST_BAR` per hour, its height the one
  inline style (computed), the hour and count as its title.

### The Lessons tab

`LessonsComponent` comes after the Today tab, and `StudyComponent` after it (see [The Study tab](#the-study-tab)). A box
(`SUBTLE_BOX`) shows today's lesson: **Write today's lesson** while there is none, else its title, **Open**, and once it
is finished **Extra lesson** (with either button, the optional `TextField` **Focus** is passed to `createLesson` as
`focus`), and when `LessonService.findMistakes` has some, their number and **Practise my mistakes**
(`createMistakesLesson`); below, a `Grid` of `LessonService.findNewestFirst` (day, kind, title, finished), a click
opens the lesson. Writing picks the model with `ModelChooser` (`ModelTask.LESSONS`), then calls `LessonGenerationService.createLesson` with `getDefaultWords()` of the language
and shows a `TestGenerationDialog` titled **Writing the lesson** (`setStatus` while the explanation is written, then the
progress of the exercises); the callbacks go through `ui.access` and a generation number as for the grade test, and a
lesson that arrives after **Stop Generation** is deleted. `NothingToLearnException` (only a practice or a lesson of mistakes; a daily lesson always has what the model chooses) becomes a warning. The three ways of
writing (`createLesson`, `createPractice` from the dialog, `createMistakesLesson`) share this through a small `Writer`
interface.

`LessonDialog` shows the explanation (Vaadin `Markdown`), the items with a **New** / **Review** badge (`srs-badge`), and
**Start the exercises** / **Continue the exercises** (the newest `TestResult` of the lesson's test while it is unfinished,
else `TestResultService.start`), which opens a `TestDialog`. Its `onFinish` judges the attempt: when
`TestJudgingService.needsModel` the model is chosen with `ModelChooser` and a `TestGenerationDialog` titled **Judging the
answers** shows the request (Stop cancels it), else it is judged at once; the callback runs directly when the thread
holds the session, through `ui.access` otherwise. The judged questions go to `LessonService.complete`, and the dialog
shows the items with **Right** / **Wrong** and the levels before and after, the score, the model's feedback and its
summary (`aiSummary`). `TestDialog.setOnGradeWithAi` adds **Grade with AI** next to **Finish** at the last question: the
dialog picks the model and judges with `judgeWithModel` (every answer goes to the model) instead of `judge`. A lesson
whose newest attempt is finished but not judged (the judging failed or was stopped) shows **Judge the answers**. A
finished lesson shows **Repeat the exercises** (a new `TestResult`; once judged, `complete` leaves the finished lesson
alone and the dialog shows the score as *Attempt n*) and **New exercises** (closes the dialog and calls the
`onPractise` consumer, `LessonsComponent.writePractice`). For a kind that doesn't `movesSrs()` the dialog says it is
practice and shows only **Right** / **Wrong**.

**Talk about it** (finished lessons) chooses the model with `ModelChooser` and opens a `ChatDialog` on
`LessonChatService.chatFor(lesson)`, the model named **Tutor**.

### The Topics tab

`TopicsComponent` comes after the Lessons tab. A box (`SUBTLE_BOX`) holds **New topic**: the `TextField` of what it is
about (required), an `IntegerField` **Lessons** (1 to `ComplexTopicService.MAX_LESSONS`, 3 by default) and **Plan the
topic**, which calls `TopicGenerationService.create` through `TopicWriting` and opens the topic when its first lesson is
written (or when it is planned but the lesson failed). Below, a `Grid` of `ComplexTopicService.findNewestFirst` (title,
lessons, status: finished, `MSG_TOPIC_STATUS_LESSON` / `_WAITING` / `_FAILED` from the step the learner is at); a click
opens the topic (`open`) as `UserSetting.topicView` says (`TopicView`: `BY_SCREEN`, the default, is guided when
`UIUtils.isPhone()`): `openGuided` (a `GuidedTopicDialog`) or `openClassic` (a `TopicDialog`), each given a callback to
open the other (`setOnClassicView`, `setOnGuidedView`), so the learner can switch at the same place. The choice is
**Topics open** in **Settings** (`UserPart`).

`TopicWriting` (in `ui.dialogs`) is what both use to have the model write: `ModelChooser` with `ModelTask.LESSONS`,
then a `TestGenerationDialog` titled **Writing the topic** (the status says the plan, for a long plan
`MSG_PLANNING_TOPIC_PROGRESS` and the progress of the lessons planned (`TopicCallback.onPlanProgress`), then
`MSG_WRITING_TOPIC_LESSON`;
the progress of the exercises; **Stop Generation** cancels), the callbacks run through `ui.access`, a failure is a
notification.

`TopicDialog` shows one step of `ComplexTopicService.steps` at a time (`show(index)`, never after the topic's `step`):
the position (`MSG_TOPIC_POSITION`), a `ProgressBar` (`ComplexTopicService.progress`: the steps done of all of them, a lesson not written yet counted as the average written one), **Plan of the topic** (a `Details` with the parts
and their goals, a check mark on finished lessons) and the step:

- `PART`: the section's title and its `Markdown` (furigana in brackets as ruby); **Continue** (the current step) calls
  `ComplexTopicService.advance`.
- `EXERCISES`: how many questions (`questionsOf`); the current step opens a `TestDialog` of the lesson's test in the
  attempt that goes on (`TestResultService.start` when there is none) with `setQuestions` (only the section's
  ordinals), `setPassage(title, text, false)` (the section's text, folded: the question comes first) and `setFinishesAttempt(finishesLesson)`: only the last exercises of a
  lesson finish the attempt. Finishing those has `LessonJudging` judge it (`TestJudgingService.judge`, a model
  chosen with `ModelTask.GRADING` when `needsModel`; a `TestGenerationDialog` while the model works) and complete the
  lesson (`LessonService.complete`); the others only advance. The button reads **Start the exercises**, **Continue the exercises** (an answer of the section is
  recorded) or **Judge the answers** (the attempt is finished, not judged). A lesson finished elsewhere shows its score.
- `REVIEW`: how many cards `ComplexTopicService.reviewCards` has (or that nothing is due, with **Continue**); the
  button opens a `StudyDialog` of a `StudySession` of them (repeating failed cards as the profile does), whose closing
  advances.
- `TRANSLATE`: the lesson's `Translation` (or that it was deleted, with **Continue**): the number of sentences, once
  graded the score and the summary; **Translate the sentences** / **Open** opens a `TranslationDialog`, which shows the
  step again when it changes; **Continue** once it is graded.
- `WAITING`: the lesson is not written yet; when it is written overnight (`Language.topicsOvernight`, `topicHour`) or
  that it is off, the topic's `error`, and **Write it now** (`TopicGenerationService.writeNext` through
  `TopicWriting`).
- `DONE`: the report (`ComplexTopic.getReport()`: the summary, **What went well** and **What to work on** as lists,
  **To repeat**, **Next** with **Plan this topic** when `setOnPlanNext` was given, which `TopicsComponent.open` does:
  it closes the dialog and fills the field of a new topic), **Write the report** / **Write it again**
  (`TopicWriting.start(ModelTask.GRADING, LABEL_WRITING_REPORT, ...)` with `TopicReportService.report`); then every
  lesson with the score of its newest judged attempt and the model's summary.

**Previous** and **Next** move what is shown back and forth up to the current step; **Delete the topic** deletes it
with its lessons (to the trash). `LanguageSettingsDialog` has **Write the next lessons overnight** and **From the hour**
under **Topics** (`Language.topicsOvernight`, null for on; `topicHour`, null for `DEFAULT_HOUR`), and **Reviews after
a lesson** and **Sentences to translate after a lesson** (`topicReviewCards`, `topicSentences`, null for the defaults).

`LessonJudging` (in `ui.dialogs`) judges a finished attempt and completes the lesson for both topic windows: `judge`
chooses the model when `needsModel`, tells its `Listener` `judgingWithModel` (the window shows that it works and offers
`stop`), and ends with `completed` or `ended` (stopped or failed; a failure is shown as a notification). Answers the
server judges itself are judged at once, on the calling thread. The callbacks of the model run through `ui.access` in
the user's request scope.

`GuidedTopicDialog` is the guided view: a dialog on the whole screen (`CssStyles.PHONE_DIALOG`, 100 %) with a header
(close, the `ProgressBar` of the topic, **Classic view**), a column (`GUIDED`) of the tutor (`LingoAvatar`) with her
speech bubble (`GUIDED_BUBBLE`, Markdown with furigana; she talks for a time from the length of the text) and the stage
of the step, and a footer with the feedback (`GUIDED_FEEDBACK`, `_RIGHT` / `_WRONG`) and two buttons, a big main one
and a second one; the classes are in `shared-styles.css`. It always shows the topic's current step, from its start,
and the progress bar moves within the step too (the share of the bubbles or questions done between
`ComplexTopicService.progress` of the step and of the next one):

- `PART`: `bubbles(title, text)` cuts the section at empty lines, a heading or a paragraph shorter than 60 characters
  joined with the next one and the title in bold in the first; **Continue** shows the next bubble, after the last
  it advances.
- `EXERCISES`: the section's questions (`questionsOf`) in the attempt that goes on (one started when there is none),
  from the first without a recorded answer; their handlers (`TestQuestionFactoryRegistry`) render one question at a
  time with its group above it. **Check** records the answer (`TestQuestionResultService.record`, as `TestDialog`
  does, so the classic window continues the same attempt) and disables the question, then says the verdict of
  `TestQuestionHandler.judge`: right (the tutor's `CORRECT`), wrong with `getCorrectAnswerText` (`WRONG`), partly
  right, or for a `null` verdict (the model judges it) that it is judged when the lesson ends, with a good answer; a
  wrong word order of a handler that `hasOtherCorrectAnswers` is said to be checked by the model then. No answer
  checks nothing (`MSG_GUIDED_NO_ANSWER`); **I don't know** records that. After the section's questions it advances;
  after the last ones of the lesson (`finishesLesson`) it finishes the attempt and has `LessonJudging` judge it, the
  tutor thinking (**Stop** while the model works). A finished lesson shows its score (the tutor celebrates from 80 %)
  and the model's summary, then every answer of the judged attempt that the model graded (`GradedBy.LLM`, not
  *I don't know*), in the order of the questions, a screen each: the question rendered read only with the answer
  set, the bubble with the verdict, `describeAnswer` and `getCorrectAnswerText` (unless right), the feedback sheet
  with the model's comment, the tutor's reaction;
  an attempt finished but not judged offers **Judge the answers**.
- `REVIEW`, `TRANSLATE`, `WAITING`: the tutor says what the classic window shows as text, and the main button does
  what its button does (a `StudyDialog`, a `TranslationDialog`, `TopicWriting`).
- `DONE`: she celebrates and the stage lists the lessons with their scores. With a report she says it in bubbles (the
  summary, **What went well**, **What to work on**, **To repeat**, **Next**, each only when it has something); the last
  has **Plan this topic** when `setOnPlanNext` was given (`TopicsComponent` gives both views the same callback) and
  the next topic is set, otherwise **Close**, and **Write it again**. Without a report the main button writes it
  (`TopicWriting` with `TopicReportService.report`).

### The Study tab

`StudyComponent` has an `IntegerField` **New cards per session** (`Language.studyNewCards`, saved at once; empty for
`StudyService.DEFAULT_NEW_CARDS`), then a grid whose first row is **All due cards**, a `Batch` over a `Deck` that is not
stored (`isAll()`): `StudyService.allCards(language, deckCards, now)`, the due items of the profile (`findDue`) and the
cards of all decks, each key once; it uses the profile's default of repeating failed cards. Then it shows every deck of
the profile as a `Batch`: its cards as `SrsReview`s (each card's item resolved by
`DeckItems.resolve`, in the card's direction; a card whose item the language no longer knows is left out) and
`StudyService.count(cards, now, newCards)` (`StudyCounts`: `review` and `learn`, what a session of each `StudySet`
takes now, by the clock of the statistics; the columns **Review** and **New**). A row has a `ComboBox<RepeatChoice>`
(*Default (yes/no)*, *Yes*, *No* → `Deck.repeatFailed` `null` / `true` / `false`, saved at once; the default shown is
`StudyService.isRepeatFailedByDefault(language)`), the order (`orderChoice`: a `Select<StudyOrder>` and, for
`MOST_NEEDED`, a `Select<StudyTieOrder>`, saved at once by `setOrder` into `Deck.studyOrder` / `studyTieOrder`, for
*All due cards* into the same attributes of the `Language`; `StudyCardOrder.of(deck|language)` reads them, `null` is
most needed / random) and the buttons **Learn new items** and **Review** (`StudySet.getLabel()`), each enabled while
its set has cards, which open a `StudyDialog` (titled *deck · set*) over
`StudyService.sessionCards(language, cards, now, newCardLimit(language), order, set)` (`studyCards` of the cards of the
set, `SrsReview.reviewed()`, with at most that many new ones) with a `StudySession` (`isRepeatFailed(deck)`; the `Random` of the gaps is
settable for the tests). `refresh()` runs again when the dialog closes.

`StudyDialog` (package `ui.dialogs`) shows the current card in a `study-card`: its kind and direction, the question
(`front`: the writing, or for a reverse card the reading and meanings; the first line `study-front`), a prompt, and for
a failed card coming again a hint. **Show answer** (space) adds the `study-back` (`back`: the reading and meanings, or
the writing; grammar adds its examples, and its explanation as `Markdown` in a `Popover` behind a **Definition** button, also in
the answer of a typed grammar review; `grammar-definition-popover` limits its size) and the four grade buttons (`study-grades`,
keys 1-4). `answer(grade)` asks the session; the first answer of a card calls `StudyService.grade` and puts the saved
item into the queue (`StudySession.replace`, so a default stored by the first grade is not stored again by its other
direction), a repeat changes nothing. The last answer is shown under the card (`before → after`); at the end the dialog
says how many cards were studied and failed. **Undo** (Ctrl+Z, enabled while `StudySession.canUndo()`) takes the newest
answer back: `StudySession.undo()` restores the queue, the failed cards and the counts as before it, and for a graded
answer `StudyService.undo` puts the level, next and last review of that way back (`SrsService.restore` with the
`SrsState` the session took before the answer).

A `Grammar` card with marked sentences (`getSentences()`) is a typed review instead: `showSentence` picks one with the
dialog's `Random` (settable for the tests) and shows `GrammarSentenceView.question(sentence, null, null)` (a
`study-blank` per part of the target, the cue in the first, the hint in brackets after the sentence), the hints and a
`TextField` with **Check** (Enter; **Show answer** and the grades are hidden, so 1-4 type). The hints (`hintArea`,
`renderHints`) have `HINT_LEVELS` (4) levels, `DEFAULT_HINT_LEVEL` 2, kept from card to card: 1 the bold words of the
translation (`translationHint`), 2 the translation (`translation`, bold parts highlighted), 3 also the clue of the
grammar point (its meaning when it has none); `nextHint()` (the lightbulb **Hint** button, whose text shows the level as
dots, or Space in the empty field: a `keydown` DOM listener filtered on `event.key === ' ' && !event.target.value`,
`preventDefault`) goes one up, after 3 to 0. `check()` compares with `GrammarSentence.matches` (the parts joined by a
space, with or without it; NFKC, case, spaces and punctuation around ignored; the reading and the alternatives too; in
a profile with kana input also the answer through `RomajiKana.toKana(answer, false)`):
- right: `fillQuestion` puts the answer in the blank (`study-blank-filled text-success`; the cue moves above the
  sentence), the back shows the sentence with the target highlighted, the reading, the pattern and the explanation, and
  the grades without Fail; the suggested one (`NORMAL`, `HARD` after a wrong try) has the focus, so Enter takes it;
- a near miss (`GrammarSentence.nearMiss`): its nudge (or `MSG_STUDY_NEAR_MISS`) in `text-warning`, the answer in the
  blank in that color; nothing counts, the learner tries again;
- wrong: `MSG_STUDY_WRONG_RETRY` in red, the answer stays in the field and in the blank (`text-danger`); the same wrong
  answer checked again shows the back and **Next** (focused, Enter) calls `answer(FAIL)`.

**Kana input** (`ui.lang.languages.japanese`): `KanaInput.apply(field[, profile])` marks a `TextField` / `TextArea`
with the attribute `kana-input` and the property `kanaTable` (`RomajiKana.tableJson()`); the frontend module
`kana-input.js` (`@JsModule` on `KanaInput`, no npm package) binds every such field: on `input` (not while composing)
it converts with the same rules as `RomajiKana.toKana(text, true)` (a romaji at the end that may still grow stays), on
`change` and Enter with `false`, keeps the caret counted from the end and fires `input` again. `KanaInput.isOn(profile)`:
a Japanese profile whose `kanaInput` is not `false`. Used by `StudyDialog` and `WritingQuestionHandler`. The rules live
twice (Java and the script); `RomajiKanaTest` holds the cases.

`UserPart` has the tabs General, Prompts, API keys and Extensions. General has the default of repeating failed cards
(`UserSetting.studyRepeatFailed`, a check box saved with the other settings). Prompts has a `Select<Languages>` and a
`TextAreaPopoverComponent` per `LanguagePrompt` (`ui.lang`: the prompts of `LanguageDefaults` with their labels and
the variables they get, shown as the helper text): the built-in prompt is the placeholder and the popover
(`TemplateHints`), the texts of every language are kept while the language changes (`editedPrompts`) and saved into
`UserSetting.languagePrompts` (JSON by `Languages` name, blank texts left out). API keys is the platform's
`ApiKeysView`; `WebappApplicationInitializer` maps the platform's `ApiServlet` to `/api/*`.

`AdminPart` has Users, Database Backups, Cleanup, then the platform's panels Resource Files
(`ResourceGarbagePanel`), Jobs (`JobsPanel`, with the live page `/jobs`, `LingoLLMJobsView` over the platform's
`JobsView`), GPUs (`GpuPanel`) and Update (`UpdatePanel`), then Extensions.

### Chats

`ChatDialog(chat, ai, title, partner)` shows a `FreeChat`: the messages in a `Scroller` (`chat-messages`; each a
`chat-message` bubble, `chat-message-learner` at the right as plain text, `chat-message-tutor` at the left as
`Markdown`, named by the `partner` key), a status line while the model writes, and a `TextArea` with **Send**
(Ctrl+Enter). It calls `FreeChatService.reply`: with no text when it opens on a chat whose last word isn't the model's
(the model begins, or answers a message whose answer failed), the chunks are collected and the whole text so far is
set on the `Markdown` of a new bubble (through `ui.access`, or directly when the thread holds the session), `onReply`
sets the saved text, and a failed or cancelled answer removes the half-written bubble. Closing the dialog cancels the
answer.

Images: for a multimodal AI (`AI.isMultimodal`) an `Upload` (`chat-upload`: its `PICTURE` button only, no drop area or
file list; PNG, JPEG, GIF, WebP up to `ResourceService.MAX_IMAGE_BYTES`) next to **Send** stores each file with
`ResourceService.uploadImage` and keeps it as an `ImageAttachment` of the next message, shown above the text area
(`chat-pending-images` / `chat-pending-image`, a 96 px `MessageImages.figure` with a remove button that deletes the
resource). **Send** passes them to `reply(chat, ai, text, images, callback)`; a message may be only images. A
learner's bubble shows its images with `MessageImages`. Images not sent when the dialog closes are deleted (to the
trash). An AI that takes no images gets no upload; a chat that has images still shows them.

The prompts of both chats ask the model to begin an answer to a mistake with a paragraph that starts with
`Correction:` and an empty line after it. `TutorReply.parse(answer, complete)` splits it off (up to the first blank
line, else the first line; an answer that is only a correction stays whole); while the answer is written, a correction
that has not ended is held back (`complete` false). The bubble shows the rest, and the correction goes over the
learner's message before it: an inline button (`chat-correction`, `EXCLAMATION_CIRCLE_O`, tooltip *Correction*) with
a `Popover` (`chat-correction-popover`) holding the correction as `Markdown`. A cancelled answer takes its correction
away again. An answer with no learner's message before it keeps its correction in the text. Help the learner asked
for is not a correction and stays in the answer.

`FreeChatComponent` (the Free chat tab) lists `FreeChatService.findFreeNewestFirst` in a `Grid` (created, topic
(`FreeChat.nameOrTopic()`: the `title` the learner gave it, else `prompt`, else *Chosen by your partner*), a pen that
asks for the name with `TextInputDialog` and calls `FreeChatService.rename` (empty takes the name away), a bin with
`ConfirmDialog` that deletes the chat to the trash). The Today tab's recent chats show `nameOrTopic()` too.
**New chat** asks for the topic with the platform's `TextInputDialog` (empty allowed), then the model
(`ModelChooser`), makes the chat with `createFreeChat(language, topic, getDefaultWords())` and opens it; a click on a
row chooses the model and opens it. The model is named **Partner**.

### The Fiction tab

`LanguageUIBase.createComponents()` adds `FictionComponent` for every language, after the Free chat tab: a plot
(`TextArea`, required), a level (`Select<CEFR>`, the profile's grade by default) and **Write a story**, over a `Grid` of
`StoryService.findNewestFirst` (title, level, created), or a hint when there are none. The button chooses the model
(`ModelChooser`) and starts `StoryWritingService.write` with a `TestGenerationDialog` (Stop cancels): it says the story
is written, then shows the progress of the questions (`onStoryWritten`, `onProgress`); `onStory` opens the story. A
failure says whether the story or only its questions failed (the story is saved then). A click on a row opens
`StoryDialog` (package `ui.dialogs`): the plot, the text (`Markdown` of `Furigana.bracketsToRuby`), the translation in a
`Details`, the score of the newest judged attempt, and **Delete**, **Close**, **Result** (the newest judged attempt in
`TestResultDialog`) and **Answer the questions** / **Write the questions**. Answering opens the `TestDialog` with
`setPassage(title, markdown)`, a folding panel with the story above the questions; a finished attempt is judged by
`TestJudgingService.judge` (a model chosen first when written answers need one) and opens in `TestResultDialog`. An
attempt answered but not judged is judged on the next click. **Write the questions** closes the dialog and runs
`StoryWritingService.writeQuestions` from the tab.

### The Translations tab

`LanguageUIBase.createComponents()` adds `TranslationsComponent` for every language, after the Fiction tab: a topic
(`TextField`, required), a level (`Select<CEFR>`, the profile's grade by default), the number of sentences
(`IntegerField`, `TranslationExerciseService.MIN_SENTENCES` to `MAX_SENTENCES`, 1 to 30, `DEFAULT_SENTENCES` 10) and
**Write the sentences**, over a `Grid` of `TranslationService.findNewestFirst` (topic, sentences, progress: *n of m
translated* or the score once graded, level, created), or a hint when there are none. The button chooses the model of
`ModelTask.TESTS` and starts `TranslationExerciseService.write` with a `TestGenerationDialog` (Stop cancels); the
written exercise opens. A click on a row opens `TranslationDialog` (package `ui.dialogs`). Not graded: *Sentence n of
m*, the English sentence (`STUDY_FRONT`), a `TextArea` for the translation (kana input in a Japanese profile,
`KanaInput.apply`), **Previous** / **Next** (Enter in the field), and **Delete**, **Save and close** and **Finish** in
the footer. It opens at the first sentence without an answer; moving to another sentence, **Save and close** and
closing the dialog (Esc, outside click: `addDialogCloseActionListener`) save the answers with
`TranslationService.saveAnswers`. **Finish** with sentences left goes to the first one; else it chooses the model of
`ModelTask.GRADING` and runs `TranslationExerciseService.grade`, then shows the graded exercise: the score
(`MSG_LESSON_SCORE`), the summary and per sentence the verdict, the English, the answer, the correction, the good
translation and the explanation (the classes of `TestResultDialog`).

**Help with the selection** (under the sentence, not graded only) reads what is selected in the English sentence with
`JavascriptLibrary.getSelectionContext` (the browser's selection, at most `MAX_HELP_PART` characters; nothing selected
warns), chooses the model of `ModelTask.GRADING` the first time (the dialog keeps it) and runs
`TranslationExerciseService.help`, with the button disabled while it runs and the request cancelled when the dialog
closes. The `TranslationHelp`s of the sentence shown are listed under it (*Help you asked for*, the part, how it is
said and the note, the classes of the explanation); the graded view repeats them per sentence.

**Ask about it** (a button in the heading of every graded sentence) chooses the model of `ModelTask.GRADING` (the dialog
keeps the one chosen for the help too) and opens `TranslationChatDialog`: a window of chat bubbles in the classes of
`ChatDialog` (the model's answer is streamed into a `Markdown`, readings in brackets as ruby), a `TextArea` (Ctrl+Enter
sends) and a note that the chat is temporary. Nothing is saved: the dialog keeps the `TranslationExerciseService.Turn`s
and sends them with the next question, closing it cancels an answer on its way; a failed answer gives the question back
to the field.

In a Japanese profile what the model wrote (the help, `sample`, `correction`, `explanation`) has its readings in
brackets, as in stories; `TranslationDialog.written` turns them into a `LanguageString`
(`Furigana.fromBrackets`: the text without the brackets, furigana over each run of kanji) in a
`LanguageStringComponent`, which takes the UI's concealer (`Furigana.concealBurned`, set by `Japanese` when the profile
hides burned kanji) so a click shows a covered reading. The learner's own answer is shown as typed.

### The Statistics tab

`LanguageUIBase.createComponents()` adds `StatisticsComponent` for every language, after the Decks tab: a period
(`ComboBox` of 7, 30, 90, 365 days, default 30), tiles (`stat-tiles` / `stat-tile` / `stat-value` / `stat-label`) with
the days active, `StatisticsService.loginStreak`, the logins, lessons and SRS changes of the period, the reviews and
the share of right answers (`ReviewRecordService.count` over the days of the period, `-` without reviews; the answers
given in the app), two more for the practice on WaniKani and Bunpro (`count(..., true)`, only when there is some), and
a `Grid` of the
active days of `StatisticsService.lastDays`, newest first. The SRS columns (words, one per `getGlyphScripts()` of the
language, grammar) are joined under a header row and made once in `create()`.

Logins are counted by `LanguagePart.selectLanguage` through `LoginStatistics.record`: once per Vaadin session, profile
and day (a set in a session attribute), so switching profiles or reloading does not count again.

### The Decks tab

`LanguageUIBase.createComponents()` adds `DecksComponent` for every language. It has two views in one layout: the list
of the decks of the profile (a `Grid<Deck>` with the number of cards from `DeckCardService.countByDeck`, rename and
delete buttons whose clicks do not reach the row; a click on a row opens the deck), and an open deck (**All decks**,
its name, **Rename**, **Add words** / **Add characters** when the language has words / glyph scripts, **Add grammar**,
a **Direction** filter, **Remove selected**, and a `Grid<DeckItem>` of its cards with their direction and a remove
button). The card grid is multi-select with `RangeSelection` (`ui.components`: Shift-click on a checkbox selects or
deselects the rows from the last one clicked, in the shown order, from the `item-toggle` events; drag select is on;
also used by the Words and Grammar tabs and `DeckPickerDialog`), every column sorts (direction: grammar, forward,
reverse; SRS level by stage), its items are a `ListDataProvider` the direction filter filters (selected rows it hides
are deselected), and removing (`removeCards`, `DeckCardService.removeCards`, after a `ConfirmDialog` for the
selection) takes the cards out of that provider instead of building the view again, so the scroll position stays. **New deck** is the platform's `TextInputDialog`, deleting asks
with `ConfirmDialog` and deletes softly (the cards go with the deck); removing a card deletes it hard (it is only a link).
`refresh()` (profile changed, tab entered) shows the open deck again, or the list when the profile is another one.

`DeckItems` gives the words and glyphs as the learner has them: the defaults of the language with the stored ones by
key in their place and the stored ones without a default (WaniKani's extra words) after them (`words`, `glyphs`; one
`findAllForUser` per kind, no paging: a few thousand rows), and `resolve(owner, cards)` the items of the cards of a deck
in their order (a card whose item is unknown shows what the card says; `grammar` gives the grammar points). A `DeckItem`
is a `Word`, a `Glyph` or a `Grammar` with its card; `direction()` is the way of the card, `level()` the SRS level of
that way (of a copy, `isCopy()`, the card's own; the Decks grid adds *own progress* to its type), `newCard(direction)` makes a card. `DeckPickerDialog` (package `ui.dialogs`) is the picker: a filter (text,
reading, meanings) and, for words and glyphs, a `DirectionGroup` (`ui.components`: forward, reverse or both, with a
hint that WaniKani tracks only forward) over a multi-select `Grid` on a `ListDataProvider`, whose rows load lazily;
**Add selected** passes the picked items in list order and the directions to `DeckCardService.addItems`. The open
deck offers only what it does not have both ways.

`AddToDeckDialog` (package `ui.dialogs`) adds what the tabs Words, Grammar and Writing selected: a `ComboBox<Deck>` of
the decks of the profile that takes a custom value as the name of a new deck, and the `DirectionGroup` when an item is
reversible (`setInitialDirections` before `create()`, `getDirections()`), and the check box **Copies with their own
progress**; `addTo(deck, newName, directions, copies)` makes the deck when needed and calls `DeckCardService.addItems`
(`addTo(deck, newName, directions)` adds linked cards). The text of a card uses `deck-card-text`,
the SRS level is the `SrsBadge` component (`ui.components`, also used by `GlyphCard`).

### The tutor (`LingoAvatar`)

`ui.components.LingoAvatar` is the tutor, an animated character of the guided view of a topic
(`GuidedTopicDialog`): the web component
`<lingo-avatar>` (`src/main/frontend/lingo-avatar.js`) draws the Rive file `src/main/frontend/avatars/tutor.riv` with
Rive's low-level web runtime (`@rive-app/canvas-advanced`, an `@NpmPackage` of the class). The server only sets
properties:

| Java | Property | |
|---|---|---|
| `setState(State)` | `state` | `IDLE` (breathing, blinking, looking around a little), `TALKING`, `THINKING` (eyes on her phone, while the model works) |
| `talk(seconds)` | `talk` | talks for that long (a speech bubble), then goes on with her state; `"<seconds> <n>"` |
| `react(Reaction)` | `reaction` | `CORRECT` (smile, nods), `WRONG` (worried brows, shakes her head), `CELEBRATE`; played once, as `"<name> <n>"` with a counter so the same reaction plays twice in a row |
| `look(x, y)` | `lookX`, `lookY` | where she looks, -1..1 each, 0 0 at the learner |

The file has no state machine the page uses: the script mixes the file's animations itself every frame. `idle` plays
always, `speeking` (lips and the letters she speaks) while talking and `big-smile` in the happy reactions, each with an
eased weight; the timelines `head-LR`/`head-TB`, `eyebrows-LR`/`eyebrows-TB` and `puplis-LR`/`puplis-TB` are set to a
point as a joystick would set them (time `(value + 1) / 2` of their one second) and eased towards the targets of the
state, the reaction and `look`. The page draws only while the element is on screen and with
`prefers-reduced-motion` she moves less.

`tutor.riv` is made from the community file in `lingollm/src/avatars/` (credits and license in its `README.md` and on
the manual's Credits page) by `tools/tutor_avatar.py`: it hides the demo's play/pause buttons, makes the background
transparent and points the joysticks of the head and the brows to an empty timeline, so the page owns those timelines;
`--accent '#rrggbb'` recolours the sweater. The script reads and writes the `.riv` binary format itself (the field types
of the properties are a table taken from Rive's MIT runtime) and `--dump FILE.riv` lists the artboards, objects and
animations of any Rive file.

### Platform widgets and dialogs

The lists, grids and dialogs that are not about learning come from the platform: `BackendTableProviderBase` (lazy
grids over ids), `HTabSheet`, `LanguageSelector` (language of the **interface**), `ThemeSwitch` (light or
dark theme, beside it in the footers), `TextAreaPopoverComponent`, `ResizableTextArea`, `TrashGrid` / `PhoneTrashGrid` (the trash; free chat messages can be deleted for good through
`ChatTrashPolicy`), `Notification`, `ConfirmDialog`, `TextInputDialog`, `ListSelectDialog`, `ErrorDialog`, `AIDialog`,
`AILimitsDialog`, `UsageDialog`, `UserDialog`, `PermissionsDialog`, `ExtensionLogDialog`. LingoLLM's own widget is
`LanguageItem`: `create(loc, template)` / `create(loc, profile)` is the flag with the name (and the note),
`label(loc, profile)` the text of a profile.

## Conventions

### Text

Never hard-code user-visible text. Use a key of the platform's `L` when it has the English text you need
(`loc.getValue(L.LABEL_SAVE)`); otherwise add a key to `loc/LL_L.java` (at the end of its prefix group) and its text to
`LingoLLMLocalizationBundleEN`, and use `loc.getValue(LL_L.KEY)`. Methods that take a text key take a
`LocalizationKey`, which both enums implement. The name of a kind of entity is `loc.localizeDomainObject(entityClass)`;
a new LingoLLM entity needs a `putDomainObject` in `LingoLLMLocalizationImpl`. The texts are in the language of the
user's session, so never keep a text in a field that outlives the page or the request
([Localization](architecture.md#localization)).

### Errors

Wrap event handlers in `try`/`catch` and report unexpected exceptions with
`UIUtils.internalServerError(loc, e)` - it logs the exception and opens an `ErrorDialog` with the stack trace.
Expected problems (validation, missing configuration) are shown with `Notification.error(...)` or a message next to
the field; `UIUtils.showValidationErrors(loc, e)` formats a binder's `ValidationException`. Failures of a request to the
model API (`InferenceException`: wrong key, wrong URL, timeout...) go through `UIUtils.inferenceError(loc, e)`, which
shows the localized cause (`InferenceErrors`) as a notification and falls back to `internalServerError` for anything
else. `AIPart` / `PhoneAIPart` list the user's AIs and the shared ones with the platform's dialogs; the add button is
shown only when `AIService.canCreate()` (administrators, and users with the `CREATE_AI` permission), as is the clone
button of an own AI (`cloneModel`: a `TextInputDialog` for the name, `AIService.cloneAI`, then an `AIDialog` on the
copy). The services refuse the same things themselves.

### Saving

Forms either save automatically (value change listeners call an `autosave()` method of the part, guarded so that
loading values into the fields doesn't trigger a save) or have an explicit *Save*, as the *Settings* tab does.
`LanguageCreationDialog` saves on *OK*. Entities held by the UI are detached copies - reload them through the service
before changing them, and keep the object returned by `save`.

### Background work and push

Vaadin component state may only be touched on a thread holding the session lock. The rules:

- Long work (requests to a model, backups, imports) runs on another thread; the UI thread returns immediately.
- Updates from that thread go through `ui.access(() -> ...)`, with the `UI` captured on the UI thread
  (`UI.getCurrent()` is `null` elsewhere). `UIPushGuard.push(ui)` sends them right away.
- Service calls on that thread need the user's request scope - capture `ThreadCopyRequestAttributes.create()` on the
  UI thread (it returns `RequestAttributes`) and wrap the work in `InRequestScope` (see
  [The current user](services.md#the-current-user)).

### Browser-side code

Prefer Java components. When the browser has to do something (scroll positions, element sizes, the clipboard), use a
static method of the platform's `ui.JavascriptLibrary` - UI classes don't call `executeJs` themselves. Extensions keep
their own scripts. A component that needs its own browser code is a web component or attribute behaviour in a
frontend module of its class (`@JsModule`, as `KanaInput` with `kana-input.js` and `LingoAvatar` with
`lingo-avatar.js`) that the server drives through element properties and attributes only.

### Styles

`src/main/frontend/styles/shared-styles.css` (imported by `AppShellConfig`) first imports the platform's
`platform-styles.css` (the loading indicator, Markdown wrapping, utility classes such as `.text-secondary`,
`.hint-text`, `.min-width-0`, with constants in the platform's `CssStyles`), then holds LingoLLM's own classes (language
flags, the grade and test views, furigana) with constants of the same name in `ui/LingoLLMCssStyles`. Apply them with
`addClassName(...)` and don't use inline styles (`getStyle().set(...)`) except for a value computed at runtime. Use
Lumo variables (`var(--lumo-...)`) in the rules. Reuse a class before adding one; a class only one plugin uses stays in
that plugin (`ExtensionHasCss`).

## Extension points

Every class annotated `@Extendable` can be extended by plugins: a decorator registered for a class and method name
runs before and after that method and can read its arguments and local variables. The UI classes that are
`@Extendable`:

| Area | Classes |
|---|---|
| Workspace | `DesktopWorkspace`, `PhoneWorkspace`, `LanguagePart`, `UserPart`, `AIPart`, `ResourcesPart`, `TrashPart`, `AdminPart`, `PhoneAIPart`, `PhoneSettingsPart`, `PhoneTrashPart` |
| Components | `MessageImages` |
| Routes | `Main` (`proceedWithLogin` creates the `DesktopWorkspace` or `PhoneWorkspace`, `autologinUser`) |

The platform's own `@Extendable` classes (`LoginCheckRoute`, `AIDialog`, `UserDialog`, `TrashGrid`, the admin panels...)
are woven in the platform's build and can be decorated the same way.

New screens, dialogs and components with their own logic get `@Extendable` too (a nested class needs its own
annotation), and each of their woven methods gets a [`@PublicAPI`](plugins/extendable.md#the-public-api) that
declares its arguments, local variables and return type; `PublicAPISignatureTest` checks it. Left out on purpose:
classes with only static methods (`UIUtils`; static methods are not instrumented), the generic dialogs and widgets used
everywhere (`ConfirmDialog`, `ErrorDialog`, `Notification`, `HTabSheet`, the `BackendTable*` providers), the plumbing
(servlet, app shell, initializer, `ThreadCopyRequestAttributes`), the language screens (`LanguageUIBase` and its
subclasses: they are the application's content, not a hook) and `LanguageCreationDialog`.

The extensions of `llm-vaadin-commons-extensions` use only the platform. When an extension depends on a method of
LingoLLM, the method is part of the plugin API: see
[Extendable classes](plugins/extendable.md).
