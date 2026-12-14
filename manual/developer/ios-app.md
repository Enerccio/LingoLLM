---
label: The iOS app
order: 900
covers:
  - lingollm-ios
---

# The iOS app

`lingollm-ios/` is a native iPhone app for the reviews and lessons of a profile, a client of the [HTTP API](api.md)
like any other program: the server has nothing of its own for it. It follows Joi's iOS app (`../joi/joi-ios`): a
SwiftPM package with nearly all of the code, `swift test` on the Mac, and a thin Xcode project around it. Swift 6
(Xcode 16 or later), iOS 17.

What it does: pairs with the server (device login or an API key), picks a profile, studies the batches of the Study
tab offline, reads, writes, answers and finishes lessons, and goes through topics one step at a time with the tutor. Decks, word lists, definitions, chats and the settings
of a profile stay on the web.

## Layout

| Path | |
|---|---|
| `project.yml` | The Xcode project, for XcodeGen (`brew install xcodegen`, then `xcodegen` in `lingollm-ios`). The `.xcodeproj` and `App/Info.plist` are generated and not in Git; settings and capabilities go here. The URL scheme `lingollm` (pairing links), ATS open for a server at home without a certificate. |
| `App/LingoLLMApp.swift` | The `@main` shell: a `RootView` over an `AppModel`. |
| `Packages/LingoKit` | The package: the library `LingoClient` (Foundation only) and `LingoApp` (SwiftUI), with their tests. |

### `LingoClient`

