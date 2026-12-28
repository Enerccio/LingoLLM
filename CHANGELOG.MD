# Changelog

All notable changes to LingoLLM are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

First development version, built on the platform [llm-vaadin-commons](https://github.com/Enerccio/llm-vaadin-commons)
1.1.0 (split out of [Marginalia](https://github.com/Enerccio/Marginalia), git submodule `llm-vaadin-commons`); the
database starts at `V1`.

### Added

- **Topics** (a new tab after **Lessons**): say what you want to learn about and how many lessons (1 to 100), and the
  model plans them as one course (a title and a goal for each, prompt *Topic planning prompt*; a long course in batches
  of 10 lessons, each continuing the lessons planned before it) and writes the first. Before each later lesson is
  written the model revises the next 3 planned lessons from how the learner did in the last finished ones (prompt
  *Topic revision prompt*; the plan stays when that fails).
  Every lesson of a topic is a lesson of the new kind `TOPIC` (it moves SRS levels; it is never today's lesson), split
  into two or three sections (prompt *Lesson splitting prompt*); the topic window takes the learner through them in
  order, a section's text, then its exercises (the questions about what it teaches, one attempt over the whole lesson),
  and the last exercises of a lesson judge the answers and complete it. After them a lesson mixes in a **Review** of a
  few due cards of what was learned before (5 by default) and a **Translation** of a few sentences about it (2 by
  default; both set in the profile's settings, **Reviews after a lesson**, **Sentences to translate after a lesson**, 0
  for none). Where the learner is, is kept. The next lesson is written **overnight** once the lessons before it are
  finished: from an hour set in the profile's settings (**Write the next lessons overnight**, **From the hour**; 3:00 by
  default, the server's time), once a night, with the model for writing lessons, or at once with **Write it now**. A
  finished topic gets a **report** written by the model for grading (prompt *Topic report prompt*): how it went, what
  went well, what to work on, what to repeat and a topic to learn next, which **Plan this topic** puts into **New
  topic**. The Today tab offers to continue a topic whose lesson is ready. New webhook event `topic.ready` (a lesson
  written overnight). Migration `V4__topics.sql` (table `complex_topics`, column `lessons.topic_id`). Plugins:
  `ComplexTopic`, `ComplexTopicService`, `TopicGenerationService`, `LessonKind.TOPIC`, `Lesson.getSections()` /
  `getTopic()` / `getTopicPart()`; `TestDialog.setQuestions` and `setFinishesAttempt`, `Lesson.getTopicReviews()` /
  `getTopicTranslation()`, `TopicReportService` (`lessonResults`), `ComplexTopic.getReport()`, `TopicCallback.onPlanProgress`, `TranslationExerciseService.write` with
  `practise` (the *Translation sentences prompt* has the variable `practise`), `TestDialog.setPassage(title, text,
  opened)`.
- **Guided topics**: a topic can open guided, on the whole screen with an animated tutor (Rive, "Talk, Move, Breathe!"
  by SaadHasnain after "Curious Phone Girl" by 3dfactor, CC BY 4.0; see Credits) and one step at a time: she says a
  section paragraph by paragraph, the exercises come one per screen, and **Check** saves the answer and says at once
  whether a choice or a word order is right (she nods or shakes her head), with the right answer; what the learner
  writes is judged by the model when the lesson ends, as before. Then she shows the score and goes through each
  written answer (the verdict, the correct answer, the model's comment); the review and the
  translation open as in the window. At the end of the topic she goes through the report bubble by bubble, ending
  with **Plan this topic**. **Settings → Topics open**: guided on a phone and the classic window otherwise
  (the default), always guided, or always the window; each view switches to the other at the same place. Plugins:
  `GuidedTopicDialog`, `LessonJudging` (the judging of a topic's lesson, used by `TopicDialog` too),
  `TopicDialog.setOnGuidedView`, `GuidedTopicDialog.setOnPlanNext`, `UserSetting.getTopicView()` (`TopicView`), the component `LingoAvatar`.
- **Webhooks** (**Settings → Webhooks**, the platform's, llm-vaadin-commons d7836ba): LingoLLM tells other programs
  what the learner does, as signed JSON to the user's addresses, tried again when the receiver does not answer. Events:
  `study.answered`, `lesson.finished`, `test.finished`, `translation.graded`, `practice.synced` (WaniKani or Bunpro),
  `reviews.due` and `streak.at_risk` (once a day at an hour the user sets, 9 and 20 by default), `summary.weekly`
  (Mondays). Needs the permission for messages to the user's addresses. Migration `V3__webhooks.sql` (tables
  `webhooks`, `webhook_deliveries`). Plugins: `LingoLLMWebhookEvents` (a `WebhookEventSource` bean) and
  `LingoLLMWebhookEvent`.
- **Learn new items and Review**: the Study tab offers two sessions for every deck and for *All due cards*. **Learn
  new items** takes the items never reviewed (started by a lesson, with a level set by hand or by WaniKani or Bunpro,
  or new), **Review** the items reviewed before that are due; the grid shows the count of each. An item counts as
  reviewed from its first graded answer in a lesson or a study session (it has a last review time; existing items need
  no migration), and an undo of that answer makes it new again. The Today tab's next step reviews the deck with the
  most reviews, else learns the new items of the deck with the most; its tiles show the reviews due and the new items
  to learn (a click starts the session), and each deck to study has both buttons. The HTTP API's
  `GET .../study/session` takes `set=learn|review` and answers `set`; `GET .../study` gives `review` and `learn` for each
  batch (`due` and `new` repeat them). The iPhone app shows both buttons on every batch. `StudySet`,
  `SrsReview.reviewed()`, `StudyService.sessionCards(..., set)` and `count(cards, now, newCards)`;
  `StudyService.StudyCounts` is now `(review, learn)`.
- **Hourly WaniKani and Bunpro synchronization**: every Japanese profile with a stored WaniKani or Bunpro key is
  synchronized in the background every hour (first a couple of minutes after the start), as its owner, so changes made
  there (levels, new items, practice) come over without a click. `OutsideSyncService` (`synchronizeAll`,
  `synchronize(profile)`), `OutsideSyncScheduler`, `LanguageService.findAllOfEveryUser`; a synchronization of a profile
  waits for the one that runs.
- **Day streak counts practice on WaniKani and Bunpro**: a day with answers on WaniKani or Bunpro (recorded by a
  synchronization, on the day they were given) keeps the streak like a login. The tile is now **Day streak**; the
  Statistics tab's days show the answers there. `DailyStatistic.getOutsideReviews` / `isActive`,
  `StatisticsService.recordOutsideReviews`; `StatisticsService.loginStreak` is now `streak` (the API keeps
  `loginStreak`).
- **Custom reasoning effort** (platform): the AI dialog's *Custom* effort sends its text as `reasoning_effort` exactly as
  written (`xhigh`, `off`...), for models whose chat template takes other values.
- **Translations tab**: name a topic, a level and how many sentences (1 to 30); the model writes English sentences
  about it for you to translate into the language of the profile. The exercises are listed with their number of
  sentences and your progress; the answers are saved as you go (**Save and close**, or closing the window), so an
  exercise can be left and resumed at the first sentence not translated. **Finish** has a model grade every
  translation (verdict, correction, a good translation, explanation) and sum up. Two new prompts under Settings →
  Prompts. Migration `V2__translations.sql` (table `translations`).
- **Ask about it** in the graded translation exercises: every sentence has a button that opens a temporary chat with
  the model that grades (the model of the grading task). It knows the English sentence, a good translation, your
  translation and what the grading said, and answers your questions (why it is wrong, what else would do...). The chat
  is not saved and is gone when the window is closed. A new prompt under Settings → Prompts (*Translation question
  prompt*). `TranslationExerciseService.ask` (streamed, `Turn`s kept by the caller).
- **Help with a translation**: while translating, select a word or a part of the English sentence and click **Help
  with the selection**; the model says how it is translated and why. The help is listed under the sentence, kept with
  the exercise (in the sentence's extended attributes, no migration) and given to the model that grades, which knows
  you did not know those parts. A new prompt under Settings → Prompts (*Translation help prompt*); the grading prompt
  gets the `helps` of each sentence (a prompt you wrote yourself does not mention them until you add them).
  `TranslationExerciseService.help`, `TranslationSentence.helps` (plugins that build a `TranslationSentence` with its
  constructor now pass the list).
- **iPhone app** (`lingollm-ios`, built with Xcode; no App Store build yet): the reviews and lessons of a profile on the
  phone. It pairs with the server through the device login (the QR code of **Pair a device**, or a code approved on
  the web) or takes an API key; studies the batches of the Study tab (grades, typed grammar with hints and kana input,
  undo, definitions) **offline**, sending the grades when the server can be reached; lists, writes, answers and
  finishes lessons; goes through **topics** one step at a time with the animated tutor (Rive's iOS runtime, the same
  `tutor.riv`), as the guided view on the web, and plans new ones; readings show as furigana over the kanji. See
  *Using LingoLLM on a phone*.
- **HTTP API for topics and translations**: `GET /languages/{language}/topics` and `.../topics/{topic}` (the plan, the
  steps, where the learner is, the sections with their questions, the report), `POST .../topics` (plan one),
  `.../topics/{topic}/advance`, `GET .../topics/{topic}/review` (the cards to review after a lesson, as a study
  session), `POST .../topics/{topic}/write` and `.../report`; `POST .../lessons/{lesson}/check` (records one answer and
  says its verdict at once when no model is needed); `GET .../translations/{translation}`, `PUT .../answers` and
  `POST .../grade` (once: graded translations refuse both with 409). Jobs have the new types `TOPIC`, `REPORT` and `GRADE` and a `subject`; a judged answer of a lesson
  has `gradedBy`.
- **HTTP API for study and lessons**: `GET /languages/{language}/study` (the batches), `.../study/session` (a whole
  session with its cards), `POST .../study/answers` (grades, each with a client id: one sent twice is graded once) and
  `.../study/undo`; `GET /languages/{language}/lessons` and `.../lessons/{lesson}` (explanation, items, exercises,
  attempt), `POST .../lessons` (write one), `PUT .../lessons/{lesson}/answers`, `POST .../lessons/{lesson}/finish` and
  the jobs of writing and judging (`GET`/`DELETE .../lesson-jobs/{job}`). The profile keeps the ids of the last graded
  answers (`Language.syncedAnswers`, an extended attribute, no migration). `StudyCards` builds the cards of a session
  for the Study tab and the API; `ModelChooser.choose(task)`.
- **Grammar definitions on demand**: in study sessions the article of a grammar point is no longer put under the answer;
  **Definition** opens it in a popover. The Grammar tab has a **No definition** filter and **Write missing definitions**,
  which has the model write the article of each grammar point without one in turn, with a progress dialog that stops
  it.
- **Deck cleanup**: the cards of an open deck can be checked and removed together (**Remove selected**, with a
  confirmation), sorted by every column and filtered by **Direction**; removing a card no longer reloads the list, so
  it stays where you were. Shift-click on a checkbox selects a range in the deck, Words, Grammar and deck picker lists,
  and the checkboxes can be dragged over. `DeckCardService.removeCards`; `RangeSelection`.
- **Practice on WaniKani and Bunpro in the review history**: the synchronizations record the answers given there since
  the last synchronization (`ReviewSource.WANIKANI` / `BUNPRO`). WaniKani from its review statistics (right and wrong
  meaning and reading answers per kanji and word, on the day WaniKani last counted one), Bunpro from how the streaks
  moved (a step up a right answer, a step down a wrong one). The first synchronization of a profile only keeps the
  counts and streaks. The Statistics tab shows them apart (**Reviews on WaniKani / Bunpro**, **Right there**); they count
  in the accuracy filters, the *Most failed* order and the HTTP API's `reviewsBySource`. The synchronization messages
  say how many answers were recorded; WaniKani's has a new first step (review statistics).
  `ReviewRecordService.recordOutside`, `count(language, from, to, outside)`; `SyncResult.practice` of both services.

- **Order of study sessions per deck** (Study tab, **Order**): *Most needed* (lowest SRS level first, the default),
  *Order added* or *Random*; for *Most needed* the order within a level (**Same level**): *Random* (the default),
  *Order added* or *Most failed* (most wrong answers in the review history first). *All due cards* keeps its order in
  the profile. `Deck` / `Language` `studyOrder` and `studyTieOrder`; `StudyService.sessionCards(language, cards, now,
  newCards, StudyCardOrder)`.
- **Kanji sort direction and WaniKani order** (Writing tab): a button reverses **Sort by** (kanji without the value stay
  last); *WaniKani* sorts by WaniKani's levels and lessons, which a WaniKani synchronization now keeps in the profile.
  The Words tab of Japanese has a sortable **WaniKani** column (the level of the words a synchronization brought or
  updated). `KanjiOrder.comparator(descending, wanikani)`; `LanguageUIBase.addWordColumns(grid)`.
- **On'yomi in hiragana** (Japanese profiles, Profile settings, off by default): the on readings of kanji are shown in
  hiragana on the kanji cards, in the kanji editor (typed in hiragana, kept in katakana) and in study sessions; the
  Writing filter finds an on reading typed in hiragana either way. HTTP API: `onyomiHiragana` of a profile.
  `Kana.toHiragana` / `toKatakana`; `GlyphCard` takes the setting (a new constructor argument).
- **HTTP API for the language profiles** (`/api/v1`, on the platform's API with its keys and device login):
  `GET /language-templates`, `GET /languages`, `GET /languages/{uuid}`, `POST /languages`, `PATCH /languages/{uuid}`
  (only the fields sent, `null` clears one), `DELETE /languages/{uuid}` (to the trash), with the name, note, level,
  model, study settings and kana input of a profile. The notes of a profile: `GET`/`POST
  /languages/{uuid}/notes` (`?category=`), `GET`/`PATCH`/`DELETE /languages/{uuid}/notes/{note}` with the title,
  category, text and whether the lesson planner gets the note (`NotesApi`). `GET /usage` and `GET /languages/{uuid}/usage` (`days`, 7 by
  default): what the learner did day by day (logins, finished lessons, reviews right and wrong by source and kind,
  items started, levelled up or down and burned, SRS changes, tests started, stories, chat messages) with the totals
  and login streaks (`LearningUsageService`).
- **Profiles remember their tabs**: the selected tab, the filters and sorting of Words, Grammar, Writing (also its
  sub-tab and kanji order), Notes, Statistics and Tests are kept in the profile (`Language.viewSettings`) and come back
  when the profile opens again.
- **Model per profile** in Profile settings: the model that writes the lessons, tests, chats, stories and grammar of
  the profile, instead of the default model (`Language.model`, the uuid of the AI).
- **Models by task** in Profile settings and in Settings: a model for chats, lessons, tests, grading answers, stories
  and grammar each, e.g. a strong model for tests and a cheap one for grading, or a provider with prompt caching for
  chats only. A task takes the profile's model of the task, the profile's model, the user's model of the task, then the
  default model (`ModelTask`, `Language.taskModels`, `UserSetting.taskModels`; `ModelChooser.choose` takes the task).
  The HTTP API has them as `models` of a profile.
- **Clone model** in the Inference Providers tab (desktop and phone): a copy of one of your providers with all its
  settings and the API key (the platform's `AIService.cloneAI`), opened at once to change what differs, so the same
  model can be set up twice without the key, which Anthropic shows only once.
- **SRS filters** in the Words, Grammar and Writing tabs: show only one SRS stage (not learned, apprentice, guru,
  master, enlightened, burned; a word or character either way) and filter by how often your reviews were right (no
  reviews yet, under 50/75/90 %, 90 % or more), from the review history. In the Writing tab they search the whole list
  of the script. `SrsStage`, `ReviewAccuracy`, `SrsFilters`.
- **Grammar reviews as Bunpro has them**: the sentences for reviews now have a cue in the blank (what is missing or its
  nuance), the word to change in brackets after the sentence, the kana reading of a Japanese answer, other answers
  that are right too, answers that are another grammar point (an orange nudge, not a failure), and a translation with
  the words for the blank highlighted; grammar split in a sentence (German *weil … bin*) has a blank per part. **Hint**
  or Space in the empty field cycles the help: the words for the blank, the translation, a clue about the grammar
  point in the language. A wrong answer is marked and can be corrected; Enter on the same wrong answer shows the right
  one and fails the card. A right one lets you choose Hard, Normal or Easy. The grammar window shows the new parts,
  can **Add sentence** by hand and has a **Clue** field; **Write missing sentences** in the Grammar tab writes the
  sentences of every grammar point without them. The model writes the new fields with the default prompt **Grammar
  writing prompt** (a prompt changed in the settings keeps its old text and gets no cues or near misses). Plugins:
  `GrammarSentence` has the fields `hint`, `reading`, `cue`, `alternatives`, `nearMisses`; `Grammar.clue`.
- **Take new test** in the Tests tab: the model writes a test of ten questions about what you have practised (your
  recent mistakes first, then words, characters and grammar points you have started learning, the less known ones
  more often), and grades every answer when you finish it; an unfinished test can be continued and a test whose grading
  failed graded again from its row. The test moves no SRS level. `PracticeTestService`,
  `ReviewRecordService.findWrong`.
- **Fiction** tab: describe a plot and choose a level, and the model writes a short story in the language (with an
  English translation; furigana in Japanese), then five questions about it (four with choices, one written). The
  story is shown above the questions while you answer; the answers are judged and the result opens as in Tests. A
  story whose questions failed is kept and can get them written again. `Story` (table `stories` in `V1`),
  `StoryService`, `StoryWritingService`, `TestType.STORY`, the per-language prompt **Story writing prompt**
  (`LanguageDefaults.writeStoryPrompt`, `LanguageService.getWriteStoryPrompt`). Plugins: `TestDialog.setPassage(title,
  markdown)` shows a text above the questions.
- **Review history**: every graded answer (Study tab, lesson exercises, deck copies, the random test of the Writing
  tab) is stored with the grade, right or wrong, the level before and after, the time and where it was given; an
  answer taken back in the Study tab is removed. The Statistics tab shows the **Reviews** and the share of **Right
  answers** of the period. `ReviewRecord` (table `review_records` in `V1`), `ReviewRecordService` (`countByItem`,
  `count`, `findForItem`), `ReviewSource`. Plugins: `SrsService.grade(..., source)` and `StudyService.grade(...,
  source)` record where the answer was given (the old signatures record `STUDY`, `review` records `LESSON`).
- **Synchronize with Bunpro** in the Grammar tab of a Japanese profile: the grammar points and vocabulary you study on
  Bunpro come over with their SRS levels (Bunpro's streak mapped by stage, master is burned). Grammar points are
  matched by their Bunpro id or pattern, else added with Bunpro's pattern, reading, meaning and JLPT level; vocabulary
  becomes words as with WaniKani. The API key is stored encrypted in the profile. Bunpro has no official API, so this
  uses the one of its website, which may change. `BunproService`; `Grammar.details.bunproId`;
  `JapaneseSettings.getBunproApiKey` / `setBunproApiKey`. Plugins: `LanguageUIBase.createGrammarTools(onChanged)` lets a
  language add a `ToolbarPart` to the Grammar tab.
- **Copies with their own progress** on a deck (the check box in **Add to deck**): the card has its own SRS level and
  schedule, starts as new and never changes its word or glyph (to practise burned items you failed, for example).
  `DeckCard.ownProgress`, `ownLevel`, `ownNextReview`, `ownLastReviewed` (extended attributes, no migration);
  `DeckCardService.addItems(deck, items, directions, ownProgress)`. Plugins: `SrsReview` has an optional `copy` with
  `level()`, `due()`, `lastReviewed()`; `StudyService.grade` and `undo` return the `SrsReview` (they returned the
  saved `SrsEntity`); `StudySession.replace(card, saved)`.
- **Sort by** for the kanji of the Writing tab: Jōyō list, frequency, school grade, JLPT level or stroke count
  (`KanjiOrder`).
- **Prompts** in the Settings: your own prompts per language (free chat, lesson chat, lessons, tests, annotations,
  judging and grading answers, grade test, grammar) for all your profiles of that language, with the built-in prompt as
  the placeholder. A profile's own prompt still wins (`UserSetting.languagePrompts`, `LanguagePrompt`; the prompt
  getters of `LanguageService` resolve profile → user → built-in).
- **API keys** in the Settings and the HTTP API at `/api/v1` (the platform's `ApiServlet`), for administrators and
  users with the API permission.
- **Signing in devices to the HTTP API** (the platform's login of clients). Besides API keys, a program can sign in with
  the **device login (OAuth)**: it shows a code, you approve it under **Settings → API keys → Connect a device** (or by
  its link, `/?device=<code>`), or pair it by a QR code (**Pair a device**). The new **Admin → API access** turns API
  keys and the device login on or off, can open the API to every user and sets how long the device tokens live; the
  device login is off until the administrator turns it on. `OAuthServlet` on `/oauth/*` and
  `/.well-known/oauth-authorization-server`; `lingollm.api.public-url` names the address devices are sent to behind a
  proxy.
- Admin tabs from the platform: **Resource Files** (unused files on the disk), **Jobs** (the log of model requests,
  and the live page `/jobs`), **GPUs** (GPU locks for models sharing a card) and **Update**.
- Images in the chats: for a model set as multimodal, the picture button next to **Send** adds images (PNG, JPEG,
  GIF, WebP, up to 10 MB) to the learner's next message; they are stored as resources, shown in the message and sent to
  the model where its image position setting puts them; a model that takes no images gets a note that an image is
  there. A message may be only images. Plugins: `FreeChatService.reply(chat, ai, text, images, callback)`.
- Renaming a free chat (the pen in the Free chat list; `FreeChat.title`, `FreeChat.nameOrTopic()`,
  `FreeChatService.rename`). The topic and the system message of the chat stay.
- **All due cards** in the Study tab: one session over everything of the profile due now (what the lessons scheduled
  and the cards of all decks) before the decks; **New cards per session** (20 by default, 0 for none) limits the new
  cards of every session (`Language.studyNewCards`; `StudyService.sessionCards`, `findDue`, `allCards`,
  `newCardLimit`).
- Grammar written by the model: **Write with AI** in the window of a grammar point writes its explanation and five
  example sentences with the grammar marked and a translation, **More sentences** five more (`GrammarWritingService`,
  the per-language prompt `writeGrammarPrompt`; `Grammar.getSentences()` / `GrammarSentence`, stored in `details`).
- Grammar reviews as Bunpro does them: in a study session a grammar point with sentences shows one with the grammar
  blanked; you type it, a wrong answer can be typed once more, then it is graded Normal or Fail.
- **Profile settings** (the gear next to the profile selector): name, note, repeating failed cards, new cards per
  session, kana input; **Delete profile** deletes it with everything in it (`LanguageSettingsDialog`).
- **Kana input** for Japanese answers (grammar reviews, written answers): romaji turn into kana as you type (*ka* → か,
  *kka* → っか, *nn* → ん), while a word from a capital on stays Latin (*Tokyo*, *TV*); off in the profile settings or
  with the **あ / A** button at the end of an answer field (`KanaInputToggle`) for learners with a Japanese IME
  (`Language.kanaInput`, `KanaInput`, `RomajiKana`, the frontend module `kana-input.js`).
- The **Notes** tab (after Words): notes of your own with a title, a category (grammar, words, other) and a text,
  filtered by category. **Send to the lesson planner** (in the note and in the list) gives the note to the model when
  it writes a daily or extra lesson (prompt variable `notes`: `category`, `title`, `text`). New entity `UserNote`
  (table `user_notes` in `V1`), `UserNoteService`, `NotesComponent`, `NoteDialog`.
- **Grade with AI** at the last question of a lesson's exercises, next to **Finish**, and in the result of an attempt
  that is not a grade test (Tests and Exercises tabs): the model grades every answer, explains it and writes a summary
  (`TestJudgingService.judgeWithModel`, `TestResult.aiSummary`, the per-language prompt `reviewAnswersPrompt` with
  `language`, `level`, `levelDescription`, `questionCount`, `questions` and `problems`; `TestResultDialog.setOnGraded`).
  A server verdict stands, except a word order the model accepts.
- The **Exercises** tab (after Tests): the exercises of every lesson as a tree, one row per attempt with its points,
  whether the model graded it and **Show Result**; expanding it shows its questions with your answers and the verdicts
  (loaded on expand; `ExercisesComponent`, a `TreeGrid`).
- An optional **Focus** when writing a lesson (today's or an extra one) tells the model what to build it around (prompt
  variable `focus`, `LessonGenerationService.createLesson(language, ai, kind, focus, defaultWords, callback)`).
- Lessons always have new material: the model chooses at least one new grammar point and two new words for every daily
  or extra lesson itself (fitting the level, not what the profile has or the learner knows), next to up to one grammar
  point and three words of what is offered (the Grammar tab, the word lists of the language). What it chose that the
  profile lacks is stored in the Grammar and Words tabs with the lesson. A new Czech or German profile gets lessons
  right away instead of "nothing to learn". The schema of the explanation has `newGrammar` and `newWords`; the lesson
  prompt the variables `suggest`, `suggestGrammar`, `suggestWords`, `knownGrammar` and `avoidedWords`
  (`LessonGenerationServiceImpl.SUGGESTED_GRAMMAR` / `SUGGESTED_WORDS`).
- **Random test** in the Writing tab (every script): characters chosen at random by SRS level, direction, days since
  the last practice and number, studied as in the Study tab without moving any level (`RandomTestDialog`,
  `StudyDialog.setPractice`, `StudySession.failedCards`). At the end the failed ones can have their level lowered or
  be copied to a new or existing deck, which lowers it too (`RandomTestResultDialog`;
  `AddToDeckDialog.setInitialDirections`).
- The **Today** tab, first in a profile: the next step (the deck with the most due cards, today's lesson, the recent
  mistakes), tiles (reviews due now, login streak, level, lessons and SRS changes today), the decks to study, the
  lessons and the recent chats, the progress by SRS stage each way and the reviews of the next 24 hours
  (`TodayComponent`; new service `DashboardService`, bean `dashboardService`; `SrsService.findReviewTimes` /
  `findNextReview`). The **Level** tab moved next to **Tests**; it is still the one shown while the profile has no
  level. `LanguageUIBase.component(Class)` / `show(Class)` find and select a tab.
- The **Study** tab, after **Lessons**: every deck as a batch with its due and new cards, studied in a session as
  with flash cards (`StudyComponent`, `StudyDialog`): show the answer, then grade it **Fail** / **Hard** / **Normal** /
  **Easy** (`StudyGrade`, `SrsService.grade`), which moves the SRS level of that way. A failed card can come again
  later in the same session until it passes (it stays failed): per deck (`Deck.repeatFailed`), with defaults in the
  profile (`Language.studyRepeatFailed`, no screen yet) and in the user's settings (`UserSetting.studyRepeatFailed`,
  **Settings** check box). **Undo** (Ctrl+Z) takes answers back, the newest first, and puts the levels back
  (`StudySession.undo`, `StudyService.undo`, `SrsService.restore`, `SrsState`). New service `StudyService` (bean
  `studyService`).

- Decks take grammar points too (**Add grammar**, `DeckCardType.GRAMMAR`), and the tabs **Words**, **Grammar** and
  **Writing** add their checked rows to a deck (**Add to deck**, the new `AddToDeckDialog`: an existing deck or a new
  one by name). Words and characters go on a deck *writing → reading*, *reading → writing* or both, as cards tracked
  separately (`DeckCard.direction`, column `direction` of `deck_cards` in `V1`; `name` is now `varchar(255)`).
- A reverse SRS level for words and glyphs (reading → writing; WaniKani has only writing → reading): `SrsDirection`,
  `ReversibleSrsEntity` (columns `reverseSrsLevel`, `reverseNextReview`, `reverseLastReviewed` of `glyphs` and `words`
  in `V1`, index `ix_*_reverse_review`). A reverse card starts it (`SrsService.startReviews`, due in the next lesson);
  the lessons review each way by its own schedule (`LessonItems.reviews` is now a list of `SrsReview`,
  `LessonItemRef.direction`, `SrsService.review` / `findDue` with a direction) and ask a reverse review without showing
  the writing. The Words tab, the word and glyph dialogs and the deck show the reverse level.
- Czech as a learnable language (template **Czech**): the screens of German, with prompts that ask for the diacritics
  and test the cases, the aspect of verbs and the agreement of adjectives (`Languages.CZECH`, `Czech`,
  `CzechLanguageDefinitionServiceImpl`, bean `czechLanguageDefinitionService`).
- The **Writing** tab of Japanese profiles: the hiragana, katakana (71 each) and the 2136 Jōyō kanji with their
  readings, meanings and the SRS level of the learner as a grid of cards (`GlyphCard`), filterable, editable in the new
  `GlyphDialog`; **Mass change** selects cards (check boxes, Select all / none) and gives them an SRS level at once
  (`GlyphService.setSrsLevel`). New entity `Glyph`
  (table `glyphs` in `V1`: `name`, `script` (`GlyphScript`), `srsLevel` (`SrsLevel`, the WaniKani stages), `reading` and
  the injected `details`), stored only when it differs from the static data (`GlyphService.withStored`, `burned`,
  `reset`); deleting a profile deletes its glyphs.
- New entity `Word` (table `words` in `V1`: `name`, `reading`, `level` (`CEFR`), `srsLevel` and the injected `details`
  with the meanings) and `WordService`, stored only when it differs from the static data, as `Glyph`; no UI yet.
  Japanese words come from the bundled JLPT N5-N1 word lists (about 8000 words, MIT, from elzup/jlpt-word-list:
  `JlptWords`, `JapaneseWord`), their CEFR level from `JlptLevel.toCefr()` (N5 A1 ... N1 C1). Deleting a profile
  deletes its words.
- The **Statistics** tab of every profile: days active, login streak, logins, lessons and SRS changes for the last
  7/30/90/365 days, and the active days split into words, each glyph script and grammar. New entity `DailyStatistic`
  (table `daily_statistics` in `V1`) and `StatisticsService` (`recordLogin`, `recordLesson` for the lessons to come,
  `recordSrsChange`, `lastDays`, `loginStreak`). A login is counted once per session, profile and day
  (`LoginStatistics`, from `LanguagePart.selectLanguage`); SRS changes are counted by the new service base
  `SrsServiceImpl` for every save whose level changed (new `@MappedSuperclass` `SrsEntity`, the base of `Glyph`,
  `Word` and `Grammar`). Deleting a profile deletes its statistics.
- Review scheduling for glyphs, words and grammar points, the groundwork of the lessons: new columns `nextReview` and
  `lastReviewed` of `glyphs`, `words` and `grammar_points` (in `V1`, with an index each), `SrsService.review` (a right
  answer raises the level a stage, a wrong one drops it as WaniKani does, the next review is due after the interval of
  the level: `SrsLevel.next`, `afterMiss`, `getInterval`) and `findDue`. New `LessonItemService.pick`: the new grammar
  points and words, the due reviews and a sample of known words a lesson is to be about. Levels set in the dialogs, by a
  mass change or by WaniKani are not scheduled (never due) until a lesson reviews the item.
- The **Lessons** tab of every profile: **Write today's lesson** has the model write a lesson about the items
  `LessonItemService` picks (an explanation in Markdown, then exercises as a test, one or two per item), shown in the new
  `LessonDialog`; finishing the exercises finishes the lesson and counts it in the statistics, then **Extra lesson**
  writes more. New entity `Lesson` (table `lessons` in `V1`), `LessonService`, `LessonGenerationService`, `TestType.LESSON`,
  the prompt `LanguageDefaults.createLessonPrompt` (`LanguageService.getCreateLessonPrompt`), and
  `LanguageDefinitionService.createTest` with a test type and `instructions` (a new `{{instructions}}` block in the
  create test prompt). Deleting a profile deletes its lessons.
- Judging the answers of a test: `TestQuestionHandler.judge` (single and multiple choice, word order, the reading of a
  kanji) and the new `TestJudgingService`, which has the model judge the written answers with a feedback (prompt
  `LanguageDefaults.judgeAnswersPrompt`, `LanguageService.getJudgeAnswersPrompt`) and saves the verdicts and the score.
  Finishing the exercises of a lesson judges them and completes the lesson (`LessonService.complete`): every item moves
  its SRS level and gets its next review; the lesson dialog shows the score, the level changes and the feedback
  (`Lesson.getOutcomes`, `LessonItemOutcome`), and **Judge the answers** retries a failed judging.
- Practising lessons again: a finished lesson has **Repeat the exercises** (a new attempt at the same exercises,
  judged and scored) and **New exercises** (`LessonGenerationService.createPractice`: a lesson of the new kind
  `PRACTICE` with the same items and explanation, the model writes only the exercises); the Lessons tab has
  **Practise my mistakes** when items were answered wrong in the last 14 days (`LessonService.findMistakes`,
  `LessonGenerationService.createMistakesLesson`: a lesson of the new kind `MISTAKES` whose explanation explains them
  again, a `{{mistakes}}` block in the lesson prompt). Practice doesn't move SRS levels (`LessonKind.movesSrs`). New
  `LessonItemService.resolve` finds the items of a lesson; profiles with their own lesson prompt need the
  `{{mistakes}}` block added to get the mistakes explained.
- A chat with a tutor after a lesson: **Talk about it** on a finished lesson opens a `ChatDialog`, where the model
  (streamed) talks with the learner in the language at their level about the items of the lesson, gives the ones they
  got wrong another go and corrects mistakes in a "Correction:" line. New `LessonChatService.chatFor`, the prompt
  `LanguageDefaults.lessonChatPrompt` (`LanguageService.getLessonChatPrompt`), the column `lessons.chat_id` in `V1`
  (`Lesson.chat`, deleted with the lesson) and the extended attribute `FreeChatMessage.role` (`USER` / `ASSISTANT`).
- The **Free chat** tab: the free chats of the profile newest first with their topic (`FreeChatService.findFreeNewestFirst`,
  without the chats of lessons), **New chat** (an optional topic, then the model; `createFreeChat`), a click opens the
  chat in `ChatDialog`, the bin deletes it to the trash. The conversation partner gets the new prompt
  `LanguageDefaults.freeChatPrompt` for Japanese and German (replaces the empty `freeChatTemplate`; profile key
  `defaults_freeChatPrompt`; `LanguageService.getFreeChatPrompt`), filled by `FreeChatService.writeRootPrompt` with the
  learner's level and notes, the topic, known words and the items due for review. Chats of any kind are answered by
  `FreeChatService.reply` (streamed, with `ChatCallback`).
- The **Words** tab of every profile: the default words of the language (the JLPT lists for Japanese) with the stored
  ones and the learner's own in a sortable grid (word, reading, meanings, CEFR level, SRS level, next review), filtered by
  text, CEFR level and **Only words I study**; `WordDialog` edits the meanings, level and SRS level, adds a word of the
  learner's own (refused when the profile has it), resets a changed default and deletes an own word to the trash.
- The **Grammar** tab of every profile: the grammar points of the learner in a filterable grid (CEFR level first), made
  and edited in `GrammarDialog` (pattern, reading, meaning, CEFR level, SRS level, explanation, examples). New entity
  `Grammar` (table `grammar_points` in `V1`: `name`, `level`, `srsLevel`, extended `reading`, `meaning`,
  `explanation` and the injected `details` with the examples) and `GrammarService` (`findByName`, `isDuplicate`; the
  pattern is unique in a profile); deleting a profile deletes its grammar points.
- The **Decks** tab of every profile: decks of cards (new, rename, delete) with **Add words** / **Add characters**
  (`DeckPickerDialog` over the words and glyphs of the language, `DeckItems`); the Writing tab's mass change adds the
  selected characters to a deck. New entities `Deck` and `DeckCard` (tables `decks`, `deck_cards` in `V1`; a card is a
  loose link to a word by name and reading or a glyph by script and name), `DeckService`, `DeckCardService`; deleting a
  deck deletes its cards, deleting a profile its decks. `LanguageUIBase.getGlyphScripts` / `getDefaultGlyphs` /
  `getDefaultWords`, `Glyph.getMeanings`, the `SrsBadge` component.
- WaniKani synchronization (`WaniKaniService`): takes the SRS levels of the Jōyō kanji and of the vocabulary (as
  `Word`s: the JLPT word with the same form and reading, else a new word with WaniKani's readings and meanings) over
  from a WaniKani account; the API key is kept encrypted in the profile (`JapaneseSettings`). `SyncResult` has
  `vocabularyAssignments` and `wordsUpdated`; `JlptWords.findExact`.
- The setting **Hide the meanings and furigana of burned kanji** of Japanese profiles: the meanings of burned kanji and
  the furigana over words whose kanji are all burned are covered until clicked. New `AnnotationConcealer` of
  `LanguageStringComponent` (`setAnnotationConcealer`, `setDefaultConcealer` per UI, `Furigana.concealBurned`) and
  `LanguageUIBase.createAnnotationConcealer` / `updateAnnotationConcealer` / `profileSaved`.
- `-Dlingollm-autologin=<login>` (desktop app: `--lingollm-autologin <login>`): that user is logged in without the login
  screen, but only when they have no password (otherwise, or when the user is missing or locked, the login screen is
  shown). New `LingoLLMConfiguration.getAutologin` and `Main.autologinUser` (a new `@Extendable` method).
- The grade test can be taken: **Take Grade Test** (tab *Level*) has the model write the test (the default model of the
  user, the only one they have, or one chosen from a list) while the new modal `TestGenerationDialog` shows a progress bar,
  how many questions are written and how many are left, and a **Stop Generation** button, then opens the test in the
  new `TestDialog` (a window on a desktop, the whole screen on a phone; one question at a time,
  *Previous*/*Next*/*Finish*, an **I don't know** check box under every question). The answers are only collected for
  now, judging them is not there yet.
- `TestQuestionHandler.render()` (the component of a question for the test dialog) and `getAnswer()` for every kind of
  question (an index, a JSON list of indexes, a text), `TestQuestionGroupHandler.render()` for what a group shows above
  its questions. Both are new abstract/final methods: question handlers of extensions have to implement them.
- `LanguageStringComponent`: shows a `LanguageString` with its annotations (furigana as `<ruby>`), can hide annotations
  with an `AnnotationFilter` (`Furigana.hideOver(kanji)`) and takes `Annotator`s for other kinds of metadata.
- `TestQuestionResult.dontKnow` (extended attribute, `false` by default): the learner said they do not know the answer.
- Japanese level test: 10 more questions, `KanjiReadingFactory` / `KanjiReadingHandler` (a single choice question: the
  reading of the `targetKanji` of a `sentence`; the model writes the furigana of the whole sentence as always and the
  question hides the ones over the target), their levels spread over A1-C2 with the kanji of the JLPT level that is
  about the same (N5 for A1 ... N1 for C1 and C2).

- `-Dreinitialize-with-sql=/path/to/file.sql` (desktop app: `--reinitialize-with-sql <file>`): before the database exists
  `LingoLLMConfiguration` wipes the content of the application folder (not `secret.key`, the installed extensions or the launcher's `desktop/` folder), Flyway creates and
  migrates the database, the SQL file is run on it in one transaction, and the application continues. Nothing is deleted
  when the file is not readable. `BEGIN`/`COMMIT` lines of the file (a `sqlite3` dump) are ignored.
- Tests are written by the model: `LanguageDefinitionService.createTest(language, ai, name, requests, callback)`
  (any test) and `createGaugeTest(language, ai, callback)` (the level gauging test) are asynchronous, return a
  `CancellationToken` and ask the model for the whole test in one request (all the kinds of questions in one schema, so
  the model sees the test at once and the instructions are sent once: with Claude Sonnet a level test costs about 40%
  less and takes about a third less time than three questions per request); an answer that is not what was asked
  (wrong kinds or order, an invalid question, no furigana in Japanese...) is asked for again with the problems, up to 3
  times, and the test is saved as one `Test` in one group, with its `TestQuestion`s, only when all of them are valid.
  The callback (`LanguageDefinitionService.TestCallback`, was `GaugeTestCallback`) also gets `onProgress(done, total)`
  (0 at the start, all when the questions are accepted).
  Every `TestQuestionRequest` has the CEFR `level` of the question; the level gauging test is 21 questions (6 about a text,
  15 others: single and multiple choice, writing and word order), the levels of each section spread evenly over A1-C2
  (`spreadLevels`). Languages can add questions between the sections and at the end (`questionsBetweenSections`,
  `questionsAtEnd`, `questionKinds` in `BaseLanguageDefinitionService`). The reasoning of the model is kept in
  `Test.reasoning` (the answer is streamed, so the reasoning comes with it).
- New kinds of questions: `WritingQuestionFactory` (the learner writes an answer, the model gives a sample one) and
  `WordOrderQuestionFactory` (the model gives the segments of a sentence in the correct order, the code shuffles them).
- Prompts are Handlebars templates (`{{variable}}`), rendered by the platform's `TemplateService` with its macros
  (`processTemplate(template, new PromptData(values))`; a value whose name is also a macro, such as `description`, is
  read as `{{this.description}}`).
  `LanguageDefaults` holds the create test prompt of each language (`getCreateTestPrompt`), one generic prompt that writes
  the questions asked for whatever the test is for; `Language.defaults` is now a `LanguageDefaults` with what the user
  changed, and `LanguageService.getCreateTestPrompt` takes the profile's own text when it is set and the default of the
  language otherwise.
- `LanguageDefinitionService` (what the application knows about a learnable language) with `BaseLanguageDefinitionService`
  and one implementation per language (`JapaneseLanguageDefinitionServiceImpl`, `GermanLanguageDefinitionServiceImpl`).
- `TestQuestionHandler.getLlmSchema()` (JSON schema of what the model writes for a question, extensions that add
  question types can override it), `getLlmTypeName()` and `TestDefinitionSchemaGenerator`, which builds the schema of a
  whole test from a list of handlers. The data classes of the questions describe their fields with `@LLMField`.
- Language profiles have the level the user says they have: `Language.userGrade` (`CEFR`, A1-C2, each with a short
  description for the model) and `Language.userGradeFineDetails` (free text). The levels have localized names
  (`ENUM_CEFR_*`, `Localization.getCefrLevel`).
- The *Learning* tab of a language profile is a tab sheet of `LanguageUIComponent`s built by `LanguageUIBase` (also on a
  phone): **Level** (`GradeUIComponent`: the CEFR level, the user's impressions, a *Take Grade Test* button and a save
  button; the button only says the test is not available yet) and **Free chat** (`FreeChatComponent`, empty for now). A
  profile without a level has the other tabs frozen until the level is saved. A language adds its own tabs by
  overriding `LanguageUIBase.createComponents()`. `LanguageUIComponent` has a new `refresh()`.
- Tests: language bound entities `Test`, `TestQuestion`, `TestResult` (an attempt) and `TestQuestionResult` (an answer)
  with their repositories and services (tables added to `V1`). Deleting a test, soft or hard, deletes its questions,
  attempts and answers; deleting an attempt deletes its answers; deleting a language profile soft deletes them too.
- `LanguageString` is read only and carries metadata: a list of `LanguageStringMetadata` (type, `[start, end)` over the raw
  string, a string value whose meaning belongs to the type) kept apart from the text. Create it with
  `LanguageString.builder()` / `LanguageString.of(...)`; any number of metadata may be added. For Japanese,
  `Furigana` adds and reads metadata of the type `furigana` (the value is the reading, not checked: a model may answer
  with anything).
- Question groups: `TestQuestionGroup` (a group of questions of a test that share something, e.g. a text to read; the
  questions are ordered by the ordinal of the group, then their own) with `TestQuestionGroupService`. Like questions,
  groups have a factory (`TestQuestionGroupFactory`, resolved by `TestQuestionGroupFactoryRegistry`; built-in
  `PlainGroupFactory` and `ReadingTextGroupFactory`), so extensions can add group types (audio...). Deleting a test
  deletes its groups too (table `test_question_groups` and column `test_questions.questionGroup_id` in `V1`).
- Test questions: `TestQuestion.testQuestionFactory` names the `TestQuestionFactory` (`SingleChoiceFactory`, `MultipleChoiceFactory`,
  `ReadingComprehensionWithSingleChoiceFactory`, `ReadingComprehensionWithMultipleChoicesFactory`) and `TestQuestionFactoryRegistry` resolves and caches factories by class name. Extensions register
  their own factories with `register` and remove them with `unregister` when unloaded.
- `@ExtendedAttribute(inject = true)` also works on POJO fields (and lists, maps...), not only on `JsonObject`: they are
  converted with Gson, an object is flattened by its top-level properties.
- The extensions of [llm-vaadin-commons-extensions](https://github.com/Enerccio/llm-vaadin-commons-extensions) 2.0.0
  (git submodule `llm-vaadin-commons-extensions`, built by the root build): **Gemma 4 tools fix** (results of function
  calls go to Gemma 4 models with the role `tool_responses`), the Anthropic, Google Gemini and xAI Grok providers,
  Chinese texts of the platform and others.
- Language profiles: the **Learning** tab has a selector of the user's profiles (a template - Japanese or German -
  with a name and a note, flags included) and a **+** button that opens the **New language** dialog. A user without a
  profile has to create the first one before the workspace is usable. The last profile is remembered
  (`UserSetting.lastLanguage`) and opened at the next login (`Language`, `Languages`, `LanguageService`,
  `LanguagePart`, `LanguageCreationDialog`, `LanguageUI`).
- The language profile of the session is the session-scoped bean `language`, defined like `user`;
  `LanguageBoundServiceImpl.save` gives a new object without a language the one of the session
  (`LanguageBoundEntity`, `LanguageBoundService`).
- Free chats (data model only, no screen yet): `FreeChat` and `FreeChatMessage` - messages form a tree through `parent`
  and their attachments are loose links (resource uuid and caption in the extended content, no foreign key to the
  resource). Soft delete of a profile or a chat takes the owned chats and messages with it; a message can be deleted
  permanently from the trash, its children move to its parent.
- From the platform: users and login with saved logins, throttling and administrators, per-user permissions (an
  administrator gives a user **Create AI** in *Admin → Users → Permissions* so they can add their own inference
  providers); inference providers (OpenAI compatible, API keys encrypted, *Test Connection*), shared providers with
  per-user token limits and usage; the Resources, Trash and Admin tabs (users, database backups on a schedule, cleanup
  of deleted data, extensions); OSGi extensions (`ApplicationExtension`) with `@Extendable` hooks, woven at build
  time, and `@PublicAPI` signatures; inference (`stream`, `infer`, function calls); a `/health` endpoint and the build
  info footer. The desktop app, the Docker image and the phone layout are LingoLLM's.
- Localization: LingoLLM's keys are `LL_L` with the English texts in `LingoLLMLocalizationBundleEN`, on top of the
  platform's `L` and its bundles; other languages of the interface come as extensions.
- Migration `V1` (all tables: the platform's, then LingoLLM's).

- The grade test is recorded while it is taken: `TestResultService.start(test)` creates the `TestResult` as soon as the
  test is written, and the `TestDialog` (new constructor `TestDialog(test, result)`, `setOnClose`) records the answer of a
  question when it is left (`TestQuestionResultService.record(result, question, answer, dontKnow)`: the first answer
  creates the `TestQuestionResult`, going back rewrites it). `TestResult.finished` is set on Finish.
- An unfinished grade test can be continued after a refresh or a closed window: **Take Grade Test** is replaced by
  **Continue Grade Test** (opens at the first question without an answer, the other answers are put back with the new
  `TestQuestionHandler.setAnswer(String)`, which does nothing by default and is implemented by the single choice, multiple
  choice, writing and word order questions) and **Discard Grade Test** (deletes the test with its attempt and answers).
  `TestResultService.findUnfinished(language, type)`. New texts `LABEL_CONTINUE_GRADE_TEST`, `LABEL_DISCARD_GRADE_TEST`,
  `MSG_CONFIRM_LEAVE_RECORDED_TEST`, `MSG_CONFIRM_DISCARD_GRADE_TEST`.
- The grade test sets the level: **Finish** has the answers judged (the written ones by the model) and the level read
  from them is saved as the level of the profile. Every question keeps the CEFR level it was written for
  (`TestQuestion.level`, an extended attribute); a level is passed with 60 % of its points and the result is the highest
  level passed with all below it passed (`GradeTestService`, `evaluate` / `apply` / `levelOf`). The tab *Level* shows the
  level and the points by level of the last grade test, and **Evaluate Grade Test** judges a finished test again when its
  judging failed. Grade tests written before take the levels of the language's test
  (`LanguageDefinitionService.getGaugeTestLevels`). The judge prompt gets the level of every question (and for the grade
  test none of the learner). New `TestResultService.findLatestFinished`, texts `LABEL_EVALUATE_GRADE_TEST`,
  `MSG_GRADE_TEST_LEVEL`, `MSG_GRADE_TEST_LAST`, `MSG_JUDGING_NO_MODEL`; `MSG_GRADE_TEST_NOT_AVAILABLE` is gone.
- The grade test is evaluated by the model in one request (new prompt `LanguageDefaults.evaluateGradeTestPrompt`,
  `LanguageService.getEvaluateGradeTestPrompt`): it judges the written answers, accepts another correct word order,
  explains every question (`TestQuestionResult.feedback`) and writes the impressions (new `TestResult.impressions`), which
  fill the impressions of the profile (replacing those of an earlier grade test, below what the learner wrote). The new
  `TestResultDialog` shows the result (every question as answered, the learner's answer, the correct one and the
  explanation); **Show Result** in the tab *Level* opens it again. New `TestQuestionHandler.getContextText`,
  `getChoiceTexts`, `getCorrectAnswerText`, `describeAnswer`, `hasOtherCorrectAnswers` (plugins with their own question
  handlers can implement them), `TestResultService.findFinished`, `TestDialog.sizeForScreen(Dialog)`, texts
  `LABEL_GRADE_TEST_RESULT`, `LABEL_SHOW_RESULT`, `LABEL_CORRECT_ANSWER`, `MSG_GRADE_TEST_RESULT_LEVEL`.
- The **Tests** tab of every profile: every attempt at its tests (grade tests, lesson exercises, other tests), newest
  first, with the date, the type, the name, the result (the level and the points of a grade test, the points of the
  others) and the right answers; the impressions of a grade test under its row; **Show Result** opens the detailed
  result (`TestResultDialog`, which shows the score of a test that is not a grade test). New
  `TestHistoryService`, `TestResultService.findAll`, `TestType.getLabel()`, `TestResult.questionCount` /
  `correctCount` / `partialCount` (kept by the judging) and `level` (kept by `GradeTestService.apply`, extended attributes:
  the list loads no answers), texts `LABEL_TESTS`, `LABEL_DATE`,
  `LABEL_RESULT`, `LABEL_RIGHT_ANSWERS`, `ENUM_TEST_TYPE_*`, `MSG_NO_TESTS`, `MSG_TEST_NOT_FINISHED`,
  `MSG_TEST_NOT_JUDGED`, `MSG_POINTS`, `MSG_RIGHT_OF`.
- `Test.type` (`TestType`: `GRADE`, `REGULAR`, column `test_type`): `createGaugeTest` makes a `GRADE` test, `createTest` a
  `REGULAR` one. `TestResult.finished` (column). Both are in `V1` (the database has no release yet): a development
  database needs to be created again, `dev.sql` has the column `test_type` of its test.

### Changed

- **Study order:** by default the due cards of a session go from the lowest SRS level up, shuffled within a level,
  instead of by due time (cards learned together came in the order they were added); the new cards are the first ones
  of the deck, shuffled.
- **The tabs of a language profile are a dock** (the platform's `TabDock`): on a computer a tab can be dragged into a
  sheet of its own beside or under the others; no tab can be closed or minimized. The profile keeps the arrangement and
  the tab each sheet shows (view settings `workspace.dock` and `workspace.tabs`; `workspace.tab` of older profiles is
  still read). The phone keeps one tab sheet. Plugins: `LanguageUIBase` has a `TabDock` instead of a `TabSheet`, and
  several `LanguageUIComponent`s can be entered at once.
- **Updating from Admin → Update**: the update watcher (`tools/update-watcher`: `watch.sh`, and `install.sh` for its
  systemd units `lingollm-update.service` / `.path` / `.timer`) runs `rebuild.sh` when the tab asks for an update and
  writes the branch, the newest commit and the result of the last update for the tab. `rebuild.sh` / `rebuild.bat`
  update the branch the checkout is on (its upstream), build again after a failed build (`.rebuild-deployed`), take
  `--stop-first` for a small server and, run as root, run Git as the owner of the checkout.
- `rebuild.sh` / `rebuild.bat` build the extensions that come with LingoLLM (Anthropic, Google Gemini, xAI Grok, prompt
  history; the stage `extensions` of the `Dockerfile`, `docker-compose.extensions.yml`) and install them into
  `data/extensions`, replacing their older versions; the old container keeps running while the image is built.
- **Light theme**: a button beside the interface language selector (computer and phone) switches between the dark and
  the light theme; the choice is saved in the account (the platform's `ThemeSwitch`; `createFooter` of
  `DesktopWorkspace` and `PhoneWorkspace` has the local `languageRow`).
- **The login page in the browser's language** (the first language of the browser that is installed); a user who
  has not chosen a language keeps it after logging in. Pages served over plain HTTP copy to the clipboard too.
- **Faster Docker builds** (`rebuild.sh`, `docker compose build`): the libraries of every module are downloaded
  (`dependency:go-offline` over the POMs alone, the stage `poms`) before any source is copied, so a change of the
  sources downloads nothing again; the extensions are built in one Maven run without compiling their tests.
- The correction of a mistake in a free chat or the chat of a lesson is no longer the first line of the model's
  answer: the learner's message gets a mark that shows it in a popover (`TutorReply`). The prompts ask for the
  correction as a paragraph followed by an empty line.
- Japanese readings the model writes in brackets after a word, 普段（ふだん）, are shown as furigana over the word
  in free chats, lesson chats, lesson explanations and grammar explanations (`Furigana.bracketsToRuby`).
- **Synchronize with WaniKani** shows a progress dialog with the step that runs and how many items are read, until
  the synchronization ends. Plugins: `WaniKaniService.synchronize(language, apiKey, SyncProgress)` reports the steps
  (`SyncStep`).
- LingoLLM is built on llm-vaadin-commons instead of its own copy of Marginalia's platform: the classes it shared with
  Marginalia (users, AIs, inference, settings, resources, trash, backups, extensions, the generic UI, `CssStyles`,
  `JavascriptLibrary`, `UIUtils`...) are gone from `com.github.enerccio.lingollm` and are the platform's
  (`com.github.enerccio.llm.commons`). For plugins: the extension interface is the platform's `ApplicationExtension`
  (`LingoLLMExtension` is gone), LingoLLM's text keys are `LL_L` and its CSS classes `LingoLLMCssStyles`, the
  `@Extendable` classes are woven at build time (no agent, the JVM options for it are no longer needed), and the only
  plugin of the repository (`lingollm/plugins/gemma4toolsfix`) is replaced by the one of llm-vaadin-commons-extensions.
  The root build builds the platform, the application and the extensions; clone with `--recurse-submodules`. Logging
  is logback (`logback.xml`) instead of log4j.
- Whether a user who is not an administrator can add inference providers is the per-user permission **Create AI**,
  off by default; the setting *Users can create their own models* of the Users tab is gone.

- Japanese furigana is no longer part of the generation of the questions: the model writes the questions as plain texts
  (`getLanguageStringSchema()` of Japanese has only `rawString`, the furigana check of `checkLanguageString` is gone) and
  after the questions are accepted a pass of its own adds the furigana to the texts that have kanji. The model sees only those texts (the same text once) and writes each of them again in kana,
  `{"reading": "..."}`: the text with every kanji replaced by its reading in hiragana, everything else copied. The new
  `KanaAlignment` lines the reading up with the text (what is not a kanji is an anchor; katakana, full width and the
  particles は/へ/を written as they sound still match) and every run of kanji gets the kana between its anchors as
  furigana, so the model picks no words and counts no characters: a local Gemma 4 31B got 117 of 118 texts of tests right on
  the first try, in half the tokens of listing the words. A `targetKanji` is one run, kana inside it too
  (食べ物), so its furigana is never split. A reading that does not fit is rejected with the place where it stops fitting,
  and the pass is asked again up to
  `MAX_ATTEMPTS` times. New prompt
  `LanguageDefaults.getAnnotateTextsPrompt` / `LanguageService.getAnnotateTextsPrompt(language)` (Handlebars: `texts`,
  `textCount`, `wholeWords`, `problems`; blank for a language without the pass, like German) and the hooks
  `needsAnnotation`, `annotatedTextSchema`, `wholeWords`, `readAnnotatedText` in `BaseLanguageDefinitionService`.
  `Furigana.hideOver` hides the furigana over the kanji of the target (`Furigana.kanjiCore`), so 食べる is hidden by the
  furigana over 食.

- The word order question is written by the model as one `sentence` cut by `|` (`Ich|heisse|Anna.`) instead of a list of
  `segments`; the application makes the segments (the stored data is the same, the program still shuffles them). New
  `TestQuestionHandler.normalizeLlmData(JsonObject)` (does nothing by default, called on what the model wrote before it is
  read; question kinds of extensions can use it for a simpler form too).

- The model writes a whole test in one request instead of three questions of one kind at a time
  (`BaseLanguageDefinitionService.BATCH_SIZE` is gone, and so is the prompt variable `previous`, the questions written so
  far): the schema offers all the kinds of the test (`oneOf`), the model sees the whole test at once and the instructions
  are sent once. Measured with Claude Sonnet: a German level test 1 request instead of 7 (about 40% cheaper, 70 s instead
  of 106 s), a Japanese one 2 instead of 22 (questions and furigana). A rejected answer means the whole test is written
  again, and the progress bar moves only at the start and the end.
- The prompt of the test no longer lists the kinds of questions itself: every handler describes its kind
  (`TestQuestionHandler.getLlmDescription()`, empty by default, so kinds of extensions keep working) and the prompt
  inserts the description of the kind asked for (`{{#each kinds}}`, variable `kinds` with `name` and `description`;
  `promptVariables` takes the handlers of the kinds). The Japanese prompt lost its paragraph about kanji questions, it is
  the description of `KanjiReadingHandler` now.
- llm-vaadin-commons updated to the state after its audit of November 2026 (still 1.0.0, no schema change). Among what
  users notice: a restore brings back only what the same delete took, logins are checked as folder names, a reload no
  longer logs the user out, *Save login* is no longer offered (and old saved logins are refused) when the configuration doesn't allow saved
  logins, and the trash skips
  another user's object instead of failing. Extensions import `ExtensionService` from `extensions` and `UIPushGuard`
  from `ui` (see the platform's CHANGELOG). llm-vaadin-commons-extensions updated with it; it now also has the name
  generator, name provider, place provider and prompt history extensions (moved from Marginalia).
- llm-vaadin-commons updated to its card arbiter of a GPU (*Admin → GPUs*): a GPU can take turns with other programs
  through gpu-control's `/gpu/lease`, and a GPU lock names the models and containers the card must hold for it. `V1`
  gets the platform's columns `gpus.arbiter_url`, `gpus.arbiter_token`, `gpu_locks.card_models` and
  `gpu_locks.card_containers` (its test migration `V5`); llm-vaadin-commons-extensions updated with it (the Chinese
  texts of the arbiter).
- llm-vaadin-commons updated to its login of clients (no schema change: the kind of an `ApiKey` is an extended
  attribute) and llm-vaadin-commons-extensions with it (the Chinese texts). The platform has a new module
  `llm-vaadin-commons/protocol`, built before it by the root build (`-pl lingollm -am` does it). Plugin API: `ApiScope`
  is an interface with the same constants (`READ`, `WRITE`, `UPDATE`, `EXTENSIONS`; `ApiScopes` registers more),
  `AdminPart.create` has the local `apiAccessTab`; `DialogShortcuts.submitWith(button, busy, fields...)` makes the
  keys do nothing while `busy` says the button's work runs.
- The soft delete of a profile, a chat or a test deletes what belongs to it row by row instead of with one bulk
  update, so every row gets the restore point of the delete (`JpaLanguageBoundRepository.softDeleteWhere`): restoring a
  profile leaves a chat that was deleted on its own before in the trash. Without it, such a chat's messages blocked the
  restore of the whole profile.

### Fixed

- **A double click on the button of a dialog runs it once** (platform): the main button of a dialog that closes (Save,
  Create, Send) is disabled once the dialog closes, so a double click no longer saves or creates twice.
- **Texts in your language outside a page request** (platform): what the page showed after work in the background or
  in the rows of a table sent later (a label, a badge) could be in English on a page in another language.
- **Saved logins survive a restart with several tabs open** (platform): the tabs that came back together no longer
  log each other out; a saved login now expires when it is not used for its lifetime.
- **Stopping a generation stops counting its tokens** (platform): a model server that loads the model on demand no
  longer holds a stopped generation until the model is loaded.
- **Furigana in the translation exercises**: in a Japanese profile the model's Japanese (the good translation, the
  correction, the help and the quoted words of the explanations) had no furigana. The prompts now have the model write
  the readings in brackets after every word with kanji (as in the stories), and the exercise draws them as furigana,
  covered over the kanji you burned when the profile hides burned kanji (a click shows the reading). The model that
  grades or helps reads the Japanese without the readings. Exercises written before have none: write new ones.
- **Pairing a phone behind a reverse proxy that ends TLS**: **Pair a device** put the `http://` address the server
  sees into the QR code, and the proxy's redirect to `https://` turned the app's sign-in into a GET ("Use POST"). The
  dialog now takes the address the browser shows and the OAuth links honor `X-Forwarded-Proto` (llm-vaadin-commons at
  1543bc4, which also brings the password grant of the device login and charts that follow a theme switch); the iPhone
  app repeats a call redirected to the same server as it was (method, body, headers).
- **iPhone app version**: TestFlight showed 1.0 (1); the app now has LingoLLM's version and the build number of
  `testflight.sh`.
- The long pause of the Docker build after the application is built (`rebuild.sh`, before the extensions): the builder
  stage deletes the frontend tooling and the build's leftovers in the step that makes them, so they are not written
  into the image layer, as Marginalia's does.
- A field of a profile (or of anything with extended attributes) set to empty kept its old value on the object the
  save returned, and a later save of that object brought it back; fixed in the platform
  (`ExtendableEntityListener.keepCleared`).
- Enter pressed twice in the topic of a new free chat started two chats (fixed in llm-vaadin-commons
  `DialogShortcuts`, for every dialog sent with Enter).
- In a chat, *You* ran into the text of the learner's message.
- The tests of Czech and German could not be written with Claude (the Anthropic extension): the API rejected the schema
  as a grammar too large, because every text in it had an optional `metadata` list of annotations. A text the model
  writes is now only its `rawString` for every language, as it already was for Japanese
  (`BaseLanguageDefinitionService.customizeLanguageStringSchema`; a language that wants annotations puts them back).
- The correct choice of a choice question was always the first one shown: the model writes it first and the choices
  were shown in that order. They are now shown in a random order (`TestQuestionHandler.shuffledIndexes`, also used by
  the word order questions); the stored data and the answers (the stored indexes) are unchanged, so tests written before
  are fixed too.

- Tests, lessons and the judging failed with Claude (the bundled `anthropic` extension): the API rejected the schema
  of the answer (`minItems` above 1 and other limits it doesn't take). The extension now sends a schema it accepts and
  the answers are still checked against the full one.

### Known issues

- The **Permissions** dialog offers every permission of the platform, also those of features LingoLLM doesn't have
  (help assistant, agents, notifications, version history); only **Create AI** does anything.

- A test is one request with all its kinds of questions in a `oneOf` schema. Providers that do not keep the alternatives
  of a `oneOf` apart (Gemini wrote the body of one kind for all) get their answers rejected and the test fails after 3
  attempts. Small models (Claude Haiku) write reading questions without their text, which the checks do not catch.
- The test dialog and the rendering of the questions are checked by tests of the component tree only, not in a browser.
- There is no chat or lesson screen: nothing in the application sends requests yet (the inference layer is there and
  tested), so no token limit is applied and no usage is counted in practice.
- The learnable languages (Japanese, German) have an empty screen; their defaults (`LanguageDefaults`) are empty.

[Unreleased]: https://github.com/Enerccio/LingoLLM/commits/master
