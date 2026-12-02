package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.StudyGrade;
import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService.TestCallback;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonGenerationService.NothingToLearnException;
import com.github.enerccio.lingollm.domain.service.PracticeTestService;
import com.github.enerccio.lingollm.domain.service.ReviewRecordService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@code PracticeTestService}: the test of the tab Tests asks about what the learner has practised, recent mistakes
 * first, and is written by the model as a REGULAR test.
 */
class PracticeTestTest extends LingoLLMTestBase {

    @Autowired
    private PracticeTestService practiceTestService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private WordService wordService;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private ReviewRecordService reviewRecordService;

    @Autowired
    private TestQuestionService questionService;

    private Language language;

    @BeforeEach
    void profile() throws Exception {
        login();
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        l.setUserGrade(CEFR.A2);
        language = languageService.save(l);
    }

    private Word word(String name, String meaning, SrsLevel level) throws Exception {
        Word word = new Word();
        word.setLanguage(language);
        word.setName(name);
        word.setMeanings(List.of(meaning));
        word.setSrsLevel(level);
        return wordService.save(word);
    }

    private Grammar grammar(String name, SrsLevel level) throws Exception {
        Grammar point = new Grammar();
        point.setLanguage(language);
        point.setName(name);
        point.setMeaning("a grammar point");
        point.setSrsLevel(level);
        return grammarService.save(point);
    }

    @org.junit.jupiter.api.Test
    void nothingPractisedMeansNoTest() throws Exception {
        word("Haus", "house", SrsLevel.NONE);
        assertThat(practiceTestService.pick(language)).isEmpty();
        assertThatThrownBy(() -> practiceTestService.create(language, createAI(), "Test", new TestCallback() {
            @Override
            public void onTest(Test test) {
            }

            @Override
            public void onError(Throwable error) {
            }
        })).isInstanceOf(NothingToLearnException.class);
        assertThat(llm.getCompletionRequests()).isEmpty();
    }

    @org.junit.jupiter.api.Test
    void picksMistakesFirstThenPractisedItemsOfEveryKind() throws Exception {
        word("Haus", "house", SrsLevel.NONE);
        List<Word> words = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            words.add(word("Wort" + i, "word " + i, SrsLevel.APPRENTICE_2));
        }
        Word reverse = words.get(3);
        reverse.setSrsLevel(SrsDirection.REVERSE, SrsLevel.APPRENTICE_1);
        wordService.save(reverse);
        grammar("weil + Nebensatz", SrsLevel.GURU_1);
        grammar("Perfekt", SrsLevel.NONE);
        Word mistake = words.get(7);
        reviewRecordService.record(language, mistake, null, SrsDirection.FORWARD, StudyGrade.FAIL,
                SrsLevel.APPRENTICE_3, SrsLevel.APPRENTICE_2, ReviewSource.STUDY);
        // a right answer is no mistake
        reviewRecordService.record(language, words.get(8), null, SrsDirection.FORWARD, StudyGrade.NORMAL,
                SrsLevel.APPRENTICE_1, SrsLevel.APPRENTICE_2, ReviewSource.STUDY);

        List<SrsReview> picked = practiceTestService.pick(language);

        assertThat(picked).hasSize(PracticeTestService.QUESTIONS);
        assertThat(picked.getFirst().item().getId()).isEqualTo(mistake.getId());
        assertThat(picked.getFirst().direction()).isEqualTo(SrsDirection.FORWARD);
        // the practised grammar point comes in the first round, the one not learned never
        assertThat(picked).extracting(review -> LessonItemRef.of(review.item(), LessonItemRef.Role.REVIEW).name())
                .contains("weil + Nebensatz")
                .doesNotContain("Perfekt", "Haus");
        assertThat(picked).allMatch(review -> review.level() != SrsLevel.NONE);
        assertThat(picked).extracting(review -> review.item().getId() + ":" + review.direction())
                .doesNotHaveDuplicates();
    }

    @org.junit.jupiter.api.Test
    void lowerLevelsTendToComeFirst() {
        Word weak = new Word();
        weak.setSrsLevel(SrsLevel.APPRENTICE_1);
        Word strong = new Word();
        strong.setSrsLevel(SrsLevel.BURNED);
        Random random = new Random(1);
        int weakFirst = 0;
        for (int i = 0; i < 1000; i++) {
            List<SrsReview> order = PracticeTestServiceImpl.weightedOrder(
                    List.of(new SrsReview(strong, SrsDirection.FORWARD), new SrsReview(weak, SrsDirection.FORWARD)),
                    random);
            if (order.getFirst().item() == weak) {
                weakFirst++;
            }
        }
        // weights 1/2 against 1/10: the weak one first about 5 times in 6
        assertThat(weakFirst).isBetween(760, 900);
    }

    @org.junit.jupiter.api.Test
    void theModelWritesARegularTestOfThePractisedItems() throws Exception {
        word("Hund", "dog", SrsLevel.GURU_2);
        JsonObject question = new JsonObject();
        question.addProperty("type", "SingleChoiceHandler");
        question.add("instructions", text("Was ist ein Hund?"));
        JsonArray choices = new JsonArray();
        choices.add(text("ein Tier"));
        choices.add(text("ein Haus"));
        question.add("choices", choices);
        question.addProperty("correctAnswer", 0);
        JsonArray questions = new JsonArray();
        questions.add(question);
        JsonObject answer = new JsonObject();
        answer.add("questions", questions);
        llm.enqueue(MockLLMResponse.text(answer.toString()));

        CompletableFuture<Test> written = new CompletableFuture<>();
        practiceTestService.create(language, createAI(), "Test of today", new TestCallback() {
            @Override
            public void onTest(Test test) {
                written.complete(test);
            }

            @Override
            public void onError(Throwable error) {
                written.completeExceptionally(error);
            }
        });
        Test test = written.get(10, TimeUnit.SECONDS);

        assertThat(test.getType()).isEqualTo(TestType.REGULAR);
        assertThat(test.getName()).isEqualTo("Test of today");
        assertThat(questionService.findByTest(test)).hasSize(1);
        assertThat(llm.getCompletionRequests()).hasSize(1);
        assertThat(llm.getCompletionRequests().getFirst().getPromptText())
                .contains("checks what the learner has practised so far; their level is A2")
                .contains("Reviews the word Hund: dog")
                .contains("these words the learner knows: Hund")
                .contains("\"section\" : \"practice\"");
    }

    private static JsonObject text(String raw) {
        JsonObject text = new JsonObject();
        text.addProperty("rawString", raw);
        return text;
    }
}
