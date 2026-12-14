package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService.TopicCallback;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.llm.commons.test.llm.MockLLMScenario;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the tests of topics share: the items of a lesson (a new grammar point, a new default word, a review) and the
 * answers of the model (the plan, the explanation, the exercises and the split).
 */
public final class TopicFixture {

    public static final String SINGLE = "SingleChoiceHandler";
    public static final String WORD_ORDER = "WordOrderQuestionHandler";

    /** Four blocks: two about weil, two about the house and the review. */
    public static final String EXPLANATION = "## weil\nIch bleibe, weil es regnet.\n\nMore about weil.\n\n"
            + "## Haus\nDas Haus ist groß.\n\nReview: Katze";

    private TopicFixture() {
    }

    /** A new grammar point, a review due and a known word; the defaults have one new word. */
    public static List<Word> items(Language language, GrammarService grammarService, WordService wordService)
            throws Exception {
        Grammar weil = new Grammar();
        weil.setName("weil");
        weil.setMeaning("because");
        weil.setLevel(CEFR.A2);
        weil.setLanguage(language);
        grammarService.save(weil);

        Word katze = word("Katze");
        katze.setLanguage(language);
        katze.setSrsLevel(SrsLevel.APPRENTICE_2);
        katze.setNextReview(Date.from(Instant.now().minus(Duration.ofHours(2))));
        wordService.save(katze);

        Word hund = word("Hund");
        hund.setLanguage(language);
        hund.setSrsLevel(SrsLevel.GURU_1);
        wordService.save(hund);

        return List.of(word("Haus"));
    }

    private static Word word(String name) {
        Word word = new Word();
        word.setName(name);
        word.setReading("");
        word.setLevel(CEFR.A1);
        word.setMeanings(List.of(name.toLowerCase() + " meaning"));
        return word;
    }

    public static void enqueuePlan(MockLLMScenario llm, String title, String... lessons) {
        JsonObject answer = new JsonObject();
        answer.addProperty("title", title);
        JsonArray array = new JsonArray();
        for (String lesson : lessons) {
            JsonObject value = new JsonObject();
            value.addProperty("title", lesson);
            value.addProperty("goal", "Teaches " + lesson + ".");
            array.add(value);
        }
        answer.add("lessons", array);
        llm.enqueue(MockLLMResponse.text(answer.toString()));
    }

    /** A later batch of the plan of a long topic: lessons without the title of the topic. */
    public static void enqueuePlanBatch(MockLLMScenario llm, String... lessons) {
        llm.enqueue(MockLLMResponse.text(lessonsAnswer("Teaches ", lessons).toString()));
    }

    /** The revision of the next lessons: each with the goal "Revised: <title>." */
    public static void enqueueRevision(MockLLMScenario llm, String... lessons) {
        llm.enqueue(MockLLMResponse.text(lessonsAnswer("Revised: ", lessons).toString()));
    }

    private static JsonObject lessonsAnswer(String goal, String... lessons) {
        JsonArray array = new JsonArray();
        for (String lesson : lessons) {
            JsonObject value = new JsonObject();
            value.addProperty("title", lesson);
            value.addProperty("goal", goal + lesson + ".");
            array.add(value);
        }
        JsonObject answer = new JsonObject();
        answer.add("lessons", array);
        return answer;
    }

    /**
     * The explanation of a later lesson (the model chooses nothing itself); its exercises, as many as asked for (the
     * items of a later lesson depend on what the learner did), come from the responder.
     */
    public static void enqueueLaterLesson(MockLLMScenario llm, String title, String explanation) {
        JsonObject answer = new JsonObject();
        answer.addProperty("title", title);
        answer.addProperty("explanation", explanation);
        answer.add("newGrammar", new JsonArray());
        answer.add("newWords", new JsonArray());
        llm.enqueue(MockLLMResponse.text(answer.toString()));
        llm.respondWith(request -> {
            // every question asked for is an object with its section and its type
            Matcher asked = Pattern.compile("\\{[^{}]*\"section\" : \"lesson\"[^{}]*}").matcher(request.getPromptText());
            JsonArray questions = new JsonArray();
            boolean exercises = false;
            while (asked.find()) {
                exercises = true;
                Matcher type = Pattern.compile("\"type\" : \"(\\w+)\"").matcher(asked.group());
                questions.add(question(type.find() ? type.group(1) : SINGLE));
            }
            if (!exercises) {
                // not the exercises: the sentences to translate
                return sentences();
            }
            JsonObject exercisesAnswer = new JsonObject();
            exercisesAnswer.add("questions", questions);
            return MockLLMResponse.text(exercisesAnswer.toString());
        });
    }

