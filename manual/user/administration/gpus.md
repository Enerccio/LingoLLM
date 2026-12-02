---
label: GPUs
order: 76
templating: false
---

# GPUs

A graphics card often holds one model at a time. When several AIs run on the same card (for example a large model for
lessons and a small one for chats, each in its own server), the **GPUs** tab of the Admin page makes them take turns:
before a request, the card is freed of the other model and loaded with the one the request needs.

You set it up once, as the administrator; then you pick a lock in the settings of each AI (**GPU lock** in the
general settings of an [inference provider](../inference-providers.md); the box appears only once a lock exists).

| | |
|---|---|
| **GPU** | One card (or any machine that holds one model at a time): its name, whether it is **also used outside LingoLLM**, and optionally a card arbiter that other programs share it through. |
| **GPU lock** | One way to use a GPU, meaning what is loaded on it. It has **acquire steps** (load it: start a container, load a model), **release steps** (free the card), **steps before every job**, and **Jobs at once** (0 for no limit). |
| **GPU step** | One HTTP request: an address, a method, headers (stored encrypted, so a bearer key can go there), a body, a timeout and a wait after the answer. Several locks can share a step. **Test** sends it right away. |

## How the turns work

- Every request to a model takes the lock of its AI **for its own length**.
- If the GPU already holds that lock, the request starts at once (only the steps before every job run).
- If the GPU holds another lock, the request waits until that lock's requests are done. Then the release steps of the
  old lock run, followed by the acquire steps of the new one. If a step fails, the request fails with its message.
- After a request the GPU **stays loaded**. Nothing is unloaded on a timer; **Unload now** in the tab frees a GPU by hand.

The steps can use `{{model}}` (the model id of the AI), `{{lock}}` (the name of the lock) and `{{last_text_model}}` in
the address, headers and body. Filters change the value: `{{model | last}}` keeps what follows the last `/`,
`{{model | strip:openai/}}` removes a prefix, `{{model | json}}` and `{{model | url}}` escape it. **Test** runs a step
with the variables empty.
