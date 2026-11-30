# TODO

Planned work for LingoLLM. Ideas that need a decision first are marked with a question mark.

## Learning

- [ ] Grade test: try the 60 % threshold (`GradeTestService.PASS_SHARE`) with real learners.
- [ ] Free chat: try the prompt with real models; maybe branches (the messages are a tree, the screen shows a line),
      attachments (`FreeChatMessage.attachments`) and renaming a chat.
- [ ] Language specific screens (`ui/lang/languages/*`): exercises, progress in
      `Language.languageSpecificData`.
- [ ] More languages (`Languages` enum, `LanguageIcons`, `ENUM_LANGUAGE_*`).
- [ ] Editing and deleting a language profile (only creation exists), choosing the model of a profile?
- [ ] Writing tab: sort the kanji by frequency, school grade or JLPT level (the Jōyō data has them).
- [ ] Keep the view settings of every tab (filters, sorting, shown columns, selected sub-tab...) in the `Language`
      profile (`languageSpecificData` or an extended attribute), so a tab opens again as it was left.
- [ ] More filters for glyphs and words: by SRS level, and by how often the reviews are right. WaniKani has it per
      subject (API v2 `/review_statistics`: `meaning_correct`/`_incorrect`, `reading_correct`/`_incorrect`,
      `percentage_correct`, current and max streaks; filters `percentages_less_than`/`_greater_than`), so the sync could
      take it over; our own SRS reviews would count right and wrong answers the same way.
- [ ] Copy a glyph or word into a deck as its own card with its own SRS progress, e.g. to practise burned items that
      were failed: in the deck they start as new and their progress doesn't touch the original.
- [ ] Fiction section: the learner proposes a plot, the model writes a short story at the profile's level, a second pass
      writes questions about it (a test). On its own, and maybe also as a part of lessons.

## Platform

- [ ] Port `OsgiServiceImplTest` of Marginalia (extension loading on a real OSGi framework) and a test of
      `LanguagePart` / `LanguageCreationDialog` that builds the components without a UI session.
- [ ] Add the Flyway test with two migrations (older database copied before an upgrade, a restore whose migration
      fails) when `V2` exists; they were dropped from the port because `V1` was the only migration.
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
- [ ] Interface languages other than English (extensions or bundles); the English bundle is a stub with the keys the
      code uses.
- [ ] Find out whether the dead-code leftovers from Marginalia remain (`Fulltextable`, `ImageAttachment` helpers, the
      `GenerateFlywayDiff` tool targets, `JavascriptLibrary` scroll helpers).

## Release

- [ ] Choose the real repository and URLs (`retype.yml`, README, workflows still point to `Enerccio/LingoLLM`).
- [ ] Decide whether `V1__initial.sql` is frozen from the first release (after it, every change is a new migration).
