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
| **Template**     | The language: **Japanese** or **German** for now. The template decides the flag and which screens the *Learning* tab shows. It cannot be changed later. |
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

!!!
The selector is part of the *Learning* tab, so you cannot switch while another tab is open; the other tabs
(*Settings*, *Inference Providers*...) are the same for all profiles.
!!!

## What is in a profile

Below the selector the **Learning** tab has the tabs of the profile (on a phone they scroll sideways):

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
  you can start a new one. Judging the answers and setting your level from them is not available yet.
- **Free chat** - not available yet.
- **Grammar** - the grammar points you study, easiest level first. **New grammar point** asks for the pattern (for
  example *〜ている* or *Konjunktiv II*), its reading if the writing doesn't show it, the meaning, the CEFR level, your
  SRS level, an explanation and examples (one per line). A profile can't have the same pattern twice. Click a grammar
  point to edit or delete it (it goes to the trash); the filter finds one by its pattern, reading or meaning.
- **Statistics** - what you did in the profile, for the last 7, 30, 90 or 365 days (**Period**): the days you were
  active, your **Login streak** (days in a row you opened the profile, still counted until the end of the next day),
  the logins, the lessons you finished (lessons are still to come) and the **SRS changes**, then the active days
  newest first. A login is a session that opened the profile on that day (switching back and forth or reloading the
  page counts once). An SRS change is any change of the level of a word, a character or a grammar point: by hand, by
  **Mass change** or by a WaniKani synchronization; the days split them into words, each script (for Japanese
  hiragana, katakana and kanji) and grammar.
- **Decks** - your own sets of cards to practise together. **New deck** asks for a name and opens the deck; click a deck
  in the list to open it (the pen renames it, the bin deletes it with its cards). An open deck lists its cards with the
  reading, meanings and your SRS level as they are now. **Add words** and **Add characters** open a list of everything
  the language has (for Japanese the JLPT words with the words WaniKani brought, and the kana and Jōyō kanji) without
  what the deck has already: filter it, tick what you want and click **Add selected**. The cross on a card removes it
  from the deck. A deck never has the same word or character twice; the words and characters themselves don't change
  when you add or remove them. Characters can also be added from the **Writing** tab.
- **Writing** (Japanese profiles) - the characters of the language, in three tabs: **Hiragana** and **Katakana** (the 71
  kana each, with their romanization) and **Kanji** (the 2136 Jōyō kanji with their on and kun readings and meanings).
  Every character is a card with its readings (for a kanji also its first meanings) and your **SRS level**, from
  *Not learned* through *Apprentice*, *Guru*, *Master* and *Enlightened* to *Burned* (the stages of WaniKani, each group
  in its own colour); hover a card to see all of it. The cards fill the width of the window. The kanji come 120 at a time,
  **Show more** at the bottom adds the next ones, and the filter field finds a character by itself, a reading or a meaning.
  To give many characters the same level at once, click **Mass change**: every card gets a check box (a click on a card
  ticks it), **Select all** / **Select none** select the cards shown so far, and **Set SRS level** gives the selected
  ones the level you chose, or choose a deck and click **Add to deck**. Click **Mass change** again to leave it.

  Click a card to change the reading, the level and, for a kanji, its readings, meanings and the words you know with it; **Reset to default** brings back the original data. LingoLLM stores only the characters you
  changed.

  The **Kanji** tab also has the settings of the profile:

  - **Hide the meanings and furigana of burned kanji** - the meanings of the kanji you burned are covered in the list
    (click to show them), and so is the furigana over words whose kanji are all burned, everywhere in the profile (for
    example in tests): the reading is still there, click the word to show it.
  - **WaniKani API key** and **Synchronize with WaniKani** - takes the SRS levels of your kanji and vocabulary
    over from your [WaniKani](https://www.wanikani.com) account. Create a read-only key in WaniKani (*Settings → API Tokens*), paste it
    and click the button; the key is stored encrypted, later synchronizations use it without typing it again (the field
    then says a key is stored). Only Jōyō kanji are taken over, and a synchronization changes only the level, not the
    readings or meanings you edited. Vocabulary becomes the words of the profile: a word of the JLPT lists written and
    read the same gets the level, a word the lists don't have is added with the readings and meanings of WaniKani.
    Words you have not started on WaniKani are not stored. Words have no screen of their own yet; add them to a deck
    in the **Decks** tab.

A profile that has no level yet shows only the **Level** tab; the other tabs unlock when you save the level.

The language screens are still being built. The data model for **free chats** exists - a conversation is a tree of
messages, and attachments are links to your [resources](resources.md) that survive the deletion of the resource - but
there is no chat screen yet.
