# TODO

Planned work for LingoLLM. Ideas that need a decision first are marked with a question mark.

## Learning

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
- [ ] Practice outside the app in the review history (a `ReviewSource` `WANIKANI` / `BUNPRO`, shown apart in the
      statistics). Neither gives the past reviews: WaniKani's `GET /v2/reviews` returns an empty list since 2023 and
      Bunpro has no public history. What a sync can see: WaniKani's `/v2/review_statistics` (per subject the running
      counts of right and wrong meaning / reading answers, with `data_updated_at`), so each sync records the difference
      to the counts of the last sync; Bunpro and WaniKani assignments only by the SRS stage changing between two syncs
      (up = right, down = wrong, at the time of the sync). The first sync only stores the counts.
- [ ] Shift-click selects a range in those lists (from the last checked item to the clicked one), for the mass
      **Add to deck**.

## Platform

- [ ] A test of `LanguagePart` / `LanguageCreationDialog` that builds the components without a UI session. (Extension
      loading and Flyway are the platform's and tested there.)
- [ ] When LingoLLM gets its `V2`: a test that upgrades a copy of a `V1` database (a dump like `dev.sql`).
- [ ] An API that controls everything the UI can do (today there is none: Vaadin calls the services directly), with
      authentication, so native companion apps for iOS and Android can use it, e.g. for reviews and lessons on the
      phone. Joi (`../joi`) already has it: OAuth with device authorization and tokens (`joi-protocol`:
      `protocol/oauth`, `http/OAuthEndpoints`, `AuthInfo`, `Me`) and its API in `joi-server` - take it over, maybe
      into the platform so Marginalia gets it too.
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

- [ ] Decide whether `V1__initial.sql` is frozen from the first release (after it, every change is a new migration).
