---
label: Using LingoLLM on a phone
order: 985
icon: device-mobile
---

# Using LingoLLM on a phone

There are two ways: the **iPhone app** for reviews and lessons, and LingoLLM's web page, which has a layout made for
phones.

## The iPhone app

The app (`lingollm-ios` in the repository; there is no App Store build yet, it is built with Xcode) does what is handy
on the go: the **reviews** of the Study tab, the **lessons** and the **topics**. Decks, word lists, definitions, chats and the settings of
a profile stay on the web.

**Connecting.** The app talks to your server through its [HTTP API](account.md#api-keys), so the server must be
reachable from the phone (a [server](getting-started/docker-server.md), not the desktop app) and an administrator must
turn on the **Device login** in [Admin → API access](administration/index.md) (off by default), and the user may need
the API permission. Then either:

- in LingoLLM on the web, **Settings → API keys → Pair a device** shows a QR code; scan it with the phone's camera and
  the app opens signed in, or
- type the server's address in the app and tap **Sign in**: the app shows a code to approve on the web, or
- tap **Use an API key instead** and paste a key with read and write access.

**Study.** The Study tab lists *All due cards* and your decks, each with two buttons as on the web: **Learn new items**
(the items you never reviewed, with their number) and **Review** (the items reviewed before that are due). A session runs on
the phone: show the answer and grade it **Fail**, **Hard**, **Normal** or **Easy**; grammar cards are typed into the
blank of a sentence, with hints and, in a Japanese profile, kana input. **Undo** takes the last grade back;
**Definition** shows the article of a grammar point.

**Offline.** The app keeps the sessions and lessons it read last. Without a connection you can still study: the grades
wait on the phone (Settings shows how many) and are sent, in order, as soon as the server can be reached. A card's next
review counts from when its grade reaches the server.

**Lessons.** The Lessons tab lists your lessons and writes today's or an extra one (with an optional focus) or one for
your mistakes; writing takes the model a minute or two. A lesson shows its explanation and items, then the exercises:
choices, word order and written answers. **Finish** sends the answers and the model judges them; the score, the
correct answers and how your items moved are shown when it is done. Writing and judging need the server.

Japanese readings are shown as furigana over the kanji, as on the web.

**Topics.** The Topics tab lists your [topics](language-profiles.md) and plans a new one (what to learn and how many
lessons). A topic opens on the whole screen with the tutor, one step at a time, as the guided view on the web: she says
a section bubble by bubble, the exercises come one per screen and **Check** says at once whether a choice or a word
order is right (**I don't know** goes on); what you write is judged by the model when the lesson ends. Then the score,
a screen for each answer the model judged, the review of a few earlier cards and the sentences to translate
(**Translate the sentences**, then **Grade**; once graded the translation is done and **Close** goes on). A lesson not written yet can be written now, and at the end she says the
report; **Plan this topic** puts its suggested topic into **What to learn**. Where you are is kept on the server, so a
topic goes on where you left it, on the phone or on the web.

The profile is picked at the top of the Study, Lessons and Topics tabs or in Settings, where you also sign out.

## The web page on a phone

LingoLLM's web page has a layout made for phones. The phone layout is **not a copy of the desktop one**: it is simpler, a few things
are missing and not every extension works in it. This page lists the differences.

### When the phone layout is used

LingoLLM looks at the width of the browser window **when the page loads**. Narrower than 768 pixels gives you the phone
layout, anything wider the normal [workspace](index.md#the-workspace).

- Tablets and phones in landscape mode are usually wider than 768 pixels and get the desktop layout.
- The layout is **not switched while you work**. If you turn the phone or tablet on its side, or resize the window, the
  layout stays as it was until you **reload the page**.
- A narrow desktop browser window gets the phone layout too, which is handy to try it.

Like the desktop, the phone layout can be added to the home screen like an app (*Install app* / *Add to Home Screen*
in the browser menu).

### The workspace

The tabs on the left are replaced by a **drawer**. Tap the menu button in the top bar to open it, tap a tab to switch
to it. The tab you are on fills the whole screen and its name is shown in the top bar.

The drawer has the same tabs as the desktop - *Learning*, *Settings*, *Inference Providers*, *Resources* and *Trash* -
and below them the interface **Language**, **Change Password** and **Logout**. The *Learning* tab, with the
[language selector](language-profiles.md), is the same as on the desktop.

Differences from the desktop:

- The *Settings* header stacks its buttons under the title. The settings and their extension panels are the same.
- *Inference Providers* and *Trash* list each entry as text with the buttons next to it, instead of a wide table.

!!!warning Administrators
An administrator on a phone is a normal user: there is **no Admin button**. The administrator tasks have to be done in
the desktop layout, that is in a window wider than 768 pixels (reload the page after widening it).
!!!

### Extensions

The phone layout has its own classes, so an extension has to support it explicitly. Extensions that don't may add
nothing at all on the phone; they appear where their author made them work. If an extension seems to be missing,
check it in the desktop layout. How an extension supports the phone is described in the
[developer manual](../developer/plugins/extendable.md#the-phone-twins).

## Tips

- If you need something that is missing on the phone, turn the phone on its side and reload, or open LingoLLM in a
  wider window; your profiles and settings are the same everywhere.
- To reach LingoLLM from a phone it has to run as a [server](getting-started/docker-server.md): the
  [desktop app](getting-started/desktop-app.md) listens on your computer only.
