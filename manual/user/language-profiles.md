---
label: Language profiles
order: 850
icon: globe
---

# Language profiles

A **language profile** is one language you learn. You can have several, also of the same language (for example
*German - work* and *German - travel*): each one keeps its own things apart from the others.

A profile has:

| Field            |                                                                                                    |
|------------------|----------------------------------------------------------------------------------------------------|
| **Template**     | The language: **Japanese**, **German** or **Czech** for now. The template decides the flag and which screens the *Learning* tab shows. It cannot be changed later. |
| **Profile name** | Your own name for the profile. It starts as the name of the template.                              |
| **Note**         | Free text shown below the name in the selector, for example *evening class*.                       |

## The first profile

A new account has no profile. The first time you open the workspace, the **New language** window opens and does not
close until you create one: pick the **Language**, change the **Profile name** if you want, and click **OK**.

## Switching profiles

The selector at the top of the **Learning** tab lists your profiles with their flags and notes. Choose one to work in
it. LingoLLM remembers the profile you left on and opens it again at the next login. Whatever you create while a profile
is selected belongs to it.

The **+** button next to the selector opens **New language**, where the existing profiles are listed above the form.

The gear next to it opens **Profile settings** of the selected profile: its name and note; the **Model** that writes
everything for this profile (lessons, tests, chats, stories, grammar), when it should not be the models of your
**Settings**; under **Models by task** a model for one kind of task of the profile (chats, lessons, tests, grading
answers, stories, grammar), e.g. a strong model for tests and a cheap one for grading, or a provider with prompt
caching for chats and one without it for the rest (see [Which model does a task](#which-model-does-a-task));
for the **Study** tab whether
failed cards come back in a session (*Default* follows your **Settings**) and **New cards per session**; and for a
Japanese profile **Kana input** (on by default): the fields where you type Japanese answers (grammar reviews, written
answers in tests and lessons) turn romaji into kana as you type, as WaniKani and Bunpro do: *ka* → か,
*kka* → っか, *nn* (or *n'*, or *n* before a consonant) → ん, *-* → ー. A word from a capital letter on stays as you
type it, with the *-*, *.* or *,* right after it, so names and abbreviations can be written in Latin letters: *Tokyo*,
*TV womiru* → TV をみる, *deVTES* → でVTES. Turn it off when you type with a Japanese keyboard (IME): here, or with
the **あ** button at the end of an answer field (it shows **A** while kana input is off), which changes this setting
too. **On'yomi in hiragana** (off by default) shows the on readings of kanji in hiragana instead of katakana: on
the kanji cards of **Writing**, in the editor of a kanji (what you type there in hiragana is kept in katakana) and in
the **Study** sessions. It changes only how they are shown, so you can turn it off again at any time; the filter of
**Writing** finds an on reading typed either way. Under **Topics**, **Write the next lessons overnight** (on by
default) and **From the hour** (3 when empty, the server's time) say when the next lesson of a topic is written for you
(see **Topics** below); **Reviews after a lesson** (5 when empty) and **Sentences to translate after a lesson** (2)
say what follows the exercises of a topic's lesson, 0 for nothing. **Delete profile** deletes the profile with everything in it (lessons, tests, words, grammar, decks,
notes, statistics) to the trash; another profile opens, or **New language** when it was the last.

Each profile remembers how you left its tabs: the tab you were on (while the profile has no level the **Level** tab
leads anyway), the filters and the sorting of **Words**, the filter and SRS filters of **Grammar**, the sub-tab, filters
and kanji order of **Writing**, the category of **Notes**, the period of **Statistics** and the sorting of **Tests**.
Switching profiles or logging in again opens them as they were.

!!!
The selector is part of the *Learning* tab, so you cannot switch while another tab is open; the other tabs
(*Settings*, *Inference Providers*...) are the same for all profiles.
!!!

## Which model does a task

Every task (a chat, writing a lesson, a test or translation sentences, grading answers, writing a story or grammar) takes the first of these
that is set and that you can still use:

1. the model of the task in **Profile settings** → **Models by task**;
2. the **Model** of the profile;
3. the model of the task in **Settings** → **Models by task**;
4. the **Default Model** of your **Settings**.

When none is set you choose one in a list, unless you have only one model. Grading the answers of a test you have just
written takes the model that wrote it when no setting names one for grading. A model you can no longer use (deleted, or
no longer shared with you) is passed over.

!!!tip Which model for what
Chats send the whole conversation with every message, so a provider that caches the start of the prompt (as the
Anthropic extension does for 5 minutes) makes them much cheaper. Tests, lessons, stories and grading are one request
each, which a cache only makes dearer: give them a provider with the cache off. A strong model is worth it for writing
tests and lessons; grading and grammar sentences often do well with a cheaper one.
!!!

## What is in a profile

Below the selector the **Learning** tab has the tabs of the profile (on a phone they scroll sideways) in this order:
**Today**, **Lessons**, **Topics**, **Study**, **Level**, **Tests**, **Exercises**, **Free chat**, **Fiction**, **Translations**, **Grammar**, **Words**, **Notes**, **Decks**, **Statistics**
(and **Writing** for Japanese).

On a computer the tabs are a dock: drag a tab by its title into a sheet of its own beside or under the others, for
example **Words** next to **Study**, and each sheet shows its own tab. Drag it back onto another sheet's tabs to put it
there again. The tabs can't be closed or hidden. Each profile remembers how you arranged its tabs and which tab each
sheet showed, and opens that way again. Until the profile has a level only the **Level** tab can be used and the tabs
can't be moved.

- **Today** - the first tab, what to do now gathered from the others. A large button at the top leads to the next
  step: reviewing the deck with the most due reviews (**Review n cards: deck**), else learning the new items of the deck
  with the most (**Learn n new items: deck**), else writing or continuing today's lesson, else practising your recent
  mistakes; when everything is done it says so. A topic you are in the middle of whose next lesson is written adds
  **Continue the topic "…": lesson n of m**. Under it is when your next review comes. Tiles show the reviews due
  now and the new items to learn of **All due cards** (click one to start that session), your day streak, your level
  (click it to open the **Level** tab), and the lessons and SRS changes of today. Below are the decks to study (up to
  three, each with **Learn new items** and **Review**), today's and your last lesson, your mistakes to practise and your three newest free chats, each
  opening its tab. **Progress** shows the words, the characters of each script and the grammar points by SRS stage
  (not learned, apprentice, guru, master, enlightened, burned), writing → reading and, once you have started it,
  reading → writing too. **Reviews in the next 24 hours** is a bar for each hour; hover over a bar for its hour and
  count. The tab is read again whenever you open it and after a study session.
- **Level** - the level you have in the language, as a CEFR level from A1 to C2, and your impressions: what you can and
  cannot do, your strong and weak points. The lessons are fitted to it. LingoLLM prefers that you take the grade test
  (**Take Grade Test**, the robot button) instead of choosing the level by hand; fill it in yourself only when you are sure.
  Click **Save** to keep it.

  **Take Grade Test** has the model write a test of 21 questions (31 for Japanese, which adds 10 questions about the
  reading of a kanji in a sentence), covering all the levels from A1 to C2. The model writes the whole test at once, which
  takes a minute or two. A window shows how many questions are written and how many are left; **Stop Generation** cancels
  it. If you have a default model in the settings it writes the test, otherwise you choose one. The test opens in a window (the whole screen on a phone) with one
  question at a time, **Previous** / **Next**, and **Finish** at the last one. Tick **I don't know** under a question
  you cannot answer instead of guessing. Your answers are saved as you go (when you move to another question or close
  the window), so you can leave the test, or refresh the page, and come back: while a grade test is unfinished the button
  **Take Grade Test** is replaced by **Continue Grade Test**, which opens the test again at the first question you have not
  answered, with your earlier answers filled in, and **Discard Grade Test**, which deletes the test and your answers so
  you can start a new one.

  When you click **Finish** the model evaluates the test in one request, which takes about half a minute (a window shows
  it working, **Stop Generation** cancels it). The choices and word orders are checked by LingoLLM; the model judges what
  you wrote, accepts a word order of yours that is also a correct sentence, explains every question and writes your
  impressions: the level your answers show, what you can and cannot do yet, what to practise. Every question was
  written for a level from A1 to C2; you pass a level when you get at least 60 % of its points (2 for a right answer, 1
  for a partly right one), and your level becomes the highest one you passed with every level below it passed too (A1
  if you did not pass A1). The level and the impressions are saved at once: the impressions replace those of an earlier
  grade test, and what you wrote there yourself stays above them.

  A window then shows the result: your level and points by level, the impressions, and every question as you answered
  it, with your answer, the correct one and the model's explanation. The line under the level shows the result of your
  last grade test, and **Show Result** opens the window again. You can still change the level and the impressions by
  hand and **Save**. If the evaluation fails or you stop it, **Evaluate Grade Test** evaluates the test again.
- **Lessons** - lessons the model writes for you. A lesson has two new grammar points and five new words. **Write
  today's lesson** takes up to one grammar point and three words you have not learned yet from what is offered (your
  **Grammar** tab and words, the easiest first; for Japanese the words of the JLPT lists), and the model chooses the
  rest itself: at least one grammar point and two words that fit your level and that you don't have yet (it is told the
  grammar points of the profile and the words you know, and what it picks anyway is left out). What it chose is added to
  your **Grammar** and **Words** tabs, not learned yet, when the lesson is saved, so a new profile has lessons right
  away. The lesson also has up to ten words, characters and grammar points whose review is due today, and some words you
  already know well, which the model uses to build its sentences. The model then writes the lesson, an explanation of the
  new grammar and words with examples, and its exercises (two for a new grammar point, one for each new word and review),
  which takes a minute or two; a window shows the progress and **Stop Generation** cancels it. The lesson opens in a window: the explanation, what the lesson is about (**New** and
  **Review**), and **Start the exercises**, which opens them like the grade test (your answers are saved as you go;
  **Continue the exercises** goes on where you left). When you finish the exercises your answers are judged: the
  choices and the word orders at once, what you wrote by the model (a window shows it; it gives a short feedback on
  each). At the last question **Grade with AI** finishes the exercises like **Finish** but has the model (you choose
  it) grade every answer: it explains each one and writes a short summary of what went well and what to practise,
  shown under the score. A wrong word order it finds correct counts as right; the other choices keep the server's
  verdict. Then the lesson is finished and counted in the statistics, and every item of the lesson moves its SRS level:
  one stage up when none of your answers about it was wrong (a partly right one counts as right), down when one was (an
  apprentice level one stage, guru and above two, as WaniKani does), and its next review is set by the new level (4
  hours at Apprentice 1 up to 4 months at Enlightened). A new item starts at Apprentice 1 either way. The lesson window
  then shows the score, **Right** or **Wrong** with the level before and after for every item, and the feedback. If
  the judging fails, **Judge the answers** tries again. Levels you set by hand, by **Mass change** or by WaniKani are
  not scheduled: such an item comes up for review only after a lesson has reviewed it. Words and characters are
  reviewed both ways on their own: *writing → reading* (the level WaniKani has) and *reading → writing* (the question
  gives the reading and meaning, you pick or write how it is written); each way has its own SRS level and next review,
  and the lesson shows *Reading → writing* next to such an item. Once today's lesson is finished,
  **Extra lesson** writes another one. Your notes marked **Send to the lesson planner** (tab **Notes**) go to the model with every such lesson. While a lesson can be written (today's or an extra one), **Focus (optional)** tells the
  model what you want it to be about, in your words (*ordering at a bakery*, *the past tense*): it builds the lesson
  around it as far as your level allows. A finished lesson can be practised again: **Repeat the exercises** gives you
  the same exercises once more (judged and scored, the window then shows the score of the newest attempt), **New
  exercises** has the model write new exercises for the same items, with the same explanation, as a lesson of the kind
  *Practice*. When you answered something wrong in the lessons of the last 14 days, the tab says how many items and
  **Practise my mistakes** writes a lesson of the kind *Mistakes* that explains them again, with exercises for each.
  An item you then get right is no longer counted as a mistake. Practice never changes SRS levels (the lesson window
  says so and shows only **Right** or **Wrong**), so you can't push an item up by practising it before its review is
  due; it still counts as a lesson in the statistics. **Talk about it** (on a finished lesson) opens a chat with a
  tutor, the model you choose: it greets you and asks questions in the language, at your level, that make you use what
  the lesson was about, and comes back to what you got wrong. When you make a mistake it corrects you in English: the
  correction is not in its answer, your message gets a red mark instead, click it to read the correction. You may also
  write in English or ask for help. Its answer appears as it is written;
  **Send** (or Ctrl+Enter) sends yours. The chat is kept with the lesson: open it again later to go on. Below, all your lessons, newest first; click one to open it.
- **Topics** - lessons about one subject you choose, gone through as one sequence: a short topic or a whole course. In **New topic** say what it
  should be about (**What should the topic be about?**: ordering in a restaurant, the past tense, talking about your
  family) and how many **Lessons** (1 to 100, 3 by default), then **Plan the topic**: the model (the one for writing
  lessons) plans the lessons, a title and a goal for each that builds on the ones before, and writes the first one; a
  window shows it and **Stop Generation** cancels it. A long course is planned 10 lessons at a time, each batch going on
  from the lessons planned before it; the window counts the lessons planned so far. Each lesson is a lesson as the **Lessons** tab writes it (new
  grammar points and words, reviews, the exercises), about its part of the plan, and is split into two or three
  sections. The topic then opens in a window that takes you through it step by step: read a section, then do its
  exercises (the questions about what the section teaches; your answers are saved as you go), then the next section.
  The exercises of the last section finish the lesson: your answers are judged as in a lesson and your SRS levels move
  (a window shows the judging when the model has to judge what you wrote). After them come a **Review** of a few due
  cards of what you learned before (in earlier lessons, topics or decks; the lesson's own items are left out), studied
  as in the **Study** tab, and a **Translation** of a few sentences about the lesson, as in the **Translations** tab;
  once the model has graded it, **Continue** goes on. When nothing is due the review says so and you go on. A lesson
  keeps the numbers of the profile's settings from when it was written. **Previous** and **Next** go back to read
  what you have done; the window opens where you left. **Plan of the topic** lists the lessons and their goals, with
  a check mark at those you finished.

  The next lesson is written for you overnight once the lessons before it are finished: from the hour of the profile's
  settings (3 at night by default) and for a few hours after, once a night, with the model for writing lessons. So
  only one lesson waits for you at a time, and the model is used at night. Until then the topic says the lesson is not
  written yet; **Write it now** writes it at once. Before a lesson is written, the model looks at how you did in your
  last finished lessons (up to 5) and adjusts the next 3 lessons of the plan to it: the grammar points and words you
  got wrong come back alongside the new ones, and where you did well it keeps going or moves a little faster.
  **Plan of the topic** shows the plan as it is now. When writing it fails the window says why; it is tried again the next
  night. Below **New topic** are your topics, unfinished first, with how far you are (**Lesson n of m**, **not written
  yet**, **failed**, **Finished**); click one to open it, and **Delete the topic** in its window moves it with its
  lessons and their translations to the trash. The lessons of a topic are in the **Lessons** tab too (kind
  **Topic**), where you can open them whole; finishing one there finishes it in the topic. A topic lesson is never today's lesson.

  A topic opens in one of two ways (**Settings → Topics open**; by default guided on a phone, the window above on a
  wider screen). **Guided** fills the screen with your tutor and one step at a time, with one big button at the bottom
  and a bar of how far you are in the topic: she says a section paragraph by paragraph (**Continue**), then the
  exercises come one per screen. **Check** saves your answer and says at once whether a choice or a word order is
  right (green) or wrong (red, with the right answer), and she nods or shakes her head; **I don't know** shows the
  answer. What you write yourself is judged by the model when the lesson ends, and a word order other than the
  expected one may be right too, so the model checks it then. After the last exercises of a lesson she looks at your
  answers (**Stop** while the model judges them) and shows your score, then goes through what you wrote, one answer a
  screen: the question as you answered it, whether it is right, partly right or wrong, the correct answer and the
  model's comment; the review and the translation open as in the
  window. At the end of the topic she lists your lessons with their scores and goes through the report the same
  way, bubble by bubble (what went well, what to work on, what to repeat, the topic to learn next), ending with **Plan
  this topic** and **Write it again**; without a report she offers **Write the report**. The guided view always shows
  where you are; the **list** button at the top right switches to the window,
  and **Guided view** in the window switches back. Both keep your place and your answers.

  When every lesson is done the window shows the score of each and offers **Write the report**: the model for grading
  looks at how all the lessons went (the scores of the exercises, what you knew and got wrong, your translations and
  what was wrong in them) and writes a **Report**: how it went, **What went well**, **What to work on**, what **To
  repeat** and a topic to learn **Next**. **Plan this topic** closes the window and puts that topic into **New topic**,
  ready to plan (change it if you like); **Write it again** writes a new report. The prompts are under **Settings →
  Prompts** (*Topic planning prompt*, *Topic revision prompt*, *Lesson splitting prompt*, *Topic report prompt*).
- **Study** - your decks as batches to study on your own, as with flash cards. The first row, **All due cards**, is
  everything of the profile due now in one session: what the lessons scheduled and the cards of all your decks (each
  item and way once). Then every deck with its number of cards and its two sessions. **Learn new items** takes the
  items you never reviewed: those a lesson started, those with a level from somewhere else (set by hand or by WaniKani
  or Bunpro) and the new ones (not learned that way yet); **New** counts them. **Review** takes the items you reviewed
  before whose review time has come; the column **Review** counts them. An item is reviewed from your first answer to
  it in a lesson or a study session on, so after it the item waits in **Review** for its next review time; taking that
  answer back with **Undo** makes it new again. Burned cards and cards due later are left out.
  **Order** says how a session of the deck orders its cards (for **All due cards** it is the profile's): *Most
  needed* (the default: the lowest SRS level first), *Order added* (as the cards were put on the deck) or *Random*.
  For *Most needed* the second box, **Same level**, orders the cards of one level: *Random* (the default, so cards you
  learned together don't always come in the same order), *Order added* or *Most failed* (the items you answered wrong
  most often in your review history first). In **Learn new items** the items a lesson started or that have a level come
  first, then the new ones: the first ones of the deck, in the same order. **Learn new items** and **Review** open a
  session over their cards. A card shows its question (the writing; for a
  *reading → writing* card the reading and meaning; for a grammar point its pattern), **Show answer** (or the space
  key) shows the rest, and you say how well you knew it: **Fail**, **Hard**, **Normal** or **Easy** (or the keys 1-4).
  Fail drops its SRS level as a wrong answer in a lesson does, Hard keeps the level, Normal raises it one stage and Easy
  two; the next review is set by the new level. **Repeat failed cards** of a deck decides whether a failed card comes
  back later in the same session, after a few other cards, until you answer it with anything but Fail. It still counts
  as failed: only the first answer of a card changes its level. *Default* follows your **Settings** (on unless you
  turned it off). **Undo** (or Ctrl+Z) takes your last answer back and shows that card again, with its level and next
  review as they were before; press it again to go further back. A session takes at most **New cards per session**
  new cards (20 unless you set it above the list or in the profile settings; 0 for none); **New** counts only those of
  them.
  A grammar point with sentences for reviews (see **Grammar**) is reviewed by typing, as Bunpro does it: one of its
  sentences with the grammar blanked. The blank shows a short cue (what is missing or its nuance, such as *advice,
  conditional*) and the word to change follows the sentence in brackets in its dictionary form, so you are tested on
  the grammar and not on vocabulary: 眠いなら仮眠を＿＿＿。(とる). Grammar split in the sentence (German *weil … bin*,
  *habe … gespielt*) has a blank for each part; type the parts separated by a space. In a Japanese profile type kana
  (romaji turn into kana). **Hint** or Space in the empty answer field shows more help, then less again: the English
  words for the blank, the whole translation (shown at first), and a short sentence about the grammar point in the
  language itself. Press Enter (**Check**):
  - Right: the answer is shown in the sentence (the article of the grammar point is behind **Definition**, which
    opens it in a popup, here and when a grammar card shows its answer), and you grade it **Hard**, **Normal** or **Easy**
    (Enter takes Normal, or Hard when you got it wrong first).
  - Wrong: it says so in red and keeps your answer, so you can fix it and press Enter again; pressing Enter again on the
    same wrong answer gives up: the right answer is shown and **Next** grades the card Fail.
  - Another grammar point that fits the sentence (〜たらいい where 〜ばいい is asked for): neither right nor wrong, a
    hint in orange steers you to the grammar point asked for and you try again.
  Some sentences accept more than one answer (another politeness level, a contraction).
- **Tests** - every test you took in the profile, newest first: grade tests, the exercises of your lessons and other
  tests. **Take new test** has the model write a test of what you have practised: ten questions about the words,
  characters and grammar points you have started learning, the ones you got wrong in the last two weeks first, then a
  mix in which the items you know less well come up more often. The test opens at once; when you finish it, the model
  grades every answer and explains it, and the result opens. The test does not change your SRS levels. If you leave the
  test unfinished, **Continue** in its row takes you back to it; if the grading failed, **Grade with AI** in its row
  tries again. Each row shows the date, the type, the name, the result (for a grade test the level it showed and the points,
  for the others the points, or *Not finished* / *Not judged*) and how many answers were right (and partly right). The
  impressions of a grade test are shown under its row. **Show Result** opens the result of a judged test: every
  question as you answered it, your answer, the correct one and the model's explanation or feedback. On an attempt that
  is not a grade test and that the model has not graded yet, **Grade with AI** has the model grade every answer and
  shows the attempt again with its explanations and summary.
- **Exercises** - the exercises of every lesson, newest lesson first, one row per attempt (and one for a lesson whose
  exercises you have not done yet, *Not answered yet*): the lesson, the date, the points (or *Not finished* / *Not
  judged*), a mark when the model graded it, and **Show Result**, which opens the attempt as in **Tests**. Click the
  arrow of a row to see its questions: the number, level, question, your answer and the verdict.
- **Free chat** - conversations in the language with a partner, the model you choose. **New chat** asks what you
  want to talk about (leave it empty and your partner chooses), then the model; the chat opens and your partner greets
  you and asks the first question. Your partner talks at your level, takes what you wrote about your level into
  account, uses the words you know and gives you chances to use the ones you are reviewing; when you make a mistake it
  corrects you in English (the red mark on your message, click it to read the correction), and you may write in
  English or ask for help. In a Japanese
  profile the readings your partner gives for harder words are shown as furigana over them. **Send** (or
  Ctrl+Enter) sends your message. When the model takes images (**Multimodal** in its settings), the picture button
  next to **Send** adds images to your next message (PNG, JPEG, GIF or WebP, up to 10 MB; the cross under one takes
  it back): ask what something is called, describe a photo, read a sign. A message may be only images. The model gets
  them where its **image position** setting puts them; a model that takes no images is only told that an image is
  there. The images are kept with your message and in the Resources tab. The list shows your chats, newest first, with
  their topic or the name you gave them: click one to go on with it, the pen renames it (an empty name shows the topic
  again), the bin moves it to the trash. The chats about lessons (**Talk about it**) are not in this list, they stay with
  their lessons.
- **Fiction** - short stories the model writes for you to read. Describe a **Plot** (characters, a place, what
  happens), choose the **Level** (your level by default) and click **Write a story**; then choose the model. It writes
  the story in the language, about as long as a graded reader of that level (120 words at A1 up to 700 at C2), with an
  English translation, and then five questions about it: four with choices and one you answer in writing. In a Japanese
  profile the readings of harder kanji are shown as furigana. The stories are listed newest first; click one to read
  it. The plot is shown above it and the **Translation** is folded under it. **Answer the questions** shows the story
  above the questions while you answer. When you finish, the written answer is judged by a model you choose, and the
  result opens as in **Tests**; **Result** shows it again later, and the window shows the score. If the questions could
  not be written, the story is kept and **Write the questions** tries again. **Delete** moves the story and its
  questions to the trash. You can change the prompt under **Settings → Prompts** (*Story writing prompt*).
- **Translations** - translate English sentences into the language. Name a **Topic** (ordering in a restaurant, a
  trip to the mountains...), choose the **Level** (your level by default) and how many **Sentences** (1 to 30, 10 by
  default), click **Write the sentences** and choose the model. It writes that many English sentences about the topic
  at your level, easier ones first. The exercises are listed newest first with their number of sentences and how far you
  are (*3 of 10 translated*, or the score once graded); click one to go on. One sentence is shown at a time: write the
  translation and go on with **Next** (Enter does not move on, so it can confirm an input method's conversion). You don't have to do
  them all at once: **Save and close** (or just closing the window) keeps what you wrote, and the exercise opens again at the first sentence you have not translated.
  In a Japanese profile romaji you type become kana, as in the tests (the あ button turns it off for an IME).
  Stuck on a word or a part of the sentence? Select it in the English sentence with the mouse and click **Help with
  the selection**: the model tells you how that part is said in the language, with a short note (the form, the case, a
  particle...), and it is listed under the sentence as **Help you asked for** (the first time you choose the model, it
  is used for the next requests of the window). The help is kept with the exercise, and when you finish the grading
  model is told which parts you asked about: it knows you did not know them, does not praise them and tells you to
  learn them; the help is shown again with the graded sentence. In a Japanese profile the model's Japanese (the help,
  the good translation, the corrections and the explanations) has furigana over every word with kanji, covered over
  the kanji you have burned when the profile hides them (click the word to show its reading); exercises written before
  this have no furigana. When every
  sentence is translated, **Finish** has a model you choose grade them: each translation is *Correct*, *Partly correct*
  or *Wrong* (any correct translation counts, not only the model's), with your translation corrected, a good translation
  and a short explanation (**Ask about it** next to a sentence opens a chat with the model about it: it knows the
  sentence, your translation and the grading, and you can ask why it is wrong or what else would do; the chat is
  temporary, it is not saved and is gone when you close the window), and a summary of what went well and what to work on; 2 points for a correct translation and
  1 for a partly correct one. **Delete** moves the exercise to the trash. The prompts are under **Settings → Prompts**
  (*Translation sentences prompt*, *Translation grading prompt*, *Translation help prompt*, *Translation question
  prompt*).
- **Grammar** - the grammar points you study, easiest level first. **New grammar point** asks for the pattern (for
  example *〜ている* or *Konjunktiv II*), its reading if the writing doesn't show it, the meaning, the CEFR level, your
  SRS level, an explanation and examples (one per line). A profile can't have the same pattern twice. Click a grammar
  point to edit or delete it (it goes to the trash); the filter finds one by its pattern, reading or meaning. The **SRS level** box shows one stage (*Not learned*, *Apprentice*, *Guru*, *Master*, *Enlightened*, *Burned*), and **Right answers** how often your reviews of it were right (*No reviews yet*, under 50 %, 75 % or 90 %, or 90 % or more; counted from your review history, both ways and deck copies together). Tick
  grammar points and click **Add to deck** to put them on a deck. In the window of a grammar point **Write with AI** has
  the model (you choose it) write the explanation, an article about the point, a one-sentence **Clue** in the language
  (the last hint of a review), and five sentences for reviews; **More sentences** writes five more, different from those
  it has. Each sentence has the part you will type, the cue shown in the blank, the dictionary form of the word to
  change, the reading (Japanese), the answers that are right too, answers that are another grammar point with a hint
  that steers you back, and a translation with the words for the blank in bold. They are saved at once and listed under
  **Sentences for reviews** (the part to type highlighted, the rest in brackets; the cross removes one that the model got
  wrong, kept by **Save**). **Add sentence** below the list adds one you write yourself: copy the part to type from the
  sentence (split grammar as *habe … gespielt*), and put the words for the blank in `**bold**` in the translation. The
  Study tab uses the sentences for grammar reviews. **Write missing sentences** in the toolbar has the model write the
  sentences of every grammar point that has none yet (and its explanation and clue when it lacks them), one after
  another; grammar points the lessons added have none until then. Bunpro's API does not give its example sentences,
  so they are written by the model. **No definition** shows only the grammar points without an article, and **Write
  missing definitions** has the model write the article of each of them in turn (with a few more example sentences);
  **Stop** in its progress dialog cancels the one being written and the rest.
  For Japanese the toolbar also has **Bunpro API key** and **Synchronize with Bunpro**: it takes the grammar points and
  vocabulary you study on [Bunpro](https://bunpro.jp) over, with their SRS levels. Copy the API key from the Bunpro
  settings, paste it and click the button; a dialog shows which step runs. The key is stored encrypted, so later
  synchronizations don't need it typed again. Bunpro has no official API: this uses the one of its website, which
  Bunpro allows but may change, and it limits how fast it may be asked, so a large account takes a minute or two.
  - A grammar point is matched by its Bunpro id, else by its pattern; one you made yourself keeps what you wrote and
    gets the SRS level (and the reading, meaning and level when it had none). Others are added with Bunpro's pattern,
    reading (when the furigana read kanji), meaning and JLPT level (as CEFR: N5 A1 to N1 C1).
  - Vocabulary becomes words of the profile (in the **Words** tab), as with WaniKani: a word of the JLPT lists written
    and read the same gets the level, another is added with Bunpro's reading and meanings.
  - Bunpro's streak becomes the level: beginner (0-3) the apprentice levels, adept (4-6) apprentice 4 and guru,
    seasoned (7-9) master, expert (10-11) enlightened, master (12) burned. Ghost and self-study reviews are not read.
    Only the level is taken over, not when Bunpro schedules the next review.
  - Your practice on Bunpro goes into the review history (see **Statistics**): Bunpro does not tell which reviews you
    did, so each synchronization compares the streaks with the last one: every step up counts as a right answer, a
    step down as one wrong answer, at the time of the synchronization. The first synchronization only remembers the
    streaks; what you did before it is not counted.
- **Statistics** - what you did in the profile, for the last 7, 30, 90 or 365 days (**Period**): the days you were
  active, your **Day streak** (days in a row you opened the profile or answered reviews on WaniKani or Bunpro, still
  counted until the end of the next day), the logins, the lessons you finished and the **SRS changes**, then the active
  days newest first (with your answers on WaniKani / Bunpro when the period has some). A login is a session that opened the profile on that day (switching back and forth or reloading the
  page counts once). An SRS change is any change of the level of a word, a character or a grammar point: by hand, by
  **Mass change** or by a WaniKani synchronization; the days split them into words, each script (for Japanese
  hiragana, katakana and kanji) and grammar. **Reviews** counts the answers you gave in the period (cards of the
  **Study** tab, the exercises of lessons, the failed characters of a random test) and **Right answers** how many of
  them were right. Every answer is kept in the review history; one you take back in the **Study** tab is removed.
  Practice on WaniKani and Bunpro that their synchronizations saw is counted apart: **Reviews on WaniKani / Bunpro**
  and **Right there** (shown only when there is some in the period). It counts in the filters by right answers and in
  the *Most failed* study order like your answers in the app.
- **Words** - the vocabulary of the language (for Japanese the about 8000 words of the JLPT lists) with the words
  of your own and those WaniKani brought, easiest level first: the word, its reading, meanings, CEFR level, your
  **SRS level** and when it is next reviewed, then the same for *reading → writing* (for Japanese also the **WaniKani**
  level of the words a WaniKani synchronization brought or updated). Click a column header to sort by it, again to
  reverse. The filter finds a word by its
  writing, reading or a meaning; the level box shows one CEFR level; **Only words I study** hides the words you have
  not started (either way). The **SRS level** box shows the words with either way in one stage (*Not learned*, *Apprentice*, *Guru*, *Master*, *Enlightened*, *Burned*), and **Right answers** how often your reviews of it were right (*No reviews yet*, under 50 %, 75 % or 90 %, or 90 % or more; counted from your review history, both ways and deck copies together). Tick words and click **Add to deck** to put them on a deck (see **Decks**). Click a word to
  change its meanings, level and both SRS levels (LingoLLM stores only the words you changed;
  **Reset to default** brings back the original). **New word** adds a word of your own: its writing, its reading
  (empty when the writing says it), meanings, level and SRS level; a word the profile has already, written and read
  the same, is refused. **Delete** moves a word of your own to the trash.
- **Notes** - your own notes about the language: **New note** opens a window with the title, the **Category**
  (*Grammar*, *Words* or *Other*), the text, and **Send to the lesson planner**. The list shows the newest change first
  with the title, category, the start of the text and when it changed; the box above it shows one category. Click a
  note to edit or delete it (the bin in the row deletes it too, to the trash). The check box of a row is **Send to the
  lesson planner**: the model reads those notes whenever it writes a daily or extra lesson and takes them into account
  where they fit (what you want to learn, what troubles you), so untick a note once it has served.
- **Decks** - your own sets of cards to practise together. **New deck** asks for a name and opens the deck; click a deck
  in the list to open it (the pen renames it, the bin deletes it with its cards). An open deck lists its cards with the
  way they are practised, the reading, meanings and your SRS level of that way as they are now. **Add words**,
  **Add characters** and **Add grammar** open a list of everything the language has (for Japanese the JLPT words with
  the words WaniKani brought, the kana and Jōyō kanji, and your grammar points) without what the deck has already:
  filter it, tick what you want, choose the **Direction** for words and characters and click **Add selected**. The
  direction is *Writing → reading* (what WaniKani tracks), *Reading → writing*, or *Both ways, tracked separately*:
  two cards, each with its own SRS level. *Reading → writing* is never taken from WaniKani: adding such a card starts
  it, and the item is due for its first reverse review in the next lesson. Grammar points are practised one way. The
  cross on a card removes it from the deck; to remove many, check them and click **Remove selected** (it asks first).
  Click a column header to sort the cards by it, and pick a **Direction** to see only the cards of that way (e.g. all
  the *reading → writing* cards, to remove them together). In the lists of cards, words and grammar points,
  Shift-click on a checkbox checks (or unchecks) every row from the last one you clicked, and you can drag over the
  checkboxes. Removing keeps your place in the list. A deck never has the same card twice. The tabs **Words**, **Grammar** and
  **Writing** add to a deck too: **Add to deck** asks for the deck (or the name of a new one, typed into the box) and
  the direction.

  Tick **Copies with their own progress** in **Add to deck** to add the items as *copies*: a copy has its own SRS
  level and schedule. It starts as new, studying it never changes the word or character, and the item's level never
  changes the copy. Use it, for example, to practise burned characters you failed in a random test without touching
  what WaniKani or your lessons track. In the deck the type of a copy says *own progress*. A deck has an item either
  as a copy or linked, not both. **All due cards** includes the copies beside their items.
- **Writing** (Japanese profiles) - the characters of the language, in three tabs: **Hiragana** and **Katakana** (the 71
  kana each, with their romanization) and **Kanji** (the 2136 Jōyō kanji with their on and kun readings and meanings).
  Every character is a card with its readings (for a kanji also its first meanings) and your **SRS level**, from
  *Not learned* through *Apprentice*, *Guru*, *Master* and *Enlightened* to *Burned* (the stages of WaniKani, each group
  in its own colour); hover a card to see all of it. The cards fill the width of the window. The kanji come 120 at a time,
  **Show more** at the bottom adds the next ones, and the filter field finds a character by itself, a reading or a meaning. The **SRS level** box shows one stage (*Not learned*, *Apprentice*, *Guru*, *Master*, *Enlightened*, *Burned*), and **Right answers** how often your reviews of it were right (*No reviews yet*, under 50 %, 75 % or 90 %, or 90 % or more; counted from your review history, both ways and deck copies together). With these the whole list of the script is searched, not only the cards shown.
  **Sort by** (kanji only) orders the kanji by the *Jōyō list* (the default), *Frequency* (most frequent in newspapers
  first), *School grade* (grade 1 first, secondary school last), *JLPT level* (N5 first), *Stroke count* or
  *WaniKani* (WaniKani's levels and lessons, after a synchronization with WaniKani). The arrow button next to it
  reverses the order (N1 first, most strokes first...); the profile remembers both. Kanji with the same value come in
  order of frequency, and kanji without the value (no grade, no JLPT level, no frequency rank, not in WaniKani) come
  last either way.
  To give many characters the same level at once, click **Mass change**: every card gets a check box (a click on a card
  ticks it), **Select all** / **Select none** select the cards shown so far, and **Set SRS level** gives the selected
  ones the level you chose, and **Add to deck** puts them on a deck (see **Decks**). Click **Mass change** again to leave
  it.

  **Random test** (next to **Mass change**, in every script) tests you on characters chosen at random. Choose the
  **SRS levels** to test (all but *Not learned* and *Burned* at first), the **Direction** (writing → reading,
  reading → writing or both), **Not practised for at least** a number of days (empty for any; a character never
  practised counts as not practised), the **Number of cards** and whether failed cards come again; the dialog says how
  many cards match. **Start** opens a study session as in the **Study** tab, but your answers move no SRS level. When
  the last card is answered, a window lists the cards you failed and offers **Lower their SRS level** (each as a wrong
  answer lowers it, the way you were tested) or **Add to deck**, which copies the failed characters to a new deck (type
  its name) or an existing one, the tested ways chosen, and lowers their level too. **Failed cards** at the end of the
  session opens that window again.

  Click a card to change the reading, both SRS levels (*writing → reading* and *reading → writing*) and, for a kanji, its readings, meanings and the words you know with it; **Reset to default** brings back the original data. LingoLLM stores only the characters you
  changed.

  The **Kanji** tab also has the settings of the profile:

  - **Hide the meanings and furigana of burned kanji** - the meanings of the kanji you burned are covered in the list
    (click to show them), and so is the furigana over words whose kanji are all burned, everywhere in the profile (for
    example in tests and in the translation exercises): the reading is still there, click the word to show it.
  - **WaniKani API key** and **Synchronize with WaniKani** - takes the SRS levels of your kanji and vocabulary
    over from your [WaniKani](https://www.wanikani.com) account. Create a read-only key in WaniKani (*Settings → API Tokens*), paste it
    and click the button; a dialog shows which step runs and how much is read, until the synchronization ends. The key is stored encrypted, later synchronizations use it without typing it again (the field
    then says a key is stored). Only Jōyō kanji are taken over, and a synchronization changes only the level, not the
    readings or meanings you edited. Vocabulary becomes the words of the profile: a word of the JLPT lists written and
    read the same gets the level, a word the lists don't have is added with the readings and meanings of WaniKani.
    Words you have not started on WaniKani are not stored; the words are in the **Words** tab.
    Your reviews on WaniKani go into the review history (see **Statistics**): WaniKani no longer gives the reviews
    themselves, but it counts the right and wrong answers (meaning and reading) of every kanji and word, so each
    synchronization records the answers given since the last one, on the day WaniKani last counted one. The first
    synchronization only remembers the counts; what you did before it is not counted.

Once a WaniKani or Bunpro key is stored, the profile is also synchronized in the background every hour (the first time
a couple of minutes after LingoLLM starts), so what you do on WaniKani or Bunpro shows up here without a click, and your
answers there keep your day streak. The buttons still synchronize at once; one clicked while a background
synchronization of the profile runs waits for it. When WaniKani or Bunpro refuses the key or can't be reached, the
server log says so and the next hour tries again.

A profile that has no level yet opens on the **Level** tab (next to **Tests**) and the other tabs stay locked until you
save the level; a profile with a level opens on **Today**.

The language screens are still being built. A chat is stored as a tree of messages whose attachments are links to
your [resources](resources.md) (they survive the deletion of the resource), but the chat window shows one line of
messages and has no attachments yet.
