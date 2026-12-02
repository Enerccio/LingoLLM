package com.github.enerccio.lingollm.api;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.settings.UserSetting;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.api.ApiDispatcher;
import com.github.enerccio.llm.commons.api.ApiRequest;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.model.ApiScope;
import com.github.enerccio.llm.commons.domain.security.service.ApiKeyService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The language profiles over the HTTP API: list, read, make, change and delete, with the scopes of the key. */
class LanguageApiTest extends LingoLLMTestBase {

    @Autowired
    private ApiDispatcher dispatcher;

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private SettingService settingService;

    private ApiResponse call(String token, String method, String path, String body) {
        return dispatcher.handle(new ApiRequest(method, ApiDispatcher.PREFIX + path, Map.of(), "Bearer " + token,
                body == null ? null : body.getBytes(StandardCharsets.UTF_8)));
    }

    private static JsonElement json(ApiResponse response) {
        return JsonParser.parseString(response.bodyText());
    }

    @Test
    void profilesAreListedMadeChangedAndDeleted() throws Exception {
        loginAdmin();
        AI model = createAI();
        Language existing = new Language();
        existing.setLanguage(Languages.CZECH);
        existing.setNameOverride("Czech");
        existing.setUserGrade(CEFR.A2);
        existing = languageService.save(existing);
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        setting.setLastLanguage(existing.getId());
        settingService.save(setting);
        String reader = apiKeyService.create("read", List.of(ApiScope.READ), null).token();
        String writer = apiKeyService.create("write", List.of(ApiScope.WRITE), null).token();

        JsonArray templates = json(call(reader, "GET", "/language-templates", null)).getAsJsonArray();
        assertThat(templates).hasSize(Languages.values().length);
        assertThat(templates.get(0).getAsJsonObject().get("id").getAsString()).isEqualTo("JAPANESE");
        assertThat(templates.get(0).getAsJsonObject().get("name").getAsString()).isEqualTo("Japanese");

        ApiResponse list = call(reader, "GET", "/languages", null);
        assertThat(list.status()).isEqualTo(200);
        JsonObject czech = json(list).getAsJsonArray().get(0).getAsJsonObject();
        assertThat(czech.get("uuid").getAsString()).isEqualTo(existing.getUuid());
        assertThat(czech.get("template").getAsString()).isEqualTo("CZECH");
        assertThat(czech.get("level").getAsString()).isEqualTo("A2");
        assertThat(czech.get("lastUsed").getAsBoolean()).isTrue();
        assertThat(czech.get("kanaInput").isJsonNull()).isTrue();
        assertThat(czech.get("created").getAsString()).endsWith("Z");

        // a key that only reads changes nothing
        assertThat(call(reader, "POST", "/languages", "{\"template\":\"JAPANESE\",\"name\":\"日本語\"}").status())
                .isEqualTo(403);

        ApiResponse created = call(writer, "POST", "/languages",
                "{\"template\":\"JAPANESE\",\"name\":\" 日本語 \",\"level\":\"B1\",\"studyNewCards\":7,"
                        + "\"kanaInput\":false,\"model\":\"" + model.getUuid() + "\"}");
        assertThat(created.status()).isEqualTo(201);
        JsonObject japanese = json(created).getAsJsonObject();
        String uuid = japanese.get("uuid").getAsString();
        assertThat(japanese.get("name").getAsString()).isEqualTo("日本語");
        assertThat(japanese.get("kanaInput").getAsBoolean()).isFalse();
        assertThat(japanese.get("lastUsed").getAsBoolean()).isFalse();
        Language stored = languageService.findForUser(uuid);
        assertThat(stored.getUserGrade()).isEqualTo(CEFR.B1);
        assertThat(stored.getStudyNewCards()).isEqualTo(7);
        assertThat(stored.getModel()).isEqualTo(model.getUuid());

        ApiResponse changed = call(writer, "PATCH", "/languages/" + uuid,
                "{\"note\":\"N3 in July\",\"model\":null,\"studyNewCards\":null,\"kanaInput\":true}");
        assertThat(changed.status()).isEqualTo(200);
        JsonObject after = json(changed).getAsJsonObject();
        assertThat(after.get("note").getAsString()).isEqualTo("N3 in July");
        assertThat(after.get("name").getAsString()).as("fields not sent stay").isEqualTo("日本語");
        assertThat(after.get("model").isJsonNull()).isTrue();
        assertThat(after.get("kanaInput").getAsBoolean()).isTrue();
        stored = languageService.findForUser(uuid);
        assertThat(stored.getStudyNewCards()).isNull();
        assertThat(stored.getKanaInput()).as("on is stored as null").isNull();

        // the whole object sent back is accepted
        after.addProperty("levelDetails", "reads slowly");
        assertThat(call(writer, "PATCH", "/languages/" + uuid, after.toString()).status()).isEqualTo(200);
        assertThat(json(call(reader, "GET", "/languages/" + uuid, null)).getAsJsonObject()
                .get("levelDetails").getAsString()).isEqualTo("reads slowly");

        // wrong bodies change nothing
        assertThat(call(writer, "PATCH", "/languages/" + uuid, "{\"name\":\"x\",\"colour\":\"red\"}").status())
                .isEqualTo(400);
        assertThat(call(writer, "PATCH", "/languages/" + uuid, "{\"name\":\"x\",\"level\":\"D1\"}").status())
                .isEqualTo(400);
        assertThat(call(writer, "PATCH", "/languages/" + uuid, "{\"template\":\"GERMAN\"}").status()).isEqualTo(400);
        assertThat(call(writer, "PATCH", "/languages/" + uuid, "{\"name\":\"  \"}").status()).isEqualTo(400);
        assertThat(call(writer, "PATCH", "/languages/" + uuid, "{\"model\":\"nope\"}").status()).isEqualTo(400);
        assertThat(call(writer, "PATCH", "/languages/" + uuid, "{\"studyNewCards\":-1}").status()).isEqualTo(400);
        assertThat(call(writer, "PATCH", "/languages/" + uuid, "[1]").status()).isEqualTo(400);
        assertThat(call(writer, "PATCH", "/languages/" + existing.getUuid(), "{\"kanaInput\":false}").status())
                .isEqualTo(400);
        assertThat(call(writer, "POST", "/languages", "{\"template\":\"KLINGON\",\"name\":\"x\"}").status())
                .isEqualTo(400);
        assertThat(call(writer, "POST", "/languages", "{\"template\":\"GERMAN\"}").status()).isEqualTo(400);
        assertThat(languageService.findForUser(uuid).getNameOverride()).isEqualTo("日本語");

        ApiResponse deleted = call(writer, "DELETE", "/languages/" + existing.getUuid(), null);
        assertThat(deleted.status()).isEqualTo(200);
        assertThat(languageService.find(existing.getId()).isDeleted()).isTrue();
        assertThat(settingService.getOrCreate(UserSetting.class).getLastLanguage()).isNull();
        assertThat(call(reader, "GET", "/languages/" + existing.getUuid(), null).status()).isEqualTo(404);
        assertThat(json(call(reader, "GET", "/languages", null)).getAsJsonArray()).hasSize(1);
    }

