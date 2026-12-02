package com.github.enerccio.lingollm.api;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.NoteCategory;
import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.UserNote;
import com.github.enerccio.lingollm.domain.model.impl.settings.UserSetting;
import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.StudyGrade;
import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.domain.model.impl.FreeChatMessage;
import com.github.enerccio.lingollm.domain.model.impl.Story;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.FreeChatMessageService;
import com.github.enerccio.lingollm.domain.service.FreeChatService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.UserNoteService;
import com.github.enerccio.lingollm.domain.service.ReviewRecordService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.StoryService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.TestService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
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

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private ReviewRecordService reviewRecordService;

    @Autowired
    private WordService wordService;

    @Autowired
    private TestService testService;

    @Autowired
    private TestResultService testResultService;

    @Autowired
    private StoryService storyService;

    @Autowired
    private FreeChatService freeChatService;

    @Autowired
    private FreeChatMessageService messageService;

    @Autowired
    private UserNoteService noteService;

    private ApiResponse call(String token, String method, String path, String body) {
        Map<String, String> query = new java.util.HashMap<>();
        int question = path.indexOf('?');
        if (question >= 0) {
            for (String pair : path.substring(question + 1).split("&")) {
                String[] parts = pair.split("=", 2);
                query.put(parts[0], parts.length > 1 ? parts[1] : "");
            }
            path = path.substring(0, question);
        }
        return dispatcher.handle(new ApiRequest(method, ApiDispatcher.PREFIX + path, query, "Bearer " + token,
                body == null ? null : body.getBytes(StandardCharsets.UTF_8)));
    }

    private static JsonElement json(ApiResponse response) {
        return JsonParser.parseString(response.bodyText());
    }

    @org.junit.jupiter.api.Test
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
        assertThat(czech.get("onyomiHiragana").isJsonNull()).isTrue();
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
        assertThat(japanese.get("onyomiHiragana").getAsBoolean()).as("off by default").isFalse();
        assertThat(japanese.get("lastUsed").getAsBoolean()).isFalse();
        Language stored = languageService.findForUser(uuid);
        assertThat(stored.getUserGrade()).isEqualTo(CEFR.B1);
        assertThat(stored.getStudyNewCards()).isEqualTo(7);
        assertThat(stored.getModel()).isEqualTo(model.getUuid());

        ApiResponse changed = call(writer, "PATCH", "/languages/" + uuid,
                "{\"note\":\"N3 in July\",\"model\":null,\"studyNewCards\":null,\"kanaInput\":true,"
                        + "\"onyomiHiragana\":true}");
        assertThat(changed.status()).isEqualTo(200);
        JsonObject after = json(changed).getAsJsonObject();
        assertThat(after.get("note").getAsString()).isEqualTo("N3 in July");
        assertThat(after.get("name").getAsString()).as("fields not sent stay").isEqualTo("日本語");
        assertThat(after.get("model").isJsonNull()).isTrue();
        assertThat(after.get("kanaInput").getAsBoolean()).isTrue();
        stored = languageService.findForUser(uuid);
        assertThat(stored.getStudyNewCards()).isNull();
        assertThat(stored.getKanaInput()).as("on is stored as null").isNull();
        assertThat(after.get("onyomiHiragana").getAsBoolean()).isTrue();
        assertThat(stored.isOnyomiInHiragana()).isTrue();

        // the models of the tasks: only the tasks sent change, null clears all
        assertThat(after.getAsJsonObject("models").get("tests").isJsonNull()).isTrue();
        JsonObject withModels = json(call(writer, "PATCH", "/languages/" + uuid,
                "{\"models\":{\"tests\":\"" + model.getUuid() + "\",\"grading\":\"" + model.getUuid() + "\"}}"))
                .getAsJsonObject();
        assertThat(withModels.getAsJsonObject("models").get("tests").getAsString()).isEqualTo(model.getUuid());
        assertThat(withModels.getAsJsonObject("models").get("chat").isJsonNull()).isTrue();
        call(writer, "PATCH", "/languages/" + uuid, "{\"models\":{\"grading\":null}}");
        stored = languageService.findForUser(uuid);
        assertThat(stored.getTaskModel(ModelTask.TESTS)).isEqualTo(model.getUuid());
        assertThat(stored.getTaskModel(ModelTask.GRADING)).isNull();
        assertThat(call(writer, "PATCH", "/languages/" + uuid, "{\"models\":{\"dancing\":null}}").status())
                .isEqualTo(400);
        assertThat(call(writer, "PATCH", "/languages/" + uuid, "{\"models\":{\"chat\":\"nope\"}}").status())
                .isEqualTo(400);
        assertThat(call(writer, "PATCH", "/languages/" + uuid, "{\"models\":[]}").status()).isEqualTo(400);
        call(writer, "PATCH", "/languages/" + uuid, "{\"models\":null}");
        assertThat(languageService.findForUser(uuid).getTaskModel(ModelTask.TESTS)).isNull();
        after = json(call(reader, "GET", "/languages/" + uuid, null)).getAsJsonObject();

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
        assertThat(call(writer, "PATCH", "/languages/" + existing.getUuid(), "{\"onyomiHiragana\":true}").status())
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

    @org.junit.jupiter.api.Test
    void theUsageCountsWhatWasDoneDayByDay() throws Exception {
        loginAdmin();
        Language japanese = new Language();
        japanese.setLanguage(Languages.JAPANESE);
        japanese.setNameOverride("日本語");
        japanese = languageService.save(japanese);
        Language german = new Language();
        german.setLanguage(Languages.GERMAN);
        german.setNameOverride("Deutsch");
        german = languageService.save(german);
        Language idle = new Language();
        idle.setLanguage(Languages.CZECH);
        idle.setNameOverride("Čeština");
        idle = languageService.save(idle);

        statisticsService.recordLogin(japanese);
        statisticsService.recordLesson(japanese);
        Word word = new Word();
        word.setLanguage(japanese);
        word.setName("猫");
        word.setReading("ねこ");
        word.setMeanings(List.of("cat"));
        word.setSrsLevel(SrsLevel.APPRENTICE_1);
        word = wordService.save(word);
        reviewRecordService.record(japanese, word, null, SrsDirection.FORWARD, StudyGrade.NORMAL, SrsLevel.NONE,
                SrsLevel.APPRENTICE_1, ReviewSource.LESSON);
        reviewRecordService.record(japanese, word, null, SrsDirection.FORWARD, StudyGrade.FAIL,
                SrsLevel.APPRENTICE_2, SrsLevel.APPRENTICE_1, ReviewSource.STUDY);
        reviewRecordService.record(japanese, word, null, SrsDirection.FORWARD, StudyGrade.EASY, SrsLevel.ENLIGHTENED,
                SrsLevel.BURNED, ReviewSource.STUDY);
        Test test = new Test();
        test.setLanguage(german);
        test = testService.save(test);
        TestResult result = new TestResult();
        result.setLanguage(german);
        result.setTest(test);
        testResultService.save(result);
        Story story = new Story();
        story.setLanguage(german);
        story.setTitle("Die Katze");
        storyService.save(story);
        FreeChat chat = freeChatService.createFreeChat(german, "Katzen", List.of());
        message(chat, LLMRole.USER, "Hallo");
        message(chat, LLMRole.ASSISTANT, "Hallo!");
        message(chat, LLMRole.USER, "Wie geht's?");
        String reader = apiKeyService.create("read", List.of(ApiScope.READ), null).token();
        String today = statisticsService.today().toString();

        JsonObject one = json(call(reader, "GET", "/languages/" + japanese.getUuid() + "/usage?days=3", null))
                .getAsJsonObject();
        assertThat(one.getAsJsonObject("profile").get("name").getAsString()).isEqualTo("日本語");
        assertThat(one.get("to").getAsString()).isEqualTo(today);
        assertThat(one.get("loginStreak").getAsInt()).isEqualTo(1);
        JsonArray days = one.getAsJsonArray("days");
        assertThat(days).hasSize(3);
        assertThat(days.get(0).getAsJsonObject().getAsJsonObject("reviews").get("total").getAsInt()).isZero();
        JsonObject day = days.get(2).getAsJsonObject();
        assertThat(day.get("day").getAsString()).isEqualTo(today);
        assertThat(day.get("logins").getAsInt()).isEqualTo(1);
        assertThat(day.get("lessons").getAsInt()).isEqualTo(1);
        assertThat(day.getAsJsonObject("reviews").get("right").getAsInt()).isEqualTo(2);
        assertThat(day.getAsJsonObject("reviews").get("wrong").getAsInt()).isEqualTo(1);
        assertThat(day.getAsJsonObject("reviewsBySource").getAsJsonObject("STUDY").get("total").getAsInt())
                .isEqualTo(2);
        assertThat(day.getAsJsonObject("reviewsByType").getAsJsonObject("WORD").get("total").getAsInt()).isEqualTo(3);
        JsonObject learned = day.getAsJsonObject("learned");
        assertThat(learned.get("started").getAsInt()).isEqualTo(1);
        assertThat(learned.get("levelUps").getAsInt()).isEqualTo(2);
        assertThat(learned.get("levelDowns").getAsInt()).isEqualTo(1);
        assertThat(learned.get("burned").getAsInt()).isEqualTo(1);
        assertThat(day.getAsJsonObject("srsChanges").get("words").getAsInt()).isEqualTo(1);
        assertThat(one.getAsJsonObject("totals").getAsJsonObject("reviews").get("total").getAsInt()).isEqualTo(3);

        JsonObject all = json(call(reader, "GET", "/usage", null)).getAsJsonObject();
        assertThat(all.getAsJsonArray("days")).hasSize(7);
        assertThat(all.getAsJsonArray("profiles")).hasSize(3);
        JsonObject sum = all.getAsJsonArray("days").get(6).getAsJsonObject();
        assertThat(sum.getAsJsonObject("reviews").get("total").getAsInt()).isEqualTo(3);
        assertThat(sum.get("tests").getAsInt()).isEqualTo(1);
        assertThat(sum.get("stories").getAsInt()).isEqualTo(1);
        assertThat(sum.get("chatMessages").getAsInt()).as("only the learner's").isEqualTo(2);
        JsonArray used = sum.getAsJsonArray("profiles");
        assertThat(used).as("the idle profile is left out of the day").hasSize(2);
        assertThat(used).extracting(profile -> profile.getAsJsonObject().get("uuid").getAsString())
                .containsExactlyInAnyOrder(japanese.getUuid(), german.getUuid());
        assertThat(all.getAsJsonObject("totals").get("chatMessages").getAsInt()).isEqualTo(2);

        assertThat(call(reader, "GET", "/usage?days=0", null).status()).isEqualTo(400);
        assertThat(call(reader, "GET", "/usage?days=many", null).status()).isEqualTo(400);
        assertThat(call(reader, "GET", "/languages/nope/usage", null).status()).isEqualTo(404);
    }

    @org.junit.jupiter.api.Test
    void notesAreListedWrittenChangedAndDeleted() throws Exception {
        loginAdmin();
        Language german = profile(Languages.GERMAN, "Deutsch");
        Language czech = profile(Languages.CZECH, "Čeština");
        String reader = apiKeyService.create("read", List.of(ApiScope.READ), null).token();
        String writer = apiKeyService.create("write", List.of(ApiScope.WRITE), null).token();
        String notes = "/languages/" + german.getUuid() + "/notes";

        assertThat(json(call(reader, "GET", notes, null)).getAsJsonArray()).isEmpty();
        assertThat(call(reader, "POST", notes, "{\"title\":\"x\"}").status()).isEqualTo(403);

        ApiResponse created = call(writer, "POST", notes,
                "{\"title\":\" Dativ \",\"category\":\"GRAMMAR\",\"text\":\"mit, nach, aus\","
                        + "\"forLessonPlanner\":true}");
        assertThat(created.status()).isEqualTo(201);
        JsonObject dativ = json(created).getAsJsonObject();
        String uuid = dativ.get("uuid").getAsString();
        assertThat(dativ.get("title").getAsString()).isEqualTo("Dativ");
        assertThat(dativ.get("forLessonPlanner").getAsBoolean()).isTrue();
        UserNote stored = noteService.findForUser(uuid);
        assertThat(stored.getLanguage().getId()).isEqualTo(german.getId());
        assertThat(stored.getCategory()).isEqualTo(NoteCategory.GRAMMAR);
        assertThat(noteService.findForLessonPlanner(german)).extracting(UserNote::getUuid).containsExactly(uuid);

        JsonObject other = json(call(writer, "POST", notes, "{\"title\":\"Essen\"}")).getAsJsonObject();
        assertThat(other.get("category").getAsString()).isEqualTo("OTHER");
        assertThat(other.get("text").isJsonNull()).isTrue();
        assertThat(json(call(reader, "GET", notes, null)).getAsJsonArray()).hasSize(2);
        JsonArray grammar = json(call(reader, "GET", notes + "?category=GRAMMAR", null)).getAsJsonArray();
        assertThat(grammar).hasSize(1);
        assertThat(grammar.get(0).getAsJsonObject().get("uuid").getAsString()).isEqualTo(uuid);
        assertThat(call(reader, "GET", notes + "?category=FOOD", null).status()).isEqualTo(400);

        JsonObject changed = json(call(writer, "PATCH", notes + "/" + uuid,
                "{\"text\":null,\"forLessonPlanner\":false,\"category\":\"WORDS\"}")).getAsJsonObject();
        assertThat(changed.get("title").getAsString()).as("fields not sent stay").isEqualTo("Dativ");
        assertThat(changed.get("text").isJsonNull()).isTrue();
        assertThat(changed.get("category").getAsString()).isEqualTo("WORDS");
        assertThat(noteService.findForLessonPlanner(german)).isEmpty();
        // the whole object sent back is accepted
        changed.addProperty("text", "again");
        assertThat(call(writer, "PATCH", notes + "/" + uuid, changed.toString()).status()).isEqualTo(200);
        assertThat(json(call(reader, "GET", notes + "/" + uuid, null)).getAsJsonObject().get("text").getAsString())
                .isEqualTo("again");

        // wrong bodies change nothing
        assertThat(call(writer, "POST", notes, "{\"text\":\"no title\"}").status()).isEqualTo(400);
        assertThat(call(writer, "PATCH", notes + "/" + uuid, "{\"title\":\" \"}").status()).isEqualTo(400);
        assertThat(call(writer, "PATCH", notes + "/" + uuid, "{\"title\":\"" + "x".repeat(256) + "\"}").status())
                .isEqualTo(400);
        assertThat(call(writer, "PATCH", notes + "/" + uuid, "{\"colour\":\"red\"}").status()).isEqualTo(400);
        assertThat(call(writer, "PATCH", notes + "/" + uuid, "{\"category\":\"FOOD\"}").status()).isEqualTo(400);
        assertThat(call(writer, "PATCH", notes + "/" + uuid, "{\"uuid\":\"other\"}").status()).isEqualTo(400);
        assertThat(noteService.findForUser(uuid).getTitle()).isEqualTo("Dativ");

        // a note is found only under its own profile
        assertThat(call(reader, "GET", "/languages/" + czech.getUuid() + "/notes/" + uuid, null).status())
                .isEqualTo(404);
        assertThat(call(reader, "GET", "/languages/nope/notes", null).status()).isEqualTo(404);

        ApiResponse deleted = call(writer, "DELETE", notes + "/" + uuid, null);
        assertThat(deleted.status()).isEqualTo(200);
        assertThat(noteService.find(stored.getId()).isDeleted()).isTrue();
        assertThat(call(reader, "GET", notes + "/" + uuid, null).status()).isEqualTo(404);
        assertThat(json(call(reader, "GET", notes, null)).getAsJsonArray()).hasSize(1);

        // another user sees none of it
        loginAdmin();
        String stranger = apiKeyService.create("other", List.of(ApiScope.WRITE), null).token();
        assertThat(call(stranger, "GET", notes, null).status()).isEqualTo(404);
        assertThat(call(stranger, "PATCH", notes + "/" + other.get("uuid").getAsString(), "{\"title\":\"x\"}")
                .status()).isEqualTo(404);
    }

    private Language profile(Languages template, String name) throws Exception {
        Language profile = new Language();
        profile.setLanguage(template);
        profile.setNameOverride(name);
        return languageService.save(profile);
    }

    private void message(FreeChat chat, LLMRole role, String text) throws Exception {
        FreeChatMessage message = new FreeChatMessage();
        message.setLanguage(chat.getLanguage());
        message.setParentChat(chat);
        message.setRole(role);
        message.setContents(text);
        messageService.save(message);
    }

    @org.junit.jupiter.api.Test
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

    @org.junit.jupiter.api.Test
    void theDescriptionListsTheCalls() throws Exception {
        loginAdmin();
        String reader = apiKeyService.create("read", List.of(ApiScope.READ), null).token();
        String spec = call(reader, "GET", "/openapi.json", null).bodyText();
        assertThat(spec).contains("/languages/{language}", "/language-templates", "Language profiles",
                "/languages/{language}/notes/{note}");
    }
}
