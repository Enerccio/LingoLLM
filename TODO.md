# TODO

Planned work for LingoLLM. Ideas that need a decision first are marked with a question mark.

## Learning

- [x] Topics, phase 1: a plan of lessons (`ComplexTopic`), each split into sections followed by their exercises, the
      next lesson written overnight.
- [x] Topics, phase 2: after each lesson a review of a few due cards of earlier items and a few sentences about it to
      translate (both numbers in the profile settings).
- [x] Topics, phase 3: a final report with the model's evaluation (what went well, what to repeat, a next topic).
- [ ] Topics: maybe plan the suggested next topic overnight, or add the items to repeat to a deck.
- [x] Topics, phase 4: the HTTP API (topics, steps, the instant check of an answer, translations, review, writing) and
      the guided topics in the iPhone app with the tutor (Rive's iOS runtime).
- [ ] Topics: prepare the daily lesson overnight as well?
- [x] Long topics (up to 100 lessons): the plan written in batches of 10, each continuing the ones before; before a
      later lesson is written the next 3 planned lessons are revised from the learner's last results.
- [ ] Long topics, next: a short checkpoint report every 10 lessons (the final report reads every lesson, long for a
      long course), and the plan grouped by tens in **Plan of the topic**.

- [ ] Grade test: try the 60 % threshold (`GradeTestService.PASS_SHARE`) with real learners.
- [ ] Free chat (the Free chat tab and `ChatDialog` exist, with images for multimodal models and renaming): try the
      prompt with real models; maybe branches (the messages are a tree, the screen shows a line).
- [ ] Exercises of their own for German and Czech: only Japanese has a screen of its own (the Writing tab); the others
      have just the common tabs. Word lists for them (as the JLPT lists of Japanese) for the Words tab.
- [ ] More languages (`Languages` enum, `LanguageIcons`, `LanguageDefaults`, a `LanguageUIBase` subclass, its
      `*LanguageDefinitionServiceImpl` bean, `ENUM_LANGUAGE_*`; Czech is the example of a plain one).
- [x] Editing and deleting a language profile (Profile settings, the gear next to the selector).
- [x] Choosing the model of a profile (Profile settings; `ModelChooser` takes it before the default model).
- [x] Bunpro: the grammar points and vocabulary of a Bunpro account with their SRS levels (Grammar tab of Japanese).
      Maybe later: Bunpro's next review dates, so its schedule carries over, and its ghost reviews.
- [x] Writing tab: sort the kanji by frequency, school grade or JLPT level (the Jōyō data has them).
- [x] Keep the view settings of every tab (filters, sorting, shown columns, selected sub-tab...) in the `Language`
      profile (`languageSpecificData` or an extended attribute), so a tab opens again as it was left.
- [x] More filters for glyphs, words and grammar: by SRS stage, and by how often the reviews are right (the review
      history, `ReviewRecordService.countByItem`). Maybe later: WaniKani has it per
      subject (API v2 `/review_statistics`: `meaning_correct`/`_incorrect`, `reading_correct`/`_incorrect`,
      `percentage_correct`, current and max streaks), so the sync could take its counts over for items reviewed there.
- [x] Copy a glyph or word into a deck as its own card with its own SRS progress, e.g. to practise burned items that
      were failed: in the deck they start as new and their progress doesn't touch the original. (Cards already have a
      direction, each with its own level on the item; this would be a level per card instead.)
