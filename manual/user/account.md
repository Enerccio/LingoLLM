---
label: Account & settings
order: 920
icon: person
---

# Account & settings

Everything you create in LingoLLM belongs to your account: language profiles, inference providers and settings.
Other users don't see them (except an inference provider an administrator shares), and you don't see theirs.

## Your account

The buttons at the bottom of the workspace:

| Button | |
|---|---|
| **Language** | The language of the user interface, see [Language](#language). |
| Sun / moon | Switches between the light and the dark theme, see [Theme](#theme). |
| **Change Password** | Changes your password, user name and full name, see below. |
| **Logout** | Logs you out on this device. |
| **Admin** | Only for administrators, see [Administration](administration/index.md). |

### Changing the password

**Change Password** opens a dialog with your **Username**, **Full Name**, **Current Password**, **Password** and
**Repeat password**:

- enter your **current password** for every change (leave it empty if your account has no password);
- to change the password, enter the new one in both password fields;
- leave both password fields empty to change only the name and keep the password;
- the user name must not be used by another account.

Click **OK** to save. With a wrong current password nothing is saved.

Changing the password ends all saved logins (*Save login*), on every device including this one: they have to log in
again with the new password. If a device was lost or your password leaked, changing the password logs that device
out. Sessions that are open right now (a browser tab still showing the workspace) stay logged in until they log out
or their session expires.

### Language

The **Language** selector above the buttons switches the user interface to another language. The choice is saved in
your account: the page reloads with the new language, and so does every other page you have open (on another device
too), and it is used again the next time you log in. The login screen is in the language of your browser when it
is installed (otherwise in the default language), and until you choose a language, LingoLLM stays in that language
after you log in.

The list contains only the languages that are installed. English comes with LingoLLM; an administrator can add more
by loading an [extension](extensions/index.md). Texts a language doesn't translate are shown in English. Dates are
written the way that language does. This is the language of the interface, not a language you learn (those are your
[language profiles](language-profiles.md)).

### Theme

The button beside the **Language** selector switches between the dark theme (the default) and the light one: a sun
switches to light, a moon to dark. The choice is saved in your account and used on every device the next time you
log in.

### Logging in

**Save login** on the login screen keeps you logged in on this device for 30 days (it needs HTTPS on a server, see
[Server (Docker)](getting-started/docker-server.md#https-and-reverse-proxy)). **Logout** ends it.

An account can have an empty password; you then log in with the user name only. If an administrator cleared your
forgotten password, log in this way and set a new password with **Change Password** right away. That is handy for the desktop app on
your own computer, but never do it on a server others can reach.

### Skipping the login screen

Start LingoLLM with the VM argument `-Dlingollm-autologin=<user name>` (the desktop app: `--lingollm-autologin <user name>`)
and that user is logged in as soon as the page opens, without the login screen. It works only when the account has
**no password**; if it has one, or the user does not exist or is locked, the login screen is shown as usual (the reason
is in the log). Whoever can open the address gets in as that user, so use it only on your own computer. **Logout** shows
the login screen once; the next time the page is opened you are logged in again.

## Settings

The **Settings** tab holds your personal settings.

At the top are two buttons:

- **Discard Changes** - throws away the unsaved changes and loads the saved settings again;
- **Save** - saves the settings.

!!!info Unsaved changes
Settings are not saved automatically. As soon as you change a field (extension settings included), *Unsaved changes*
appears at the top and the other tabs, **Admin** and **Logout** are locked. Click **Save** or **Discard Changes** to
unlock them.
!!!

### General Settings

| Field | |
|---|---|
| **Default Model** | The [inference provider](inference-providers.md) that is used when nothing else is chosen. |
| **Models by task** | A model for one kind of task (chats, lessons, tests, grading answers, stories, grammar) in all your profiles; empty uses the default model. The model settings of a profile come first, see [Which model does a task](language-profiles.md#which-model-does-a-task). |
| **Study: show a failed card again in the same session until it passes** | What the decks of the **Study** tab do with a card you fail when the deck doesn't say (on by default). See [Language profiles](language-profiles.md). |
| **Topics open** | How a topic opens: **Guided on a phone, the classic window otherwise** (the default), **Guided, one step at a time** or **The classic window**. See [Language profiles](language-profiles.md). |

### Prompts

Your own prompts for a language, used by **all your profiles of that language**. Choose the language at the top; there
is one field per prompt: the free chat, the lesson chat (tutor), writing lessons and tests, annotating texts, judging
and grading answers, evaluating a grade test, writing grammar and stories, and writing, helping with, answering questions
about and grading translation exercises. Under each field is the list of the variables the
prompt can use.

An empty field uses the built-in prompt, shown greyed out in it. The info icon of a field shows the built-in prompt and
can put it in the field, as a starting point. A prompt you write must still ask the model to answer in the form the
built-in prompt asks for (a lesson as JSON, for example), or the answers can't be read.

Which prompt is used: a prompt the profile itself carries (an extension can set one) wins, then yours from here,
then the built-in one. Typing in another language's fields keeps what you typed in the first one; **Save** saves the
prompts of all languages. Emptying a field and saving goes back to the built-in prompt.

### API keys

Keys for programs that use LingoLLM over its HTTP API (`/api/v1`; see the developer manual). A key acts as you. The tab
is there for administrators and for users who have the permission for the API (**Admin → Users → Permissions**).
**Create key** asks for a name, the access the key gets and, optionally, when it expires, and shows the key **once**:
copy it then, because LingoLLM keeps only a hash of it. The bin deletes a key, and a program using it is refused from
then on. The administrator can turn API keys off or open the API to every user (**Admin → API access**); the tab then
says so. A program can list, read, make, change and delete your language profiles and read what you did each day (reviews,
lessons, tests, stories, chats); a key with only the access to read can't change anything.

#### Devices

When the administrator offers the **device login** (**Admin → API access**), a program or a device can sign in without
a key:

1. It shows a code like `WDJB-MJHT` and a link to this LingoLLM.
2. Open the link (sign in first if asked), or press **Connect a device** in this tab and type the code.
3. Check the name of the device, then press **Approve** (or **Deny**).

**Pair a device** shows a QR code instead: a device with a camera scans it and is approved by itself, with no code to
type. Keep the window open until it says the device is connected. If the address in it is `localhost`, change it to
the one the device reaches. The code works once, and only while the window is open.

A device reads and writes, never updates the installation or manages the extensions. It is listed with your keys and
is revoked the same way; it stays signed in (it renews its tokens by itself) until you revoke it, the administrator
turns the device login off, or it is not used for as long as the administrator set.

### Webhooks

A webhook tells another program what you do in LingoLLM as it happens, instead of that program asking again and again:
an assistant, a notification service, a script of yours. LingoLLM sends each event to the webhook's address as a short
JSON message signed with the webhook's secret, whether it happened on the web, on the phone or through the API. Like
the API keys, a webhook is saved at once, not by **Save**.

- **Add webhook** asks for a **Name**, the **Address (URL)** (`http://` or `https://`), whether it is **On**, the
  **Events** it wants and the hours of the two reminders. The secret is shown **once** after saving: copy it into the
  receiving program, which uses it to check that a message really comes from your LingoLLM.
- The events: a card answered (in the Study tab, a lesson or the random test), a lesson finished, a test judged, a
  translation graded, new practice seen on WaniKani or Bunpro, the next lesson of a topic written overnight, **Reviews waiting** (once a day at an hour you set, 9:00
  unless you change it, when a profile has reviews or new items), **Day streak at risk** (at an hour you set, 20:00,
  when a profile has a streak and nothing done yet today) and a **Summary of the week** before, every Monday. The hours
  are the server's.
- The pencil changes a webhook, the key gives it a **New secret** (the old one stops working at once), **Send test**
  sends a test message and the bin deletes it.
- **Recent deliveries** shows the selected webhook's last messages: when, which event, whether it was **Delivered**, is
  still **Waiting** or **Failed**, the answer's code and the problem. A receiver that does not answer gets the message
  again after 1 minute, 5 and 30 minutes, 2 and 12 hours; after that it is given up.

Webhooks need the administrator's permission for messages to your addresses (**Admin → Users → Permissions**); an
address on the server's own machine or network needs the permission for local addresses too. What a message contains
is in the developer manual (*Webhooks*).

### Extension Settings

Settings of the installed [extensions](extensions/index.md), one section per extension. They are saved with the same
**Save** button. The tab is empty when no extension with settings is installed.
