package com.github.enerccio.lingollm.api;

import com.github.enerccio.lingollm.domain.service.ComplexTopicService;
import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.impl.TopicFixture;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.api.ApiDispatcher;
import com.github.enerccio.llm.commons.api.ApiRequest;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.domain.security.model.ApiScope;
import com.github.enerccio.llm.commons.domain.security.service.ApiKeyService;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** A topic gone through over the HTTP API, as the guided view of the phone does it. */
class TopicsApiTest extends LingoLLMTestBase {

    @Autowired
    private ApiDispatcher dispatcher;

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private WordService wordService;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private TopicGenerationService generationService;

    private String token;

    private ApiResponse call(String method, String path, String body) {
        Map<String, String> query = new HashMap<>();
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

    private JsonObject ok(String method, String path, String body) {
        ApiResponse response = call(method, path, body);
        assertThat(response.status()).as(method + " " + path + ": " + response.bodyText()).isBetween(200, 202);
        return JsonParser.parseString(response.bodyText()).getAsJsonObject();
    }

    /** Asks for the job until it ends. */
    private JsonObject await(String profile, JsonObject job) throws InterruptedException {
        String path = "/languages/" + profile + "/lesson-jobs/" + job.get("id").getAsString();
        for (int i = 0; i < 600; i++) {
            JsonObject now = ok("GET", path, null);
            if (!"working".equals(now.get("state").getAsString())) {
                return now;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("The job did not end");
    }

    private static String check(String question, String answer) {
        JsonObject body = new JsonObject();
        body.addProperty("question", question);
        body.addProperty("answer", answer);
        return body.toString();
    }

    @org.junit.jupiter.api.Test
    void aTopicIsGoneThroughOverTheApi() throws Exception {
        loginAdmin();
        token = apiKeyService.create("phone", List.of(ApiScope.READ, ApiScope.WRITE), null).token();
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        l.setUserGrade(CEFR.A2);
        Language language = languageService.save(l);
        List<Word> defaults = TopicFixture.items(language, grammarService, wordService);
        TopicFixture.sentencesByDefault(llm);
        TopicFixture.enqueuePlan(llm, "Rainy days", "Why it rains", "At home");
        TopicFixture.enqueueLesson(llm, "Weil and the house", TopicFixture.EXPLANATION);
        TopicFixture.enqueueSplit(llm, new Object[]{"Weil", 0, 0}, new Object[]{"The house", 2, 1});
        TopicFixture.Collect collect = new TopicFixture.Collect();
        generationService.create(language, createAI(), "rain", 2, defaults, collect);
        ComplexTopic created = collect.await();
        String profile = language.getUuid();
        String base = "/languages/" + profile + "/topics";

        JsonObject list = ok("GET", base, null);
        assertThat(list.get("maxLessons").getAsInt()).isEqualTo(ComplexTopicService.MAX_LESSONS);
        JsonObject listed = list.getAsJsonArray("topics").get(0).getAsJsonObject();
        assertThat(listed.get("uuid").getAsString()).isEqualTo(created.getUuid());
        assertThat(listed.get("status").getAsString()).isEqualTo("LESSON");

        String one = base + "/" + created.getUuid();
        JsonObject topic = ok("GET", one, null);
        assertThat(topic.get("step").getAsInt()).isZero();
        JsonArray steps = topic.getAsJsonArray("steps");
        assertThat(steps.get(0).getAsJsonObject().get("kind").getAsString()).isEqualTo("PART");
        assertThat(steps.get(1).getAsJsonObject().get("kind").getAsString()).isEqualTo("EXERCISES");
        assertThat(steps.get(1).getAsJsonObject().get("finishesLesson").getAsBoolean()).isFalse();
        assertThat(steps.get(3).getAsJsonObject().get("finishesLesson").getAsBoolean()).isTrue();
        JsonObject part = topic.getAsJsonArray("parts").get(0).getAsJsonObject();
        assertThat(part.get("goal").getAsString()).isEqualTo("Teaches Why it rains.");
        String lesson = part.get("lesson").getAsString();
        JsonArray sections = part.getAsJsonArray("sections");
        assertThat(sections.get(0).getAsJsonObject().get("text").getAsString()).contains("weil");
        JsonArray first = sections.get(0).getAsJsonObject().getAsJsonArray("questions");
        JsonArray second = sections.get(1).getAsJsonObject().getAsJsonArray("questions");
        assertThat(first).hasSize(2);
        assertThat(second).hasSize(2);
        assertThat(topic.getAsJsonArray("parts").get(1).getAsJsonObject().has("lesson")).isFalse();

        // the steps one by one; a step skipped is refused, one sent again changes nothing
        assertThat(call("POST", one + "/advance", "{\"step\": 3}").status()).isEqualTo(400);
        assertThat(ok("POST", one + "/advance", "{\"step\": 1}").get("step").getAsInt()).isEqualTo(1);
        assertThat(ok("POST", one + "/advance", "{\"step\": 1}").get("step").getAsInt()).isEqualTo(1);

        // the exercises checked one by one: a word order right, a choice wrong with the right one
        String lessons = "/languages/" + profile + "/lessons/" + lesson;
        JsonObject right = ok("POST", lessons + "/check", check(first.get(0).getAsString(), "[0,1,2,3]"));
        assertThat(right.get("verdict").getAsString()).isEqualTo("CORRECT");
        JsonObject wrong = ok("POST", lessons + "/check", check(first.get(1).getAsString(), "0"));
        assertThat(wrong.get("verdict").getAsString()).isEqualTo("WRONG");
        assertThat(wrong.get("correct").getAsString()).isEqualTo("b");
        assertThat(wrong.get("otherOrders").getAsBoolean()).isFalse();
        JsonObject order = ok("POST", lessons + "/check", check(first.get(0).getAsString(), "[1,0,2,3]"));
        assertThat(order.get("verdict").getAsString()).isEqualTo("WRONG");
        assertThat(order.get("otherOrders").getAsBoolean()).isTrue();
        ok("POST", lessons + "/check", check(first.get(0).getAsString(), "[0,1,2,3]"));
        assertThat(call("POST", lessons + "/check", "{\"question\": \"nope\", \"answer\": \"1\"}").status())
                .isEqualTo(400);

        ok("POST", one + "/advance", "{\"step\": 2}");
        ok("POST", one + "/advance", "{\"step\": 3}");
        ok("POST", lessons + "/check", check(second.get(0).getAsString(), "1"));
        JsonObject dontKnow = ok("POST", lessons + "/check",
                "{\"question\": \"" + second.get(1).getAsString() + "\", \"dontKnow\": true}");
        assertThat(dontKnow.get("verdict").getAsString()).isEqualTo("WRONG");

        // the last exercises of the lesson: judged (nothing for the model) and the lesson finished
        JsonObject judging = ok("POST", lessons + "/finish", null);
        assertThat(await(profile, judging).get("state").getAsString()).isEqualTo("done");
        JsonObject judgedLesson = ok("GET", lessons, null);
        assertThat(judgedLesson.get("finished").getAsBoolean()).isTrue();
        topic = ok("GET", one, null);
        part = topic.getAsJsonArray("parts").get(0).getAsJsonObject();
        assertThat(part.get("finished").getAsBoolean()).isTrue();
        assertThat(part.get("maxScore").getAsInt()).isPositive();

        // the review after the lesson: a session of the Study tab's kind
        ok("POST", one + "/advance", "{\"step\": 4}");
        assertThat(ok("GET", one, null).getAsJsonArray("steps").get(4).getAsJsonObject().get("kind").getAsString())
                .isEqualTo("REVIEW");
        JsonObject review = ok("GET", one + "/review", null);
        assertThat(review.get("name").getAsString()).isEqualTo("Rainy days");
        assertThat(review.has("cards")).isTrue();
        assertThat(call("GET", one + "/review?lesson=7", null).status()).isEqualTo(404);

        // the translation: answered, graded by the model
        ok("POST", one + "/advance", "{\"step\": 5}");
        String translation = part.get("translation").getAsString();
        String translations = "/languages/" + profile + "/translations/" + translation;
        JsonObject exercise = ok("GET", translations, null);
        assertThat(exercise.getAsJsonArray("sentences")).hasSize(2);
        assertThat(exercise.getAsJsonArray("sentences").get(0).getAsJsonObject().get("sample").isJsonNull())
                .isTrue();
        assertThat(call("POST", translations + "/grade", null).status()).isEqualTo(409);
        exercise = ok("PUT", translations + "/answers",
                "{\"answers\": [\"Ich bleibe, weil es regnet.\", \"Das Haus ist groß.\"]}");
        assertThat(exercise.getAsJsonArray("sentences").get(1).getAsJsonObject().get("answer").getAsString())
                .isEqualTo("Das Haus ist groß.");
        enqueueGrades();
        JsonObject grading = ok("POST", translations + "/grade", null);
        assertThat(grading.get("type").getAsString()).isEqualTo("GRADE");
        assertThat(await(profile, grading).get("state").getAsString()).isEqualTo("done");
        exercise = ok("GET", translations, null);
        assertThat(exercise.get("graded").getAsBoolean()).isTrue();
        assertThat(exercise.get("summary").getAsString()).isEqualTo("Well done.");
        assertThat(exercise.getAsJsonArray("sentences").get(0).getAsJsonObject().get("sample").getAsString())
                .isNotBlank();
        // graded is done: the answers and their grading stay
        assertThat(call("PUT", translations + "/answers", "{\"answers\": [\"Anders.\", \"Anders.\"]}").status())
                .isEqualTo(409);
        assertThat(call("POST", translations + "/grade", null).status()).isEqualTo(409);
        assertThat(ok("GET", translations, null).getAsJsonArray("sentences").get(1).getAsJsonObject().get("answer")
                .getAsString()).isEqualTo("Das Haus ist groß.");

        // the next lesson is not written yet; the report only for a finished topic
        topic = ok("POST", one + "/advance", "{\"step\": 6}");
        assertThat(topic.get("status").getAsString()).isEqualTo("WAITING");
        assertThat(call("POST", one + "/report", null).status()).isEqualTo(409);

        // another profile does not have the topic
        Language other = new Language();
        other.setLanguage(Languages.CZECH);
        other = languageService.save(other);
        assertThat(call("GET", "/languages/" + other.getUuid() + "/topics/" + created.getUuid(), null).status())
                .isEqualTo(404);
    }

    private void enqueueGrades() {
        JsonArray verdicts = new JsonArray();
        for (int i = 0; i < 2; i++) {
            JsonObject verdict = new JsonObject();
            verdict.addProperty("verdict", "CORRECT");
            verdict.addProperty("correction", "");
            verdict.addProperty("explanation", "Fine.");
            verdicts.add(verdict);
        }
        JsonObject answer = new JsonObject();
        answer.add("verdicts", verdicts);
        answer.addProperty("summary", "Well done.");
        llm.enqueue(MockLLMResponse.text(answer.toString()));
    }
}