    /** The explanation of a lesson (the model chooses nothing itself) and its four exercises. */
    public static void enqueueLesson(MockLLMScenario llm, String title, String explanation) {
        JsonObject answer = new JsonObject();
        answer.addProperty("title", title);
        answer.addProperty("explanation", explanation);
        answer.add("newGrammar", new JsonArray());
        answer.add("newWords", new JsonArray());
        llm.enqueue(MockLLMResponse.text(answer.toString()));
        JsonArray questions = new JsonArray();
        for (String type : List.of(WORD_ORDER, SINGLE, SINGLE, SINGLE)) {
            questions.add(question(type));
        }
        JsonObject exercises = new JsonObject();
        exercises.add("questions", questions);
        llm.enqueue(MockLLMResponse.text(exercises.toString()));
    }

    /** The two sentences to translate at the end of a lesson (the default number). */
    public static MockLLMResponse sentences() {
        JsonArray sentences = new JsonArray();
        for (String[] pair : new String[][]{{"I stay because it rains.", "Ich bleibe, weil es regnet."},
                {"The house is big.", "Das Haus ist groß."}}) {
            JsonObject sentence = new JsonObject();
            sentence.addProperty("sentence", pair[0]);
            sentence.addProperty("translation", pair[1]);
            sentences.add(sentence);
        }
        JsonObject answer = new JsonObject();
        answer.add("sentences", sentences);
        return MockLLMResponse.text(answer.toString());
    }

    /** Every request nothing else answers gets the sentences to translate of a lesson. */
    public static void sentencesByDefault(MockLLMScenario llm) {
        llm.fallback(sentences());
    }

    /** The split: sections of a title, a first block and items. */
    public static void enqueueSplit(MockLLMScenario llm, Object[]... sections) {
        JsonArray array = new JsonArray();
        for (Object[] section : sections) {
            JsonObject value = new JsonObject();
            value.addProperty("title", (String) section[0]);
            value.addProperty("start", (Integer) section[1]);
            JsonArray items = new JsonArray();
            for (int i = 2; i < section.length; i++) {
                items.add((Integer) section[i]);
            }
            value.add("items", items);
            array.add(value);
        }
        JsonObject answer = new JsonObject();
        answer.add("sections", array);
        llm.enqueue(MockLLMResponse.text(answer.toString()));
    }

    private static JsonObject text(String raw) {
        JsonObject text = new JsonObject();
        text.addProperty("rawString", raw);
        return text;
    }

    private static JsonObject question(String type) {
        JsonObject question = new JsonObject();
        question.addProperty("type", type);
        question.add("instructions", text("Choose"));
        if (type.equals(SINGLE)) {
            JsonArray choices = new JsonArray();
            choices.add(text("a"));
            choices.add(text("b"));
            question.add("choices", choices);
            question.addProperty("correctAnswer", 1);
        } else {
            question.addProperty("sentence", "Ich | bleibe | weil | es regnet");
        }
        return question;
    }

    /** Collects what a writing of a topic ends with. */
    public static class Collect implements TopicCallback {
        public final CompletableFuture<ComplexTopic> topic = new CompletableFuture<>();
        public final List<String> events = new CopyOnWriteArrayList<>();

        @Override
        public void onPlanProgress(int planned, int total) {
            events.add("planned " + planned + " of " + total);
        }

        @Override
        public void onPlanned(ComplexTopic planned) {
            events.add("planned " + planned.getTitle());
        }

        @Override
        public void onTopic(ComplexTopic written) {
            topic.complete(written);
        }

        @Override
        public void onError(Throwable error) {
            topic.completeExceptionally(error);
        }

        @Override
        public void onCancel() {
            topic.cancel(false);
        }

        public ComplexTopic await() throws Exception {
            return topic.get(60, TimeUnit.SECONDS);
        }
    }
}
