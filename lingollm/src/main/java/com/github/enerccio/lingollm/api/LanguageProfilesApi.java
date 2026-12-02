package com.github.enerccio.lingollm.api;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.settings.UserSetting;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.loc.Localization;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The language profiles of the user over the HTTP API ({@link LanguageApiRoute}): what the profile settings and the
 * creation of a profile do in the UI. A profile is a JSON object:
 * <ul>
 *     <li>{@code uuid}, {@code template} (the {@link Languages} constant, fixed once made), {@code created},
 *     {@code modified} (ISO instants) and {@code lastUsed} (the profile the UI opens at login): read only;</li>
 *     <li>{@code name} (required), {@code note}, {@code level} (a {@link CEFR} constant), {@code levelDetails},
 *     {@code model} (the uuid of an AI of the user, null for the default model), {@code studyRepeatFailed} (null for
 *     the user's setting), {@code studyNewCards} (null for the default, 0 for none), {@code kanaInput} (Japanese only;
 *     null is on).</li>
 * </ul>
 * A change sends only the fields it changes; {@code null} clears a field. An unknown field or a wrong value is a 400.
 */
public class LanguageProfilesApi {

    /** The fields a client may write. */
    static final Set<String> WRITABLE = Set.of("name", "note", "level", "levelDetails", "model", "studyRepeatFailed",
            "studyNewCards", "kanaInput");

    /** The fields a client may only read (sent back unchanged they are accepted). */
    static final Set<String> READ_ONLY = Set.of("uuid", "template", "created", "modified", "lastUsed");

    @Autowired
    private LanguageService languageService;

    @Autowired
    private AIService aiService;

    @Autowired
    private SettingService settingService;

    @Autowired
    private Localization loc;

    /** The templates a profile can be made from: {@code id} (the constant) and {@code name}. */
    public JsonArray templates() {
        JsonArray templates = new JsonArray();
        for (Languages template : Languages.values()) {
            JsonObject json = new JsonObject();
            json.addProperty("id", template.name());
            json.addProperty("name", loc.getValue(template.getLabel()));
            templates.add(json);
        }
        return templates;
    }

    /** The profiles of the user, in the order of the UI's selector. */
    public JsonArray list() throws Exception {
        Long last = lastUsed();
        JsonArray profiles = new JsonArray();
        for (Language profile : languageService.findAllForUser()) {
            profiles.add(toJson(profile, last));
        }
        return profiles;
    }

    /** One profile of the user. */
    public JsonObject get(String uuid) throws Exception {
        return toJson(find(uuid), lastUsed());
    }

    /** Makes a profile: {@code template} and {@code name} are required, the other writable fields may be given. */
    public JsonObject create(byte[] body) throws Exception {
        JsonObject json = parse(body);
        Languages template = template(json.get("template"));
        Language profile = new Language();
        profile.setLanguage(template);
        JsonObject fields = json.deepCopy();
        fields.remove("template");
        if (!fields.has("name")) {
            throw new IllegalArgumentException("name is required");
        }
        apply(profile, fields);
        return toJson(languageService.save(profile), lastUsed());
    }

    /** Changes the fields of a profile the body names. */
    public JsonObject update(String uuid, byte[] body) throws Exception {
        JsonObject json = parse(body);
        Language profile = find(uuid);
        if (json.has("template") && template(json.get("template")) != profile.getLanguage()) {
            throw new IllegalArgumentException("template can't change");
        }
        apply(profile, json);
        return toJson(languageService.save(profile), lastUsed());
    }

    /** Deletes the profile with everything in it (to the trash), as Delete profile in the UI does. */
    public JsonObject delete(String uuid) throws Exception {
        Language profile = find(uuid);
        languageService.delete(profile, false);
        UserSetting setting = settingService.getOrCreate(UserSetting.class);
        if (profile.getId().equals(setting.getLastLanguage())) {
            setting.setLastLanguage(null);
            settingService.save(setting);
        }
        JsonObject answer = new JsonObject();
        answer.addProperty("uuid", profile.getUuid());
        answer.addProperty("deleted", true);
        return answer;
    }

    private Language find(String uuid) throws Exception {
        Language profile = StringUtils.isBlank(uuid) ? null : languageService.findForUser(uuid);
        if (profile == null || profile.isDeleted()) {
            throw new ApiException(404, "No such language profile");
        }
        return profile;
    }

    private Long lastUsed() throws Exception {
        return settingService.getOrCreate(UserSetting.class).getLastLanguage();
    }

    private static JsonObject parse(byte[] body) {
        if (body == null || body.length == 0) {
            throw new IllegalArgumentException("A JSON object is needed as the body");
        }
        try {
            JsonElement json = JsonParser.parseString(new String(body, StandardCharsets.UTF_8));
            if (!json.isJsonObject()) {
                throw new IllegalArgumentException("The body must be a JSON object");
            }
            return json.getAsJsonObject();
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("The body is not JSON: " + e.getMessage());
        }
    }

    private static Languages template(JsonElement value) {
        String name = string(value, "template");
        if (name == null) {
            throw new IllegalArgumentException("template is required");
        }
        try {
            return Languages.valueOf(name);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("No such template: " + name);
        }
    }

