package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Story;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.StoryService;
import com.github.enerccio.lingollm.domain.service.StoryWritingService;
import com.github.enerccio.lingollm.domain.service.StoryWritingService.StoryCallback;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@code StoryWritingService}: the model writes a story from the plot, then the questions about it (a test of the type
 * STORY whose instructions carry the story); a failure of the questions keeps the story.
 */
class StoryWritingTest extends LingoLLMTestBase {

    private static final String SINGLE = "SingleChoiceHandler";
    private static final String WRITING = "WritingQuestionHandler";

    @Autowired
    private StoryWritingService writingService;

    @Autowired
    private StoryService storyService;

    @Autowired
    private TestService testService;

    @Autowired
    private TestQuestionService questionService;

    @Autowired
    private LanguageService languageService;

    private Language language;

    private static class Collect implements StoryCallback {
        final CompletableFuture<Story> story = new CompletableFuture<>();
        final List<String> events = new CopyOnWriteArrayList<>();

        @Override
        public void onStoryWritten(Story written) {
            events.add("written " + written.getTitle());
        }

        @Override
        public void onProgress(int done, int total) {
            events.add(done + "/" + total);
        }

        @Override
        public void onStory(Story s) {
            story.complete(s);
        }

        @Override
        public void onError(Throwable error) {
            story.completeExceptionally(error);
        }

        @Override
        public void onCancel() {
            story.cancel(false);
        }

        Story await() throws Exception {
            return story.get(10, TimeUnit.SECONDS);
        }
    }

    @BeforeEach
    void profile() throws Exception {
        login();
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        l.setUserGrade(CEFR.A2);
        language = languageService.save(l);
    }

    private static JsonObject text(String raw) {
        JsonObject text = new JsonObject();
        text.addProperty("rawString", raw);
        return text;
    }

    private void enqueueStory(String title, String story) {
        JsonObject answer = new JsonObject();
        answer.addProperty("title", title);
        answer.addProperty("story", story);
        answer.addProperty("translation", "The translation of " + title + ".");
        llm.enqueue(MockLLMResponse.text(answer.toString()));
    }

    private void enqueueQuestions() {
        JsonArray questions = new JsonArray();
        for (int i = 0; i < StoryWritingService.QUESTIONS; i++) {
            boolean written = i == StoryWritingService.QUESTIONS - 1;
            JsonObject question = new JsonObject();
            question.addProperty("type", written ? WRITING : SINGLE);
            question.add("instructions", text("Frage " + i));
            if (written) {
                question.add("sampleAnswer", text("Der Hund wartet."));
            } else {
                JsonArray choices = new JsonArray();
                choices.add(text("ja"));
                choices.add(text("nein"));
                question.add("choices", choices);
                question.addProperty("correctAnswer", 0);
            }
            questions.add(question);
        }
        JsonObject answer = new JsonObject();
        answer.add("questions", questions);
        llm.enqueue(MockLLMResponse.text(answer.toString()));
    }

    @org.junit.jupiter.api.Test
    void writesTheStoryThenItsQuestions() throws Exception {
        enqueueStory("Der Hund am Bahnhof", "Ein Hund wartet jeden Tag am Bahnhof.\n\nEines Tages kommt sein Herr.");
        enqueueQuestions();

        Collect collect = new Collect();
        writingService.write(language, createAI(), "A dog waits at a station for its owner", null, collect);
        Story story = collect.await();

        assertThat(llm.getCompletionRequests()).hasSize(2);
        String storyPrompt = llm.getCompletionRequests().get(0).getPromptText();
        assertThat(storyPrompt).contains("graded readers in German")
                .contains("CEFR level A2")
                .contains("A dog waits at a station for its owner")
                .contains("about 200 words")
                .doesNotContain("{{").doesNotContain("rejected");
        String questionsPrompt = llm.getCompletionRequests().get(1).getPromptText();
        assertThat(questionsPrompt).contains("understood the short story below")
                .contains("Ein Hund wartet jeden Tag am Bahnhof.")
                .contains("\"section\" : \"story\"");
        assertThat(collect.events).containsExactly("written Der Hund am Bahnhof", "0/5", "5/5");

        Story loaded = storyService.find(story.getId());
        assertThat(loaded.getTitle()).isEqualTo("Der Hund am Bahnhof");
        assertThat(loaded.getLevel()).isEqualTo(CEFR.A2);
        assertThat(loaded.getPlot()).isEqualTo("A dog waits at a station for its owner");
        assertThat(loaded.getText()).contains("Eines Tages kommt sein Herr.");
        assertThat(loaded.getTranslation()).isEqualTo("The translation of Der Hund am Bahnhof.");
        Test test = storyService.findTest(loaded);
        assertThat(test.getType()).isEqualTo(TestType.STORY);
        assertThat(questionService.findByTest(test)).hasSize(StoryWritingService.QUESTIONS);
        assertThat(storyService.findNewestFirst(language)).extracting(Story::getId).containsExactly(story.getId());

        // deleting the story takes its questions along
        storyService.delete(loaded, false);
        assertThat(storyService.findNewestFirst(language)).isEmpty();
        assertThat(testService.find(test.getId()).isDeleted()).isTrue();
    }

    @org.junit.jupiter.api.Test
    void aBlankStoryIsAskedAgainAndTheLevelCanBeChosen() throws Exception {
        enqueueStory("Leer", "  ");
        enqueueStory("Die Katze", "Die Katze schläft.");
        enqueueQuestions();

        Collect collect = new Collect();
        writingService.write(language, createAI(), "A cat", CEFR.B1, collect);
        Story story = collect.await();

        assertThat(llm.getCompletionRequests()).hasSize(3);
        assertThat(llm.getCompletionRequests().get(1).getPromptText()).contains("rejected")
                .contains("/story: must not be blank")
                .contains("CEFR level B1")
                .contains("about 320 words");
        assertThat(story.getLevel()).isEqualTo(CEFR.B1);
    }

    @org.junit.jupiter.api.Test
    void failedQuestionsKeepTheStoryAndAreWrittenAgain() throws Exception {
        enqueueStory("Der Zug", "Der Zug kommt zu spät.");
        for (int i = 0; i < 10; i++) {
            llm.enqueue(MockLLMResponse.text("{\"questions\": []}"));
        }

        Collect failing = new Collect();
        writingService.write(language, createAI(), "A late train", null, failing);
        assertThatThrownBy(failing::await).isInstanceOf(ExecutionException.class);

        Story story = storyService.findNewestFirst(language).getFirst();
        assertThat(story.getTitle()).isEqualTo("Der Zug");
        assertThat(storyService.findTest(story)).isNull();

        llm.reset();
        enqueueQuestions();
        Collect again = new Collect();
        writingService.writeQuestions(story, createAI(), again);
        Story written = again.await();
        assertThat(written.getId()).isEqualTo(story.getId());
        assertThat(storyService.findTest(written).getType()).isEqualTo(TestType.STORY);
        assertThat(llm.getCompletionRequests()).hasSize(1);
    }
}
