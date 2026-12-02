---
label: Jobs
order: 77
---

# Jobs

Everything LingoLLM asks of a language model is a *job*: a chat reply, a lesson or a test the model writes, an
annotation, a grading, a grammar article. Each job is logged with the user, when it started and ended, how it ended,
and every *call* it made to a model. The **Jobs** tab of the Admin page shows the log, and the page `/jobs` shows what
runs right now.

Only metadata is kept: who, when, how long, which AI and model, how it ended and the short error message of a failure.
**No prompt, no answer and no text** is ever stored.

## What runs now: `/jobs`

Open `/jobs` on your LingoLLM's address (for example `http://localhost:8080/jobs`, or the **Open the live view** link in
the tab). It needs the login like every other page and shows nothing to users who are not administrators. It refreshes
every two seconds and shows, for each running job, the user, the kind, how long it has been running, how many of its
calls are done and what is in flight. Use it when the server seems busy: a long queue of calls on one model shows why
everything is slow.

## The log: the Jobs tab

| | |
|---|---|
| **User, Kind, Status** | Filters. The *kind* is what the job is; a request whose code did not name its work is `untagged`. |
| **Older than (days)** | Only the jobs that started at least that many days ago. |
| **Refresh** | Reads the log again. |
| **Delete these jobs** | Asks first (with the count), then permanently deletes the jobs the filter shows and their calls. With no filter it deletes the whole log. |
| **Open the live view** | Opens `/jobs` in a new tab. |

Click a row to see the calls of the job: the AI, the model, start, end, duration, status, and the error of a failed one.

**Nothing is deleted automatically.** The log grows with every request, so clear it from time to time: set *Older than
(days)* (for example 30), check the list and delete. The [cleanup](cleanup.md) removes a user's jobs together with the
user. A job is written to the log when it ends; until then it is only on `/jobs`.