    @Test
    void anotherUsersProfileIsNotFound() throws Exception {
        loginAdmin();
        Language mine = new Language();
        mine.setLanguage(Languages.GERMAN);
        mine.setNameOverride("Deutsch");
        mine = languageService.save(mine);

        loginAdmin();
        String other = apiKeyService.create("other", List.of(ApiScope.WRITE), null).token();
        assertThat(json(call(other, "GET", "/languages", null)).getAsJsonArray()).isEmpty();
        assertThat(call(other, "GET", "/languages/" + mine.getUuid(), null).status()).isEqualTo(404);
        assertThat(call(other, "PATCH", "/languages/" + mine.getUuid(), "{\"note\":\"x\"}").status()).isEqualTo(404);
        assertThat(call(other, "DELETE", "/languages/" + mine.getUuid(), null).status()).isEqualTo(404);
        assertThat(languageService.find(mine.getId()).isDeleted()).isFalse();
    }

    @Test
    void theDescriptionListsTheCalls() throws Exception {
        loginAdmin();
        String reader = apiKeyService.create("read", List.of(ApiScope.READ), null).token();
        String spec = call(reader, "GET", "/openapi.json", null).bodyText();
        assertThat(spec).contains("/languages/{language}", "/language-templates", "Language profiles");
    }
}