- [x] A screen for the settings of a profile (`LanguageSettingsDialog`).
- [x] Study tab: a batch of all due cards of the profile (not only by deck), and a limit of new cards per session.
- [x] Grammar written by the model: the article (`Grammar.explanation`, when it doesn't come from a book) and example
      sentences that mark where the grammar point is used (a new extended attribute, e.g. a list of sentences with
      the span of the grammar and a translation). A button writes more sentences for an existing point when the
      learner wants more variety.
- [x] Bunpro-style reviews of the grammar in a deck: pick one of its example sentences, blank the part with the grammar,
      the learner types it; a wrong answer can be typed again once (to forgive a typo) before it counts as wrong. The
      same SRS as glyphs and words.
- [x] Kana input without a Japanese keyboard: the text fields of Japanese answers (tests, reviews, the grammar
      reviews above) turn typed romaji into kana as it is typed (`ka` → か, `kka` → っか, `nn` → ん, katakana with
      Shift or in a katakana field), like WaniKani and Bunpro do; a toggle to turn it off for learners with a Japanese
      IME. In the browser (e.g. the WanaKana library, as a frontend module or a script of the platform's
      `JavascriptLibrary`), with the same tables on the server for checking (`Kana` has the romaji of every kana).
- [x] Fiction section: the learner proposes a plot, the model writes a short story at the chosen level, a second pass
      writes questions about it (a test). Maybe later also as a part of lessons.
- [x] Translations section: the learner names a topic, a level and how many sentences; the model writes English
      sentences to translate into the language and grades the translations; an exercise can be saved halfway and
      resumed. Maybe later: the other way (from the language into English), in the HTTP API and the iPhone app, and the
      mistakes as review items.
- [x] Sort the kanji and words in WaniKani's order (level, then its lesson position) when the profile is linked to
      WaniKani. Maybe later: the words WaniKani has but you have not started (the sync reads only assigned subjects).
- [x] An ascending / descending switch next to the kanji sorter (the words and grammar grids sort both ways by their
      headers).
- [x] Order of study sessions per deck: most needed (with random / order added / most failed within a level), order
      added, random.
- [ ] A deck combo box in every list of items (grammar, glyphs, words) to add an item to the chosen deck right from the
      list, as the existing adding does (with the reverse direction for glyphs and words, and the "copy as its own card"
      option instead of the item itself).
- [ ] More filters for the glyphs, words and grammar lists, so the existing mass **Add to deck** can pick exactly the
      items wanted (which ones? e.g. in / not in a deck, WaniKani level).
- [x] Practice outside the app in the review history (`ReviewSource` `WANIKANI` / `BUNPRO`, apart in the
      statistics): WaniKani's review statistics and Bunpro's streaks compared with the last synchronization. Maybe
      later: WaniKani's radicals, and the practice in the Today tab.
- [x] Shift-click selects a range in those lists (from the last checked item to the clicked one), for the mass
      **Add to deck** (also the cards of a deck, which can be removed together).
- [x] Guided topics (Duolingo-like) with the tutor (`LingoAvatar`): `GuidedTopicDialog`, the topic's step on the whole
      screen, the section in her bubbles, the exercises one per screen with the verdict at once for choices and word
      order, judging after the last ones, the score; **Settings → Topics open** (guided on a phone by default), a
      button in each view to switch to the other.
- [ ] Guided topics, next: written answers judged one by one in the background while the learner goes on
      (`TestJudgingService` per answer, so the verdict comes before the end of the lesson; an API call for the phone);
      the other kinds of lessons (today's, extra, practice) in the same view; her behaviour is in `lingo-avatar.js`
      and copied in the iPhone app's `TutorMotion`: maybe move it into a state machine of the file; her voice with the TTS (lip movement from the loudness of the
      audio, the `Mouth-TB` timeline); an accent colour per profile; try it with real learners and tune her reactions.

## Platform

- [ ] A test of `LanguagePart` / `LanguageCreationDialog` that builds the components without a UI session. (Extension
      loading and Flyway are the platform's and tested there.)
- [ ] When LingoLLM gets its `V2`: a test that upgrades a copy of a `V1` database (a dump like `dev.sql`).
- [x] An HTTP API with the device login for companion apps (the platform's `/api/v1` and OAuth device login, LingoLLM's
      profiles, notes, usage, study and lessons) and the iPhone app (`lingollm-ios`) for reviews and lessons.
- [ ] Phone app, next: chat (free chats and the chat of a lesson), the Today tab and reminders (notifications when
      cards are due), signing and a TestFlight build; then an Android app on the same API. Definitions, decks and
      settings stay on the web.
- [ ] Voice: speech synthesis (read the answers, stories and words aloud in the language) and voice connections
      (speaking with the tutor). Joi has fast TTS (`joi-server` `tts/ChatterboxBackend`, also `HiggsComfyBackend`,
      `TtsModelDialog`, voice in its protocol `http/Voice`); Marginalia's audiobook plugin has the stronger models
      through ComfyUI (`plugins/audiobook`: Higgs on Comfy, recognizer, cleanup). Gather both behind one choice of
      backend, maybe in the platform.
- [ ] Screenshots for the manual (`manual/images/`) once the screens are there.
- [x] Plugins: the extensions of `llm-vaadin-commons-extensions` (Gemma 4 tools fix, providers) are bundled.
- [ ] Interface languages other than English: the platform has its texts in CZ, DE, ES, FR, IT, JP, KO and SK
      (`LocalizationBundle*`), LingoLLM's own keys (`LL_L`) only in `LingoLLMLocalizationBundleEN`. Czech first?
- [ ] Check `com.github.enerccio.tools.GenerateFlywayDiff` against the split (the platform's entities are in another
      JAR now) or drop it with its docs (`building.md`, `database.md`, `project-structure.md`).

## Release

- [x] `V1__initial.sql` is frozen (deployed): every schema change is a new migration.
