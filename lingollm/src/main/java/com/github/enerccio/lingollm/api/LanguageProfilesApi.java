package com.github.enerccio.lingollm.api;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.settings.UserSetting;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.LearningUsageService;
import com.github.enerccio.lingollm.domain.service.dto.DailyUsage;
import com.github.enerccio.lingollm.domain.service.dto.ReviewCounts;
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
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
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
 *     {@code model} (the uuid of an AI of the user, null for the default model), {@code models} (an object from a
 *     {@link ModelTask#getKey() task} to the uuid of an AI of the user for that task, null for the model of the
 *     profile; a change sets only the tasks it names), {@code studyRepeatFailed} (null for
 *     the user's setting), {@code studyNewCards} (null for the default, 0 for none), {@code kanaInput} (Japanese only;
 *     null is on), {@code onyomiHiragana} (Japanese only: the on'yomi shown in hiragana; null is off).</li>
 * </ul>
 * A change sends only the fields it changes; {@code null} clears a field. An unknown field or a wrong value is a 400.
 */
public class LanguageProfilesApi {

    /** The fields a client may write. */
    static final Set<String> WRITABLE = Set.of("name", "note", "level", "levelDetails", "model", "models",
            "studyRepeatFailed", "studyNewCards", "kanaInput", "onyomiHiragana");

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

    @Autowired
    private LearningUsageService learningUsageService;

    @Autowired
    private StatisticsService statisticsService;

    /** The days a usage call reads without {@code days}. */
    static final int DEFAULT_USAGE_DAYS = 7;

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

    /**
     * What the learner did in one profile, day by day: {@code profile}, {@code from}, {@code to}, {@code loginStreak},
     * {@code totals} and {@code days} (oldest first, every day of the period).
     */
    public JsonObject usage(String uuid, String days) throws Exception {
        Language profile = find(uuid);
        List<DailyUsage> usage = learningUsageService.lastDays(profile, days(days));
        JsonObject json = new JsonObject();
        json.add("profile", reference(profile));
        period(json, usage);
        json.addProperty("loginStreak", statisticsService.loginStreak(profile));
        json.add("totals", usageJson(total(usage)));
        JsonArray array = new JsonArray();
        for (DailyUsage day : usage) {
            JsonObject entry = usageJson(day);
            entry.addProperty("day", day.getDay().toString());
            array.add(entry);
        }
        json.add("days", array);
        return json;
    }

    /**
     * What the learner did in all their profiles, day by day: {@code from}, {@code to}, {@code totals}, {@code profiles}
     * (each with its {@code loginStreak} and {@code totals}) and {@code days} (oldest first, every day of the period,
     * with the sums and under {@code profiles} the profiles that were used that day).
     */
    public JsonObject usage(String days) throws Exception {
        int count = days(days);
        List<Language> profiles = languageService.findAllForUser();
        Map<Language, List<DailyUsage>> byProfile = new LinkedHashMap<>();
        for (Language profile : profiles) {
            byProfile.put(profile, learningUsageService.lastDays(profile, count));
        }
        List<DailyUsage> sums = learningUsageService.lastDays(null, count);
        JsonObject json = new JsonObject();
        period(json, sums);
        JsonArray profileArray = new JsonArray();
        for (Map.Entry<Language, List<DailyUsage>> entry : byProfile.entrySet()) {
            JsonObject profile = reference(entry.getKey());
            profile.addProperty("loginStreak", statisticsService.loginStreak(entry.getKey()));
            profile.add("totals", usageJson(total(entry.getValue())));
            profileArray.add(profile);
        }
        JsonArray dayArray = new JsonArray();
        for (int i = 0; i < sums.size(); i++) {
            DailyUsage sum = sums.get(i);
            JsonArray used = new JsonArray();
            for (Map.Entry<Language, List<DailyUsage>> entry : byProfile.entrySet()) {
                DailyUsage day = entry.getValue().get(i);
                sum.add(day);
                if (!day.isEmpty()) {
                    JsonObject profileDay = usageJson(day);
                    profileDay.addProperty("uuid", entry.getKey().getUuid());
                    used.add(profileDay);
                }
            }
            JsonObject entry = usageJson(sum);
            entry.addProperty("day", sum.getDay().toString());
            entry.add("profiles", used);
            dayArray.add(entry);
        }
        json.add("totals", usageJson(total(sums)));
        json.add("profiles", profileArray);
        json.add("days", dayArray);
        return json;
    }

    private static int days(String value) {
        if (StringUtils.isBlank(value)) {
            return DEFAULT_USAGE_DAYS;
        }
        try {
            int days = Integer.parseInt(value.trim());
            if (days >= 1 && days <= LearningUsageService.MAX_DAYS) {
                return days;
            }
        } catch (NumberFormatException e) {
            // the message below
        }
        throw new IllegalArgumentException("days must be a number from 1 to " + LearningUsageService.MAX_DAYS);
    }

    private static void period(JsonObject json, List<DailyUsage> days) {
        json.addProperty("from", days.getFirst().getDay().toString());
        json.addProperty("to", days.getLast().getDay().toString());
    }

    private static DailyUsage total(List<DailyUsage> days) {
        DailyUsage total = new DailyUsage(null);
        days.forEach(total::add);
        return total;
    }

    private static JsonObject reference(Language profile) {
        JsonObject json = new JsonObject();
        json.addProperty("uuid", profile.getUuid());
        json.addProperty("template", profile.getLanguage() == null ? null : profile.getLanguage().name());
        json.addProperty("name", profile.getNameOverride());
        return json;
    }

    /** The counts of a day (or of a period) as the API gives them. */
    static JsonObject usageJson(DailyUsage usage) {
        JsonObject json = new JsonObject();
        json.addProperty("logins", usage.getLogins());
        json.addProperty("lessons", usage.getLessons());
        json.add("reviews", counts(usage.getReviews()));
        JsonObject bySource = new JsonObject();
        usage.getReviewsBySource().forEach((source, counts) -> bySource.add(source.name(), counts(counts)));
        json.add("reviewsBySource", bySource);
        JsonObject byType = new JsonObject();
        usage.getReviewsByType().forEach((type, counts) -> byType.add(type.name(), counts(counts)));
        json.add("reviewsByType", byType);
        JsonObject learned = new JsonObject();
        learned.addProperty("started", usage.getStarted());
        learned.addProperty("levelUps", usage.getLevelUps());
        learned.addProperty("levelDowns", usage.getLevelDowns());
        learned.addProperty("burned", usage.getBurned());
        json.add("learned", learned);
        JsonObject srs = new JsonObject();
        srs.addProperty("total", usage.getSrsChanges());
        srs.addProperty("words", usage.getWordSrsChanges());
        srs.addProperty("grammar", usage.getGrammarSrsChanges());
        JsonObject glyphs = new JsonObject();
        usage.getGlyphSrsChanges().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(entry -> glyphs.addProperty(entry.getKey().name(), entry.getValue()));
        srs.add("glyphs", glyphs);
        json.add("srsChanges", srs);
        json.addProperty("tests", usage.getTests());
        json.addProperty("stories", usage.getStories());
        json.addProperty("chatMessages", usage.getChatMessages());
        return json;
    }

    private static JsonObject counts(ReviewCounts counts) {
        JsonObject json = new JsonObject();
        json.addProperty("right", counts.right());
        json.addProperty("wrong", counts.wrong());
        json.addProperty("total", counts.total());
        return json;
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

    static JsonObject parse(byte[] body) {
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
        Map<ModelTask, String> taskModels = taskModels(json.get("models"), json.has("models"));
        Integer newCards = json.has("studyNewCards") ? integer(json.get("studyNewCards"), "studyNewCards")
                : profile.getStudyNewCards();
        if (newCards != null && newCards < 0) {
            throw new IllegalArgumentException("studyNewCards can't be negative");
        }
        Boolean kanaInput = json.has("kanaInput") ? bool(json.get("kanaInput"), "kanaInput") : profile.getKanaInput();
        if (kanaInput != null && json.has("kanaInput") && profile.getLanguage() != Languages.JAPANESE) {
            throw new IllegalArgumentException("kanaInput is only for Japanese profiles");
        }
        Boolean onyomiHiragana = json.has("onyomiHiragana") ? bool(json.get("onyomiHiragana"), "onyomiHiragana")
                : profile.getOnyomiHiragana();
        if (onyomiHiragana != null && json.has("onyomiHiragana") && profile.getLanguage() != Languages.JAPANESE) {
            throw new IllegalArgumentException("onyomiHiragana is only for Japanese profiles");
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
        taskModels.forEach(profile::setTaskModel);
        if (json.has("studyRepeatFailed")) {
            profile.setStudyRepeatFailed(bool(json.get("studyRepeatFailed"), "studyRepeatFailed"));
        }
        profile.setStudyNewCards(newCards);
        // on is stored as null, as the profile settings do
        profile.setKanaInput(Boolean.TRUE.equals(kanaInput) ? null : kanaInput);
        // off is stored as null
        profile.setOnyomiHiragana(Boolean.TRUE.equals(onyomiHiragana) ? Boolean.TRUE : null);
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

    /**
     * The models of the tasks the value names (all of them, unset, for a null value), checked; nothing when the field
     * is not sent.
     */
    private Map<ModelTask, String> taskModels(JsonElement value, boolean sent) throws Exception {
        Map<ModelTask, String> models = new EnumMap<>(ModelTask.class);
        if (!sent) {
            return models;
        }
        if (value == null || value.isJsonNull()) {
            for (ModelTask task : ModelTask.values()) {
                models.put(task, null);
            }
            return models;
        }
        if (!value.isJsonObject()) {
            throw new IllegalArgumentException("models must be an object or null");
        }
        for (Map.Entry<String, JsonElement> entry : value.getAsJsonObject().entrySet()) {
            ModelTask task = ModelTask.ofKey(entry.getKey());
            if (task == null) {
                throw new IllegalArgumentException("No such task: " + entry.getKey());
            }
            models.put(task, model(entry.getValue(), "models." + entry.getKey()));
        }
        return models;
    }

    private String model(JsonElement value) throws Exception {
        return model(value, "model");
    }

    private String model(JsonElement value, String field) throws Exception {
        String uuid = string(value, field);
        if (uuid == null) {
            return null;
        }
        List<AI> models = aiService.findAllForUser();
        if (models.stream().noneMatch(model -> uuid.equals(model.getUuid()))) {
            throw new IllegalArgumentException("No such model: " + uuid);
        }
        return uuid;
    }

    static String string(JsonElement value, String field) {
        if (value == null || value.isJsonNull()) {
            return null;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(field + " must be a string");
        }
        return value.getAsString();
    }

    static Boolean bool(JsonElement value, String field) {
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
        JsonObject models = new JsonObject();
        for (ModelTask task : ModelTask.values()) {
            models.addProperty(task.getKey(), profile.getTaskModel(task));
        }
        json.add("models", models);
        json.addProperty("studyRepeatFailed", profile.getStudyRepeatFailed());
        json.addProperty("studyNewCards", profile.getStudyNewCards());
        if (profile.getLanguage() == Languages.JAPANESE) {
            json.addProperty("kanaInput", !Boolean.FALSE.equals(profile.getKanaInput()));
            json.addProperty("onyomiHiragana", profile.isOnyomiInHiragana());
        } else {
            json.add("kanaInput", JsonNull.INSTANCE);
            json.add("onyomiHiragana", JsonNull.INSTANCE);
        }
        json.addProperty("lastUsed", profile.getId() != null && profile.getId().equals(lastUsed));
        json.addProperty("created", instant(profile.getCreation()));
        json.addProperty("modified", instant(profile.getModification()));
        return json;
    }

    static String instant(Date date) {
        return date == null ? null : date.toInstant().toString();
    }

    /** Only the descriptions of the fields, for the routes. */
    static final Map<String, String> FIELDS = Map.ofEntries(
            Map.entry("name", "the name of the profile (required)"),
            Map.entry("note", "free text"),
            Map.entry("level", "A1, A2, B1, B2, C1 or C2"),
            Map.entry("levelDetails", "what the learner can and cannot do"),
            Map.entry("model", "the uuid of a model of the user, null for the default model"),
            Map.entry("models", "an object from a task (" + String.join(", ", Arrays.stream(ModelTask.values())
                    .map(ModelTask::getKey).toList()) + ") to the uuid of a model of the user for it, null for the"
                    + " model of the profile; only the tasks sent change, null clears all"),
            Map.entry("studyRepeatFailed", "whether failed cards come again in a session, null for the user's setting"),
            Map.entry("studyNewCards", "new cards per study session, null for the default, 0 for none"),
            Map.entry("kanaInput", "Japanese only: typed romaji turns into kana"),
            Map.entry("onyomiHiragana", "Japanese only: the on'yomi of kanji are shown in hiragana"));
}
