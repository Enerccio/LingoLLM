package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.model.TranslationHelp;
import com.github.enerccio.lingollm.domain.model.TranslationSentence;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.TranslationExerciseService;
import com.github.enerccio.lingollm.domain.service.TranslationExerciseService.TranslationCallback;
import com.github.enerccio.lingollm.domain.service.TranslationService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@code TranslationExerciseService}: the model writes the English sentences of an exercise (asked again when it writes
 * too few), the answers are kept as they are written, and the model grades them once all are written.
 */
class TranslationExerciseTest extends LingoLLMTestBase {

    @Autowired
    private TranslationExerciseService exerciseService;

    @Autowired
    private TranslationService translationService;

    @Autowired
    private LanguageService languageService;

    private Language language;

    private static class Collect implements TranslationCallback {
        final CompletableFuture<Translation> done = new CompletableFuture<>();

        @Override
        public void onDone(Translation translation) {
            done.complete(translation);
        }

        @Override
        public void onError(Throwable error) {
            done.completeExceptionally(error);
        }

        @Override
        public void onCancel() {
            done.cancel(false);
        }

        Translation await() throws Exception {
            return done.get(10, TimeUnit.SECONDS);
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

    private void enqueueSentences(String... pairs) {
        JsonArray sentences = new JsonArray();
        for (int i = 0; i < pairs.length; i += 2) {
            JsonObject sentence = new JsonObject();
            sentence.addProperty("sentence", pairs[i]);
            sentence.addProperty("translation", pairs[i + 1]);
            sentences.add(sentence);
        }
        JsonObject answer = new JsonObject();
        answer.add("sentences", sentences);
        llm.enqueue(MockLLMResponse.text(answer.toString()));
    }

    private void enqueueGrades(String summary, String... verdicts) {
        JsonArray items = new JsonArray();
        for (String verdict : verdicts) {
            JsonObject item = new JsonObject();
            item.addProperty("verdict", verdict);
            item.addProperty("correction", verdict.equals("CORRECT") ? "" : "Ich habe einen Hund.");
            item.addProperty("explanation", "About " + verdict);
            items.add(item);
        }
        JsonObject answer = new JsonObject();
        answer.add("verdicts", items);
        answer.addProperty("summary", summary);
        llm.enqueue(MockLLMResponse.text(answer.toString()));
    }

    private void enqueueHelp(String translation, String note) {
        JsonObject answer = new JsonObject();
        answer.addProperty("translation", translation);
        answer.addProperty("note", note);
        llm.enqueue(MockLLMResponse.text(answer.toString()));
    }

    private Translation write() throws Exception {
        enqueueSentences("I have a dog.", "Ich habe einen Hund.", "The dog is big.", "Der Hund ist groß.");
        Collect collect = new Collect();
        exerciseService.write(language, createAI(), "My pets", null, 2, collect);
        return collect.await();
    }

    @Test
    void writesTheSentencesAndAsksAgainForTooFew() throws Exception {
        enqueueSentences("I have a dog.", "Ich habe einen Hund.");
        enqueueSentences("I have a dog.", "Ich habe einen Hund.", "The dog is big.", "Der Hund ist groß.",
                "One too many.", "Eins zu viel.");
        Collect collect = new Collect();
        exerciseService.write(language, createAI(), "My pets", CEFR.B1, 2, collect);
        Translation translation = collect.await();

        assertThat(llm.getCompletionRequests()).hasSize(2);
        String prompt = llm.getCompletionRequests().get(0).getPromptText();
        assertThat(prompt).contains("from English into German").contains("CEFR level B1").contains("My pets")
                .contains("exactly 2 items").doesNotContain("{{").doesNotContain("rejected");
        assertThat(llm.getCompletionRequests().get(1).getPromptText()).contains("rejected")
                .contains("/sentences: must have exactly 2 items, not 1");

        Translation loaded = translationService.find(translation.getId());
        assertThat(loaded.getTopic()).isEqualTo("My pets");
        assertThat(loaded.getLevel()).isEqualTo(CEFR.B1);
        // the extra sentence is left out
        assertThat(loaded.getSentences()).containsExactly(TranslationSentence.of("I have a dog.", "Ich habe einen Hund."),
                TranslationSentence.of("The dog is big.", "Der Hund ist groß."));
        assertThat(loaded.getAnswered()).isZero();
        assertThat(loaded.isGraded()).isFalse();
        assertThat(translationService.findNewestFirst(language)).extracting(Translation::getId)
                .containsExactly(translation.getId());
    }

    @Test
    void theLevelOfTheProfileIsTakenAndTheCountIsChecked() throws Exception {
        assertThat(write().getLevel()).isEqualTo(CEFR.A2);
        assertThatThrownBy(() -> exerciseService.write(language, createAI(), "x", null, 0, new Collect()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> exerciseService.write(language, createAI(), "x", null,
                TranslationExerciseService.MAX_SENTENCES + 1, new Collect()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void answersAreKeptThenGraded() throws Exception {
        Translation translation = write();
        translation = translationService.saveAnswers(translation, Arrays.asList("Ich habe ein Hund.", " "));
        assertThat(translationService.find(translation.getId()).getAnswered()).isEqualTo(1);
        Translation half = translation;
        assertThatThrownBy(() -> exerciseService.grade(half, createAI(), new Collect()))
                .isInstanceOf(IllegalStateException.class);

        translation = translationService.saveAnswers(translation, List.of("Ich habe ein Hund.", "Der Hund ist groß."));
        llm.reset();
        enqueueGrades("Good work, watch the accusative.", "PARTIAL", "CORRECT");
        Collect collect = new Collect();
        exerciseService.grade(translation, createAI(), collect);
        Translation graded = collect.await();

        String prompt = llm.getCompletionRequests().get(0).getPromptText();
        assertThat(prompt).contains("1. English: I have a dog.").contains("A good translation: Ich habe einen Hund.")
                .contains("The learner's translation: Ich habe ein Hund.").contains("exactly 2 verdicts")
                .doesNotContain("{{");
        Translation loaded = translationService.find(graded.getId());
        assertThat(loaded.isGraded()).isTrue();
        assertThat(loaded.getSummary()).isEqualTo("Good work, watch the accusative.");
        assertThat(loaded.getScore()).isEqualTo(3);
        assertThat(loaded.getMaxScore()).isEqualTo(4);
        TranslationSentence first = loaded.getSentences().getFirst();
        assertThat(first.verdict()).isEqualTo(TestVerdict.PARTIAL);
        assertThat(first.correction()).isEqualTo("Ich habe einen Hund.");
        assertThat(first.explanation()).isEqualTo("About PARTIAL");
        // a correct translation needs no correction
        assertThat(loaded.getSentences().get(1).correction()).isNull();

        // changing an answer drops its grading and the summary
        Translation changed = translationService.saveAnswers(loaded, List.of("Ich habe einen Hund.",
                "Der Hund ist groß."));
        assertThat(changed.isGraded()).isFalse();
        assertThat(changed.getSummary()).isNull();
        assertThat(changed.getSentences().get(1).verdict()).isEqualTo(TestVerdict.CORRECT);
    }

    @Test
    void helpIsKeptWithTheSentenceAndTheGradingKnowsIt() throws Exception {
        Translation translation = write();
        enqueueHelp("einen Hund", "Accusative, masculine.");
        Collect help = new Collect();
        exerciseService.help(translation, 0, "  a  dog ", createAI(), help);
        help.await();

        String prompt = llm.getCompletionRequests().getLast().getPromptText();
        assertThat(prompt).contains("The sentence: I have a dog.").contains("Ich habe einen Hund.")
                .contains("asks about: a dog").doesNotContain("{{");
        TranslationSentence sentence = translationService.find(translation.getId()).getSentences().getFirst();
        assertThat(sentence.helps()).containsExactly(new TranslationHelp("a dog", "einen Hund",
                "Accusative, masculine."));
        assertThat(translationService.find(translation.getId()).getSentences().get(1).isHelped()).isFalse();

        // the same part again replaces the help, another part adds one
        enqueueHelp("ein Hund", "Nominative.");
        Collect again = new Collect();
        exerciseService.help(translation, 0, "A DOG", createAI(), again);
        again.await();
        enqueueHelp("habe", "From haben.");
        Collect other = new Collect();
        exerciseService.help(translation, 0, "have", createAI(), other);
        other.await();
        assertThat(translationService.find(translation.getId()).getSentences().getFirst().helps())
                .extracting(TranslationHelp::part, TranslationHelp::translation)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("A DOG", "ein Hund"),
                        org.assertj.core.groups.Tuple.tuple("have", "habe"));

        // an answer written later keeps the help
        Translation answered = translationService.saveAnswers(translation, List.of("Ich habe einen Hund.",
                "Der Hund ist groß."));
        assertThat(answered.getSentences().getFirst().helps()).hasSize(2);

        llm.reset();
        enqueueGrades("Fine.", "CORRECT", "CORRECT");
        Collect graded = new Collect();
        exerciseService.grade(answered, createAI(), graded);
        Translation result = graded.await();
        String gradePrompt = llm.getCompletionRequests().get(0).getPromptText();
        assertThat(gradePrompt).contains("asked the model, who told them:").contains("\"A DOG\" is \"ein Hund\"")
                .contains("\"have\" is \"habe\"").doesNotContain("{{");
        // only the sentence with help lists it
        assertThat(gradePrompt.split("asked the model, who told them:", -1)).hasSize(2);
        assertThat(translationService.find(result.getId()).getSentences().getFirst().helps()).hasSize(2);

        // a graded exercise gives no help
        Translation done = translationService.find(result.getId());
        assertThatThrownBy(() -> exerciseService.help(done, 0, "dog", createAI(), new Collect()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void japaneseReadingsAreKeptForTheScreenAndLeftOutOfWhatTheModelIsShown() throws Exception {
        Language l = new Language();
        l.setLanguage(Languages.JAPANESE);
        l.setUserGrade(CEFR.A2);
        language = languageService.save(l);
        enqueueSentences("I have a cat.", "私は猫（ねこ）を飼（か）っています。");
        Collect write = new Collect();
        exerciseService.write(language, createAI(), "Pets", null, 1, write);
        Translation translation = write.await();
        assertThat(llm.getCompletionRequests().get(0).getPromptText()).contains("in brackets");
        // the readings are stored, they are drawn as furigana
        assertThat(translationService.find(translation.getId()).getSentences().getFirst().sample())
                .isEqualTo("私は猫（ねこ）を飼（か）っています。");

        enqueueHelp("猫（ねこ）", "ねこ is a cat.");
        Collect help = new Collect();
        exerciseService.help(translation, 0, "cat", createAI(), help);
        help.await();
        // the model reads the good translation without them
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).contains("which the learner has not seen: 私は猫を飼っています。")
                .doesNotContain("猫（ねこ）を飼");

        translation = translationService.saveAnswers(translation, List.of("私は猫を飼っています。"));
        llm.reset();
        enqueueGrades("Fine.", "CORRECT");
        Collect graded = new Collect();
        exerciseService.grade(translation, createAI(), graded);
        graded.await();
        String prompt = llm.getCompletionRequests().get(0).getPromptText();
        assertThat(prompt).contains("A good translation: 私は猫を飼っています。").contains("\"cat\" is \"猫\"")
                .doesNotContain("猫（ねこ）を").doesNotContain("（か）");
    }

    @Test
    void helpNeedsASentenceAndAPart() throws Exception {
        Translation translation = write();
        assertThatThrownBy(() -> exerciseService.help(translation, 2, "dog", createAI(), new Collect()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> exerciseService.help(translation, 0, "  ", createAI(), new Collect()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> exerciseService.help(translation, 0,
                "x".repeat(TranslationExerciseService.MAX_HELP_PART + 1), createAI(), new Collect()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deletingTheProfileDeletesTheExercises() throws Exception {
        Translation translation = write();
        languageService.delete(language, false);
        assertThat(translationService.find(translation.getId()).isDeleted()).isTrue();
    }
}
