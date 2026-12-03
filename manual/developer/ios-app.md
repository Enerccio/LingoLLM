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
tab offline, and reads, writes, answers and finishes lessons. Decks, word lists, definitions, chats and the settings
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
- `Transport.swift`: `HTTPTransport` (the tests give a fake one), `ServerError` (the server's `{"error"}`),
  `Credentials` (key or tokens, bound to the server they are for), `KeychainCredentialStore`.
- `Models.swift`: the JSON of the API as `Decodable` structs. `RichText.runs` cuts an exercise text by its
  annotations (UTF-16 offsets, as the server counts).
- `Outbox`: the grades and undos not yet sent, in order, kept in a file. Each grade has a client id, so a batch sent
  twice is graded once (the server's `duplicate`); an undo of a grade still in the outbox just removes it. `flush`
  sends batches of 200 and keeps what fails on the network; a 404 (deleted profile or card) drops the entry.
- `StudySession`: the queue of a session as the Study tab runs it (a failed card comes back when the profile repeats
  failed cards, undo of the last answer). The order of the cards is the server's.
- `AnswerCheck`: the typed review of a grammar card, a port of `GrammarSentence.matches` and `nearMiss` (NFKC, lower
  case, punctuation at the ends left out; the alternatives count, a near miss gets its nudge).
- `RomajiKana`: a port of `RomajiKana.toKana` over the `kanaTable` of the session, for the kana input of a Japanese
  profile.

### `LingoApp`

- `AppModel` (`@Observable`, main actor): the phases (setup, working, pairing, ready), the server and profile
  (remembered in `UserDefaults`), the pairing link of the server's QR code (`lingollm://pair?server=...&offer=...`), the
  outbox and whether the server is reachable. `sync` sends the outbox when the app becomes active.
- `Cache`: the overview, the sessions and the lessons as JSON files in Caches, so the app opens and studies without a
  network. A graded card is removed from the cached session.
- `StudyModel.swift`: the batches and a session (the typed review with hints, the check and the grades).
- `LessonsModel.swift`: the list, writing a lesson (asks for the job every two seconds) and one lesson (answers kept
  until **Finish**, which sends them, finishes and waits for the judging).
- Views: `RootView` (setup, pairing, the tabs Study / Lessons / Settings), `StudyViews`, `LessonViews`, `Components`
  (`MarkdownView` for explanations, `RubyText` with the readings in brackets, `FlowLayout` for word order).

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

For a phone the app needs a signing team (`xcodebuild DEVELOPMENT_TEAM=...` or Xcode's Signing tab). There is no App
Store or TestFlight build yet.
