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

## Platform

- [ ] Port `OsgiServiceImplTest` of Marginalia (extension loading on a real OSGi framework) and a test of
      `LanguagePart` / `LanguageCreationDialog` that builds the components without a UI session.
- [ ] Add the Flyway test with two migrations (older database copied before an upgrade, a restore whose migration
      fails) when `V2` exists; they were dropped from the port because `V1` was the only migration.
- [ ] Screenshots for the manual (`manual/images/`) once the screens are there.
- [x] Plugins: the extensions of `llm-vaadin-commons-extensions` (Gemma 4 tools fix, providers) are bundled.
- [ ] Interface languages other than English (extensions or bundles); the English bundle is a stub with the keys the
      code uses.
- [ ] Find out whether the dead-code leftovers from Marginalia remain (`Fulltextable`, `ImageAttachment` helpers, the
      `GenerateFlywayDiff` tool targets, `JavascriptLibrary` scroll helpers).

## Release

- [ ] Choose the real repository and URLs (`retype.yml`, README, workflows still point to `Enerccio/LingoLLM`).
- [ ] Decide whether `V1__initial.sql` is frozen from the first release (after it, every change is a new migration).
