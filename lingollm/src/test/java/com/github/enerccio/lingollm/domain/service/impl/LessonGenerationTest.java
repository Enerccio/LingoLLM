package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonGenerationService;
import com.github.enerccio.lingollm.domain.service.LessonGenerationService.LessonCallback;
import com.github.enerccio.lingollm.domain.service.LessonGenerationService.NothingToLearnException;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@code LessonGenerationService}: the model writes the explanation of the chosen items, then the exercises, one or two
 * per item; the lesson is saved with the item of every question.
 */
class LessonGenerationTest extends LingoLLMTestBase {

    private static final String SINGLE = "SingleChoiceHandler";
    private static final String WORD_ORDER = "WordOrderQuestionHandler";

    @Autowired
    private LessonGenerationService generationService;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private WordService wordService;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private TestQuestionService questionService;

    private Language language;

    private static class Collect implements LessonCallback {
        final CompletableFuture<Lesson> lesson = new CompletableFuture<>();
        final List<String> progress = new CopyOnWriteArrayList<>();

        @Override
        public void onLesson(Lesson l) {
            lesson.complete(l);
        }

        @Override
        public void onError(Throwable error) {
            lesson.completeExceptionally(error);
        }

        @Override
        public void onCancel() {
            lesson.cancel(false);
        }

        @Override
        public void onProgress(int done, int total) {
            progress.add(done + "/" + total);
        }