    /** Checks every field first, then sets them, so a wrong one changes nothing. */
    private void apply(Language profile, JsonObject json) throws Exception {
        for (String field : json.keySet()) {
            if (!WRITABLE.contains(field) && !READ_ONLY.contains(field)) {
                throw new IllegalArgumentException("Unknown field: " + field);
            }
        }
        String name = json.has("name") ? StringUtils.trimToNull(string(json.get("name"), "name")) : profile.getNameOverride();
        if (name == null) {
            throw new IllegalArgumentException("name can't be empty");
        }
        CEFR level = json.has("level") ? level(json.get("level")) : profile.getUserGrade();
        String model = json.has("model") ? model(json.get("model")) : profile.getModel();
        Integer newCards = json.has("studyNewCards") ? integer(json.get("studyNewCards"), "studyNewCards")
                : profile.getStudyNewCards();
        if (newCards != null && newCards < 0) {
            throw new IllegalArgumentException("studyNewCards can't be negative");
        }
        Boolean kanaInput = json.has("kanaInput") ? bool(json.get("kanaInput"), "kanaInput") : profile.getKanaInput();
        if (kanaInput != null && json.has("kanaInput") && profile.getLanguage() != Languages.JAPANESE) {
            throw new IllegalArgumentException("kanaInput is only for Japanese profiles");
        }

        profile.setNameOverride(name);
        if (json.has("note")) {
            profile.setNote(StringUtils.trimToNull(string(json.get("note"), "note")));
        }
        profile.setUserGrade(level);
        if (json.has("levelDetails")) {
            profile.setUserGradeFineDetails(StringUtils.trimToNull(string(json.get("levelDetails"), "levelDetails")));
        }
        profile.setModel(model);
        if (json.has("studyRepeatFailed")) {
            profile.setStudyRepeatFailed(bool(json.get("studyRepeatFailed"), "studyRepeatFailed"));
        }
        profile.setStudyNewCards(newCards);
        // on is stored as null, as the profile settings do
        profile.setKanaInput(Boolean.TRUE.equals(kanaInput) ? null : kanaInput);
    }

    private static CEFR level(JsonElement value) {
        String name = string(value, "level");
        if (name == null) {
            return null;
        }
        try {
            return CEFR.valueOf(name);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("No such level: " + name);
        }
    }

    private String model(JsonElement value) throws Exception {
        String uuid = string(value, "model");
        if (uuid == null) {
            return null;
        }
        List<AI> models = aiService.findAllForUser();
        if (models.stream().noneMatch(model -> uuid.equals(model.getUuid()))) {
            throw new IllegalArgumentException("No such model: " + uuid);
        }
        return uuid;
    }

    private static String string(JsonElement value, String field) {
        if (value == null || value.isJsonNull()) {
            return null;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(field + " must be a string");
        }
        return value.getAsString();
    }

    private static Boolean bool(JsonElement value, String field) {
        if (value == null || value.isJsonNull()) {
            return null;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException(field + " must be true, false or null");
        }
        return value.getAsBoolean();
    }

    private static Integer integer(JsonElement value, String field) {
        if (value == null || value.isJsonNull()) {
            return null;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(field + " must be a number or null");
        }
        double number = value.getAsDouble();
        if (number != Math.rint(number) || Math.abs(number) > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(field + " must be a whole number");
        }
        return (int) number;
    }

    /** The profile as the API gives it. */
    static JsonObject toJson(Language profile, Long lastUsed) {
        JsonObject json = new JsonObject();
        json.addProperty("uuid", profile.getUuid());
        json.addProperty("template", profile.getLanguage() == null ? null : profile.getLanguage().name());
        json.addProperty("name", profile.getNameOverride());
        json.addProperty("note", profile.getNote());
        json.addProperty("level", profile.getUserGrade() == null ? null : profile.getUserGrade().name());
        json.addProperty("levelDetails", profile.getUserGradeFineDetails());
        json.addProperty("model", profile.getModel());
        json.addProperty("studyRepeatFailed", profile.getStudyRepeatFailed());
        json.addProperty("studyNewCards", profile.getStudyNewCards());
        if (profile.getLanguage() == Languages.JAPANESE) {
            json.addProperty("kanaInput", !Boolean.FALSE.equals(profile.getKanaInput()));
        } else {
            json.add("kanaInput", JsonNull.INSTANCE);
        }
        json.addProperty("lastUsed", profile.getId() != null && profile.getId().equals(lastUsed));
        json.addProperty("created", instant(profile.getCreation()));
        json.addProperty("modified", instant(profile.getModification()));
        return json;
    }

    private static String instant(Date date) {
        return date == null ? null : date.toInstant().toString();
    }

    /** Only the descriptions of the fields, for the routes. */
    static final Map<String, String> FIELDS = Map.of(
            "name", "the name of the profile (required)",
            "note", "free text",
            "level", "A1, A2, B1, B2, C1 or C2",
            "levelDetails", "what the learner can and cannot do",
            "model", "the uuid of a model of the user, null for the default model",
            "studyRepeatFailed", "whether failed cards come again in a session, null for the user's setting",
            "studyNewCards", "new cards per study session, null for the default, 0 for none",
            "kanaInput", "Japanese only: typed romaji turns into kana");
}
