---
label: HTTP API
order: 905
covers:
  - lingollm/src/main/java/com/github/enerccio/lingollm/api
---

# HTTP API

LingoLLM's calls for other programs (a phone app, scripts) are routes on the platform's HTTP API at **`/api/v1`**: JSON
over HTTP with `Authorization: Bearer <credential>`, a key from **Settings → API keys** or the token of a device signed
in with the device login. Keys, scopes, the device login, errors and the OpenAPI description
(`GET /api/v1/openapi.json`, which lists LingoLLM's calls too) are the platform's; see its
[HTTP API](https://enerccio.github.io/llm-vaadin-commons/api/) page. The UI never uses the API: it calls the services
directly.

A route is an `ApiRoute` bean in `services-config.xml`. The language profiles are one class, `LanguageApiRoute`, made
once per `Operation` (`<constructor-arg value="LIST" />`...), over `LanguageProfilesApi`, which does what the profile
settings and **New language** do in the UI.

## Language profiles

| Call | Scope | |
|---|---|---|
| `GET /api/v1/language-templates` | READ | The languages a profile can be made for: `id` (`JAPANESE`, `GERMAN`, `CZECH`) and `name` (in the user's interface language). |
| `GET /api/v1/languages` | READ | The user's profiles. |
| `GET /api/v1/languages/{language}` | READ | One profile by its uuid; 404 for a profile the user does not have or deleted. |
| `POST /api/v1/languages` | WRITE | Makes a profile: `template` and `name` are required, the other writable fields may be given. 201 with the profile. |
| `PATCH /api/v1/languages/{language}` | WRITE | Changes the fields the body names; `null` clears one. The profile. |
| `DELETE /api/v1/languages/{language}` | WRITE | Deletes the profile with everything in it to the trash (`LanguageService.delete(profile, false)`) and forgets it as the last profile; `{"uuid": ..., "deleted": true}`. |

A profile:

```json
{
  "uuid": "6b1f...", "template": "JAPANESE", "name": "日本語", "note": null,
  "level": "B1", "levelDetails": null, "model": "a03c...",
  "studyRepeatFailed": null, "studyNewCards": 7, "kanaInput": true,
  "lastUsed": false, "created": "2026-12-02T16:28:36Z", "modified": "2026-12-02T16:28:36Z"
}
```

| Field | Writable | |
|---|---|---|
| `uuid`, `created`, `modified` | no | ISO instants. |
| `template` | on `POST` | A `Languages` constant; a `PATCH` may send it back unchanged, a different one is a 400. |
| `name` | yes | Required, not blank (trimmed). |
| `note`, `levelDetails` | yes | Free text (`Language.note`, `userGradeFineDetails`). |
| `level` | yes | A `CEFR` constant (`A1`...`C2`), `Language.userGrade`. |
| `model` | yes | The uuid of an AI the user can use (`AIService.findAllForUser`), `null` for the default model; another uuid is a 400. |
| `studyRepeatFailed` | yes | `null` follows the user's setting. |
| `studyNewCards` | yes | `null` for the default, 0 for none; not negative. |
| `kanaInput` | yes | Japanese only (`true` is stored as `null`, on); `null` for the other languages, where a value is a 400. |
| `lastUsed` | no | Whether it is the profile the UI opens at login (`UserSetting.lastLanguage`). |

A body that is not a JSON object, an unknown field or a wrong value is a 400 and changes nothing: every field is checked
before any is set. The read-only fields are accepted unchanged, so a client can send back the object it read. The
platform's route description has no schema for a JSON body (`ApiDocs.Body` is `NONE`, `COMMAND` or `JAR`), so the
fields are listed in the descriptions of the calls.

Tests: `LanguageApiTest` calls `ApiDispatcher.handle` with keys made by `ApiKeyService.create` (no HTTP).