        Lesson await() throws Exception {
            return lesson.get(10, TimeUnit.SECONDS);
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

    private static Word word(String name, CEFR level) {
        Word word = new Word();
        word.setName(name);
        word.setReading("");
        word.setLevel(level);
        word.setMeanings(List.of(name.toLowerCase() + " meaning"));
        return word;
    }

    /** A new grammar point, a review due and a known word; the defaults have one new word. */
    private List<Word> items() throws Exception {
        Grammar weil = new Grammar();
        weil.setName("weil");
        weil.setMeaning("because");
        weil.setLevel(CEFR.A2);
        weil.setLanguage(language);
        grammarService.save(weil);

        Word katze = word("Katze", CEFR.A1);
        katze.setLanguage(language);
        katze.setSrsLevel(SrsLevel.APPRENTICE_2);
        katze.setNextReview(Date.from(Instant.now().minus(Duration.ofHours(2))));
        wordService.save(katze);

        Word hund = word("Hund", CEFR.A1);
        hund.setLanguage(language);
        hund.setSrsLevel(SrsLevel.GURU_1);
        wordService.save(hund);

        return List.of(word("Haus", CEFR.A1));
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

    private void enqueueExercises(String... types) {
        JsonArray questions = new JsonArray();
        for (String type : types) {
            questions.add(question(type));
        }
        JsonObject answer = new JsonObject();
        answer.add("questions", questions);
        llm.enqueue(MockLLMResponse.text(answer.toString()));
    }

    private void enqueueExplanation(String title, String explanation) {
        JsonObject answer = new JsonObject();
        answer.addProperty("title", title);
        answer.addProperty("explanation", explanation);
        llm.enqueue(MockLLMResponse.text(answer.toString()));
    }

    @org.junit.jupiter.api.Test
    void writesTheExplanationThenAnExerciseForEveryItem() throws Exception {
        List<Word> defaults = items();
        enqueueExplanation("Weil and the house", "## weil\nIch bleibe, weil es regnet.");
        enqueueExercises(WORD_ORDER, SINGLE, SINGLE, SINGLE);

        Collect collect = new Collect();
        generationService.createLesson(language, createAI(), LessonKind.DAILY, defaults, collect);
        Lesson lesson = collect.await();

        assertThat(llm.getCompletionRequests()).hasSize(2);
        String explanationPrompt = llm.getCompletionRequests().get(0).getPromptText();
        assertThat(explanationPrompt).contains("learner of German at the CEFR")
                .contains("level A2")
                .contains("- the grammar point weil: because")
                .contains("- the word Haus: haus meaning")
                .contains("- the word Katze: katze meaning")
                .contains("these words the learner knows: Hund")
                .doesNotContain("{{").doesNotContain("rejected");
        String exercisesPrompt = llm.getCompletionRequests().get(1).getPromptText();
        assertThat(exercisesPrompt).contains("exercises of a lesson titled \"Weil and the house\"")
                .contains("Practises the grammar point weil: because, new to the learner")
                .contains("Reviews the word Katze")
                .contains("\"section\" : \"lesson\"")
                .contains("Hund");
        assertThat(collect.progress).containsExactly("0/4", "4/4");

        assertThat(lesson.getTitle()).isEqualTo("Weil and the house");
        assertThat(lesson.getKind()).isEqualTo(LessonKind.DAILY);
        assertThat(lesson.isFinished()).isFalse();
        Lesson loaded = lessonService.find(lesson.getId());
        assertThat(loaded.getExplanation()).contains("weil es regnet");
        assertThat(loaded.getItems()).extracting(LessonItemRef::name).containsExactly("weil", "Haus", "Katze");
        assertThat(loaded.getItems()).extracting(LessonItemRef::role)
                .containsExactly(LessonItemRef.Role.NEW, LessonItemRef.Role.NEW, LessonItemRef.Role.REVIEW);
        assertThat(loaded.getQuestionItems()).containsExactly(0, 0, 1, 2);
        assertThat(lessonService.findToday(language).getId()).isEqualTo(lesson.getId());

        Test test = lessonService.findTest(loaded);
        assertThat(test.getType()).isEqualTo(TestType.LESSON);
        assertThat(test.getName()).isEqualTo("Weil and the house");
        assertThat(questionService.findByTest(test)).extracting(TestQuestion::getOrdinal).containsExactly(0, 1, 2, 3);
    }

    @org.junit.jupiter.api.Test
    void anExplanationThatIsNotWhatWasAskedIsAskedForAgain() throws Exception {
        List<Word> defaults = items();
        llm.enqueue(MockLLMResponse.text("{\"title\": \"No text\"}"));
        enqueueExplanation("  ", "text");
        enqueueExplanation("Weil", "text");
        enqueueExercises(WORD_ORDER, SINGLE, SINGLE, SINGLE);

        Collect collect = new Collect();
        generationService.createLesson(language, createAI(), LessonKind.EXTRA, defaults, collect);
        Lesson lesson = collect.await();

        assertThat(llm.getCompletionRequests()).hasSize(4);
        assertThat(llm.getCompletionRequests().get(1).getPromptText()).contains("Your last answer was rejected")
                .contains("explanation");
        assertThat(llm.getCompletionRequests().get(2).getPromptText()).contains("/title: must not be blank");
        assertThat(lesson.getTitle()).isEqualTo("Weil");
        assertThat(lesson.getKind()).isEqualTo(LessonKind.EXTRA);
    }

    @org.junit.jupiter.api.Test
    void anEmptyLessonIsNotWritten() {
        assertThatThrownBy(() -> generationService.createLesson(language, createAI(), LessonKind.DAILY, List.of(),
                new Collect())).isInstanceOf(NothingToLearnException.class);
        assertThat(llm.getCompletionRequests()).isEmpty();
    }

    @org.junit.jupiter.api.Test
    void finishingCountsTheLessonOnceAndDeletingTakesTheExercises() throws Exception {
        List<Word> defaults = items();
        enqueueExplanation("Weil", "text");
        enqueueExercises(WORD_ORDER, SINGLE, SINGLE, SINGLE);
        Collect collect = new Collect();
        generationService.createLesson(language, createAI(), LessonKind.DAILY, defaults, collect);
        Lesson lesson = collect.await();
        assertThat(lessonService.nextKind(language)).isEqualTo(LessonKind.EXTRA);

        lesson = lessonService.finish(lesson);
        lessonService.finish(lesson);
        assertThat(lessonService.find(lesson.getId()).isFinished()).isTrue();
        assertThat(statisticsLessons()).isEqualTo(1);

        Test test = lessonService.findTest(lesson);
        lessonService.delete(lesson, false);
        assertThat(lessonService.findToday(language)).isNull();
        assertThat(lessonService.findNewestFirst(language)).isEmpty();
        assertThat(questionService.findByTest(test)).isEmpty();
    }

    @Autowired
    private com.github.enerccio.lingollm.domain.service.StatisticsService statisticsService;

    private int statisticsLessons() throws Exception {
        return statisticsService.lastDays(language, 1).getFirst().getLessons();
    }
}