- `LingoClient` (an actor): the calls of the API, the device login (`startPairing`, `pollPairing`, `waitForApproval`,
  RFC 8628 with the server's pairing offer) and the refresh of the access token, one refresh at a time. `serverURL`
  reads what the user typed (`lingo.example.com` becomes `https://`).
- `Transport.swift`: `HTTPTransport` (the tests give a fake one; `URLSessionTransport` repeats a call redirected to
  the same host as it was, `SameServerRedirects`, since URLSession turns a POST into a GET on a 301 such as a proxy's
  `http` to `https`), `ServerError` (the server's `{"error"}`),
  `Credentials` (key or tokens, bound to the server they are for), `KeychainCredentialStore`.
- `Models.swift`: the JSON of the API as `Decodable` structs. `StudySet` (`learn`, `review`) names the two sessions of
  a batch; `StudyBatch` has their counts (`learn`, `review`; it also reads the `new` and `due` of an older server or
  cache). `RichText.runs` cuts an exercise text by its
  annotations (UTF-16 offsets, as the server counts).
- `Outbox`: the grades and undos not yet sent, in order, kept in a file. Each grade has a client id, so a batch sent
  twice is graded once (the server's `duplicate`); an undo of a grade still in the outbox just removes it. `flush`
  sends batches of 200 and keeps what fails on the network; a 404 (deleted profile or card) drops the entry.
- `StudySession`: the queue of a session as the Study tab runs it (a failed card comes back when the profile repeats
  failed cards, undo of the last answer). The order of the cards is the server's.
- `AnswerCheck`: the typed review of a grammar card, a port of `GrammarSentence.matches` and `nearMiss` (NFKC, lower
  case, punctuation at the ends left out; the alternatives count, a near miss gets its nudge).
- `Topics.swift`: the topics, their steps and translations (`TopicDetail`, `TopicStep`, `TranslationDetail`,
  `CheckResult`) and their calls (`topics`, `topic`, `planTopic`, `advanceTopic`, `topicReview`, `writeTopicLesson`,
  `writeTopicReport`, `checkAnswer`, `translation`, `saveTranslation`, `gradeTranslation`).
- `RomajiKana`: a port of `RomajiKana.toKana` over the `kanaTable` of the session, for the kana input of a Japanese
  profile.

### `LingoApp`

- `AppModel` (`@Observable`, main actor): the phases (setup, working, pairing, ready), the server and profile
  (remembered in `UserDefaults`), the pairing link of the server's QR code (`lingollm://pair?server=...&offer=...`), the
  outbox and whether the server is reachable. `sync` sends the outbox when the app becomes active.
- `Cache`: the overview, the sessions and the lessons as JSON files in Caches, so the app opens and studies without a
  network. A session is kept per profile, deck and set (`sessionName`). A graded card is removed from the cached
  session.
- `StudyModel.swift`: the batches and a session of a set (`session(batch, set)`, `LingoClient.studySession(profile,
  deck:, set:)`; the typed review with hints, the check and the grades). `BatchRow` shows a batch with a button per
  set, **Learn new items** and **Review**, each with its count.
- `LessonsModel.swift`: the list, writing a lesson (asks for the job every two seconds) and one lesson (answers kept
  until **Finish**, which sends them, finishes and waits for the judging).
- `TopicsModel.swift`: the list and planning a topic (`TopicsModel`), and `GuidedTopicModel`, the guided view of the
  web (`GuidedTopicDialog`) on the phone: the step the server keeps (`advance` moves on), a section said bubble by
  bubble (`bubbles`, as the web splits it), the exercises of a section one per screen through a `LessonModel` (its
  `QuestionView` without the "I don't know" toggle, which is a button here); **Check** sends the answer with
  `checkAnswer` and says at once whether a choice or word order is right; after the last exercises of a lesson
  `LessonModel.finish` judges them, then the score and a screen for each answer the model judged (`gradedBy` `LLM`).
  The review is a `StudySessionModel` of `topicReview`, the translation a `TranslationModel`; a lesson not written yet
  and the report can be written now (a job, the tutor thinks meanwhile); the report is said bubble by bubble and
  **Plan this topic** puts its next topic into **What to learn**.
- `Tutor.swift`: the tutor. `Tutor` (what the screens set: `state` idle / talking / thinking, `react` correct / wrong /
  celebrate, `talk(seconds)`, `look`), `TutorMotion` (the targets of her loops and poses at a moment, a port of
  `lingo-avatar.js`'s `_targets`, tested without Rive) and `TutorView`, a `RiveRendererView` of Rive's runtime
  (`rive-ios`, SwiftPM, version pinned) that draws `Resources/tutor.riv` (a copy of the web's
  `frontend/avatars/tutor.riv`: change both) every frame. As on the web the app plays her animations itself (the loops
  idle, speeking and big-smile; the pose timelines set to a point and eased); the iOS runtime has no mix of an
  animation, so a loop plays while its eased mix is over a half and goes back to its first frame when it stops. This
  is Rive's legacy low-level API (deprecated in favour of state machines; the file has none).
- `TranslationViews.swift`: a translation exercise, its sentences, the answers (saved on **Close** and before
  grading), **Grade** and the verdicts. A graded exercise is done (the server refuses changes with 409): the answers are
  text and **Close** replaces **Grade**.
- `Components.swift` also has `dismissesKeyboard()` (the keyboard goes when the content scrolls, **Done** above it hides
  it; once per navigation stack, in sheets and full screens: a tab's root screen shows no keyboard toolbar, the Lessons
  and Topics lists only dismiss it on scroll) and `hideKeyboard()`, which the buttons that send what was typed call first.
- Views: `RootView` (setup, pairing, the tabs Study / Lessons / Topics / Settings), `StudyViews`, `LessonViews`, `Components`
  (`MarkdownView` for explanations, `RubyText` for the texts of exercises, `FlowLayout` for word order).
- Furigana: SwiftUI's `Text` draws no ruby, so a text with readings is a `FuriganaLabel`, a `UILabel` with Core Text's
  `CTRubyAnnotation` over the kanji and lines tall enough for them. `RubyText` takes the readings from the annotations
  of the API; `MarkdownView` finds the readings a model writes in brackets (`一杯（いっぱい）`) with
  `LingoClient.Furigana`, a port of the server's `Furigana.bracketsToRuby`. Text without readings stays a `Text`; on a
  Mac the readings follow the word in brackets.

## Offline

A session is fetched whole. The phone grades on its own and puts the grades in the outbox; they reach the server when
it is reachable again, in order. The server puts a grade on a card when it arrives, so a card's next review counts from
then. Writing and judging lessons need the server (and its model).

## Building and testing

```sh
cd lingollm-ios/Packages/LingoKit && swift test      # the client and the models, on the Mac
cd lingollm-ios && xcodegen                         # the Xcode project
xcodebuild -project LingoLLM.xcodeproj -scheme LingoLLM -destination 'generic/platform=iOS Simulator' \
  -derivedDataPath DerivedData CODE_SIGN_IDENTITY=- DEVELOPMENT_TEAM= build
```

The tests use a fake transport (`FakeHTTP`, `SilentHTTP`) and need no server. To try the app against a dev server, turn
on **Device login** in Admin → API access and open the link of **Settings → API keys → Pair a device** in the
simulator (`xcrun simctl openurl booted "lingollm://pair?..."`); the simulator reaches the Mac at `localhost`.

For a phone the app needs a signing team (`xcodebuild DEVELOPMENT_TEAM=...` or Xcode's Signing tab).

## TestFlight

`lingollm-ios/testflight.sh` (as nomd's) archives the app, signs it for the App Store (team `UN7458WJ4G`, automatic
signing with the Apple ID in Xcode → Settings → Accounts, which makes the certificate and profiles as needed) and
uploads it to App Store Connect (`ExportOptions.plist`), where it shows in TestFlight after Apple processes it.
`--no-upload` only makes `target/export/LingoLLM.ipa`. The build number is the commit count of `HEAD`, so commit before
each upload; the version is LingoLLM's (the root `pom.xml`, without `-SNAPSHOT`); `MARKETING_VERSION` and `BUILD_NUMBER`
override. `Info.plist` takes both from the build settings (`$(MARKETING_VERSION)`, `$(CURRENT_PROJECT_VERSION)`); `ASC_KEY_PATH`/`ASC_KEY_ID`/`ASC_ISSUER` use an App Store
Connect API key instead of the Xcode account (the team's notarization key may upload but cannot make certificates).
The app record (bundle id `io.github.enerccio.lingollm`) must exist in App Store Connect before the first upload. The
icon (`App/Assets.xcassets`) is the desktop app's: a white L on blue.
