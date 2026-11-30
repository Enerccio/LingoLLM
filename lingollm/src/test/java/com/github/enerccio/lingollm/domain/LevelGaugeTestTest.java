package com.github.enerccio.lingollm.domain;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionGroup;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService.TestCallback;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.TestQuestionGroupService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestService;
import com.github.enerccio.lingollm.domain.service.dto.TestQuestionRequest;
import com.github.enerccio.llm.commons.domain.service.structured.StructuredOutputException;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@code LanguageDefinitionService.createGaugeTest}: the model writes the whole test in one request; the
 * prompts, the schemas, the answers that are asked for again, and the entities made of the answers.
 */
class LevelGaugeTestTest extends LingoLLMTestBase {

    private static final String SINGLE = "SingleChoiceHandler";
    private static final String MULTIPLE = "MultipleChoiceHandler";
    private static final String READ_SINGLE = "ReadingComprehensionWithSingleChoiceHandler";
    private static final String READ_MULTIPLE = "ReadingComprehensionWithMultipleChoicesHandler";
    private static final String WRITING = "WritingQuestionHandler";
    private static final String WORD_ORDER = "WordOrderQuestionHandler";
    private static final String KANJI = "KanjiReadingHandler";

    /** The order the service asks for. */
    private static final List<String> TYPES = new ArrayList<>();

    static {
        TYPES.addAll(List.of(READ_SINGLE, READ_MULTIPLE, READ_SINGLE, READ_MULTIPLE, READ_SINGLE, READ_MULTIPLE));
        for (int i = 0; i < 3; i++) {
            TYPES.addAll(List.of(SINGLE, MULTIPLE, WRITING, WORD_ORDER, SINGLE));
        }
    }

    /** Japanese asks for 10 questions about the reading of a kanji after the others. */
    private static List<String> japaneseTypes() {
        List<String> types = new ArrayList<>(TYPES);
        for (int i = 0; i < 10; i++) {
            types.add(KANJI);
        }
        return types;
    }

    @Autowired
    @Qualifier("germanLanguageDefinitionService")
    private LanguageDefinitionService german;

    @Autowired
    @Qualifier("japaneseLanguageDefinitionService")
    private LanguageDefinitionService japanese;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private TestService testService;

    @Autowired
    private TestQuestionService questionService;

    @Autowired
    private TestQuestionGroupService groupService;

    private static class Collect implements TestCallback {
        final CompletableFuture<Test> test = new CompletableFuture<>();
        final List<String> progress = new CopyOnWriteArrayList<>();
        /** Cancels the generation when this many questions are done. */
        volatile int cancelAfter = -1;
        final CompletableFuture<CancellationToken> token = new CompletableFuture<>();

        public void onProgress(int done, int total) throws Exception {
            progress.add(done + "/" + total);
            if (done == cancelAfter) {
                token.get(5, TimeUnit.SECONDS).cancel();
            }
        }

        public void onTest(Test t) {
            test.complete(t);
        }

        public void onError(Throwable error) {
            test.completeExceptionally(error);
        }

        public void onCancel() {
            test.cancel(false);
        }

        Test await() throws Exception {
            return test.get(10, TimeUnit.SECONDS);
        }
    }

    private Language profile(Languages template) throws Exception {
        Language language = new Language();
        language.setLanguage(template);
        language.setUserGrade(CEFR.A2);
        language.setUserGradeFineDetails("knows the hotel phrases");
        return languageService.save(language);
    }

    private static JsonObject text(String raw) {
        JsonObject text = new JsonObject();
        text.addProperty("rawString", raw);
        return text;
    }

    private static JsonArray texts(String... raws) {
        JsonArray array = new JsonArray();
        for (String raw : raws) {
            array.add(text(raw));
        }
        return array;
    }

    private static JsonObject question(String type) {
        JsonObject question = new JsonObject();
        question.addProperty("type", type);
        question.add("instructions", text("Choose"));
        switch (type) {
            case SINGLE, READ_SINGLE -> {
                question.add("choices", texts("a", "b", "c"));
                question.addProperty("correctAnswer", 1);
            }
            case MULTIPLE, READ_MULTIPLE -> {
                question.add("choices", texts("a", "b", "c"));
                JsonArray correct = new JsonArray();
                correct.add(0);
                correct.add(2);
                question.add("correctAnswers", correct);
            }
            case KANJI -> {
                question.add("sentence", text("ねこがいる"));
                question.addProperty("targetKanji", "ねこ");
                question.add("choices", texts("ねこ", "いぬ", "とり"));
                question.addProperty("correctAnswer", 0);
            }
            case WRITING -> question.add("sampleAnswer", text("Ich heisse Anna."));
            case WORD_ORDER -> question.addProperty("sentence", "Ich | heisse|Anna|");
            default -> throw new IllegalArgumentException(type);
        }
        if (type.startsWith("ReadingComprehension")) {
            question.add("text", text("Ein Text."));
        }
        return question;
    }

    private static String answer(List<JsonObject> questions) {
        JsonArray array = new JsonArray();
        questions.forEach(array::add);
        JsonObject answer = new JsonObject();
        answer.add("questions", array);
        return answer.toString();
    }

    /** How a kind of question is named in the schema the provider gets. */
    private static String constOf(String type) {
        return "\"const\":\"" + type + "\"";
    }

    private static List<JsonObject> questionsOf(List<String> types) {
        return new ArrayList<>(types.stream().map(LevelGaugeTestTest::question).toList());
    }

    /** The model's answer with the whole test, with its reasoning. */
    private void enqueueTest(List<JsonObject> questions) {
        llm.enqueue(MockLLMResponse.text(answer(questions)).withReasoning("Reasoning of the test"));
    }

    private List<TestQuestion> questionsOf(Test test) throws Exception {
        return questionService.findByTest(test);
    }

    private Test make(LanguageDefinitionService service, Language profile, Collect collect) throws Exception {
        collect.token.complete(service.createGaugeTest(profile, createAI(), collect));
        return collect.await();
    }

    @org.junit.jupiter.api.Test
    void writesTheWholeTestInOneRequest() throws Exception {
        login();
        Language profile = profile(Languages.GERMAN);
        enqueueTest(questionsOf(TYPES));

        Collect collect = new Collect();
        Test test = make(german, profile, collect);

        assertThat(llm.getCompletionRequests()).hasSize(1);
        // questions done of all, from the start
        assertThat(collect.progress).containsExactly("0/21", "21/21");
        assertThat(test.getName()).isEqualTo("Level test");
        assertThat(test.getType()).isEqualTo(com.github.enerccio.lingollm.domain.collections.TestType.GRADE);
        assertThat(test.getReasoning()).isEqualTo("Reasoning of the test");
        assertThat(test.getLanguage().getId()).isEqualTo(profile.getId());

        List<TestQuestion> questions = questionsOf(test);
        assertThat(questions).hasSize(21);
        assertThat(questions).extracting(TestQuestion::getOrdinal).containsExactlyElementsOf(java.util.stream.IntStream.range(0, 21).boxed().toList());
        assertThat(questions).extracting(q -> q.getTestQuestionFactory().replaceAll(".*\\.", ""))
                .containsExactlyElementsOf(TYPES.stream().map(t -> t.replace("Handler", "Factory")).toList());

        // all in one group
        List<TestQuestionGroup> groups = groupService.findByTest(test);
        assertThat(groups).hasSize(1);
        assertThat(questions).allSatisfy(q -> assertThat(q.getQuestionGroup().getId()).isEqualTo(groups.getFirst().getId()));

        // the data of the questions is stored
        JsonObject first = questions.getFirst().getAttributes().getAsJsonObject("$testData");
        assertThat(first.getAsJsonObject("text").get("rawString").getAsString()).isEqualTo("Ein Text.");
        JsonObject wordOrder = questions.get(9).getAttributes().getAsJsonObject("$testData");
        assertThat(wordOrder.getAsJsonArray("segments")).hasSize(3);
    }

    @org.junit.jupiter.api.Test
    void theRequestAsksForAllTheQuestionsWithTheirKindsAndLevels() throws Exception {
        login();
        Language profile = profile(Languages.GERMAN);
        enqueueTest(questionsOf(TYPES));

        make(german, profile, new Collect());

        String prompt = llm.getCompletionRequests().getFirst().getPromptText();
        assertThat(prompt).contains("German").contains("exactly 21 questions").contains("\"number\" : 1").contains("\"number\" : 21")
                .contains("\"section\" : \"reading\"").contains("- A1: Beginner.").contains("The kinds of questions:")
                .contains("- ReadingComprehensionWithSingleChoiceHandler: Pick one of the choices")
                .contains("\"text\" that comes with it").contains("Pick all the correct choices")
                .contains("\"sentence\" is one correct sentence cut into 3 to 8 parts")
                .contains("\"level\" : \"A1\"").contains("\"level\" : \"C2\"").contains("different topics and words")
                .doesNotContain("{{").doesNotContain("rejected");
        // exactly the 21 questions, each one of the kinds of the test
        String body = llm.getCompletionRequests().getFirst().getBody().toString();
        assertThat(body).contains("response_format").contains("oneOf").contains("\"minItems\":21").contains("\"maxItems\":21")
                .contains(constOf(READ_SINGLE)).contains(constOf(READ_MULTIPLE)).contains(constOf(SINGLE)).contains(constOf(MULTIPLE))
                .contains(constOf(WRITING)).contains(constOf(WORD_ORDER)).doesNotContain(constOf(KANJI));
    }

    @org.junit.jupiter.api.Test
    void anAnswerThatIsNotWhatWasAskedIsAskedAgainWithTheProblems() throws Exception {
        login();
        Language profile = profile(Languages.GERMAN);
        // the first question is of the other reading kind
        List<JsonObject> wrongKind = questionsOf(TYPES);
        wrongKind.set(0, question(READ_MULTIPLE));
        llm.enqueue(MockLLMResponse.text(answer(wrongKind)));
        enqueueTest(questionsOf(TYPES));

        Collect collect = new Collect();
        Test test = make(german, profile, collect);

        assertThat(questionsOf(test)).hasSize(21);
        assertThat(llm.getCompletionRequests()).hasSize(2);
        assertThat(llm.getCompletionRequests().get(0).getPromptText()).doesNotContain("rejected");
        assertThat(llm.getCompletionRequests().get(1).getPromptText()).contains("Your last answer was rejected")
                .contains("Question 1: should be " + READ_SINGLE + ", is " + READ_MULTIPLE).contains("\"number\" : 1");
        // the rejected answer is not counted as progress
        assertThat(collect.progress).containsExactly("0/21", "21/21");
    }

    @org.junit.jupiter.api.Test
    void anAnswerThatIsStillWrongAfterThreeAttemptsFailsTheTestAndSavesNothing() throws Exception {
        login();
        Language profile = profile(Languages.GERMAN);
        List<JsonObject> wrongKind = questionsOf(TYPES);
        wrongKind.set(0, question(READ_MULTIPLE));
        for (int i = 0; i < 3; i++) {
            llm.enqueue(MockLLMResponse.text(answer(wrongKind)));
        }

        Collect collect = new Collect();
        assertThatThrownBy(() -> make(german, profile, collect)).hasCauseInstanceOf(StructuredOutputException.class)
                .hasMessageContaining("Question 1: should be " + READ_SINGLE);

        assertThat(llm.getCompletionRequests()).hasSize(3);
        assertThat(testService.findAllForUser()).isEmpty();
    }

    @org.junit.jupiter.api.Test
    void aKindThatIsNotInTheTestIsRejectedBySchema() throws Exception {
        login();
        Language profile = profile(Languages.GERMAN);
        List<JsonObject> wrongKinds = questionsOf(TYPES);
        wrongKinds.set(0, question(KANJI));
        for (int i = 0; i < 3; i++) {
            llm.enqueue(MockLLMResponse.text(answer(wrongKinds)));
        }

        assertThatThrownBy(() -> make(german, profile, new Collect())).hasMessageContaining("/questions/0");
        assertThat(llm.getCompletionRequests().get(1).getPromptText()).contains("Your last answer was rejected");
        assertThat(testService.findAllForUser()).isEmpty();
    }

    @org.junit.jupiter.api.Test
    void aWrongNumberOfQuestionsIsRejected() throws Exception {
        login();
        Language profile = profile(Languages.GERMAN);
        for (int i = 0; i < 3; i++) {
            llm.enqueue(MockLLMResponse.text(answer(questionsOf(TYPES.subList(0, 20)))));
        }

        assertThatThrownBy(() -> make(german, profile, new Collect())).hasMessageContaining("must have at least 21 items but found 20");
        assertThat(testService.findAllForUser()).isEmpty();
    }

    @org.junit.jupiter.api.Test
    void aCorrectAnswerOutsideTheChoicesIsRejected() throws Exception {
        login();
        Language profile = profile(Languages.GERMAN);
        List<JsonObject> questions = questionsOf(TYPES);
        questions.get(6).addProperty("correctAnswer", 7);
        for (int i = 0; i < 3; i++) {
            llm.enqueue(MockLLMResponse.text(answer(questions)));
        }

        assertThatThrownBy(() -> make(german, profile, new Collect())).hasMessageContaining("Question 7").hasMessageContaining("correct choice");
        assertThat(llm.getCompletionRequests()).hasSize(3);
        assertThat(testService.findAllForUser()).isEmpty();
    }

    private static final String WITH_KANJI = "日本語を選んでください";
    private static final String KANJI_READ = """
            {"texts": [{"reading": "にほんごをえらんでください"}]}""";

    @org.junit.jupiter.api.Test
    void japaneseStillWithoutFuriganaAfterThreeAttemptsFailsTheTest() throws Exception {
        login();
        Language profile = profile(Languages.JAPANESE);
        List<JsonObject> questions = questionsOf(japaneseTypes());
        questions.get(7).add("instructions", text(WITH_KANJI));
        enqueueTest(questions);
        for (int i = 0; i < 3; i++) {
            llm.enqueue(MockLLMResponse.text("{\"texts\": [{\"reading\": \"にほんごをえらんで\"}]}"));
        }

        assertThatThrownBy(() -> make(japanese, profile, new Collect()))
                .hasMessageContaining("Text 1").hasMessageContaining("does not fit");
        // the model was told what to fix, and was asked for the furigana only
        assertThat(llm.getCompletionRequests()).hasSize(4);
        assertThat(llm.getCompletionRequests().get(2).getPromptText()).contains("Your last answer was rejected")
                .contains("does not fit the text after");
        assertThat(testService.findAllForUser()).isEmpty();
    }

    @org.junit.jupiter.api.Test
    void japaneseQuestionsArePlainAndTheFuriganaIsAPassOfItsOwnAfterThem() throws Exception {
        login();
        Language profile = profile(Languages.JAPANESE);
        List<JsonObject> questions = questionsOf(japaneseTypes());
        questions.get(7).add("instructions", text(WITH_KANJI));
        // a sentence with the target in it, the model first gets the reading wrong
        questions.get(21).add("sentence", text("今日の天気はいいです。"));
        questions.get(21).addProperty("targetKanji", "天気");
        enqueueTest(questions);
        llm.enqueue(MockLLMResponse.text("""
                {"texts": [{"reading": "にほんごをえらんでください"}, {"reading": "きょうのてんきはいいですね。"}]}"""));
        llm.enqueue(MockLLMResponse.text("""
                {"texts": [{"reading": "にほんごをえらんでください"}, {"reading": "きょうのてんきはいいです。"}]}"""));

        Collect collect = new Collect();
        Test test = make(japanese, profile, collect);

        List<TestQuestion> made = questionsOf(test);
        assertThat(made).hasSize(31);
        assertThat(made.subList(21, 31)).allSatisfy(q -> assertThat(q.getTestQuestionFactory()).endsWith("KanjiReadingFactory"));
        // the questions, the pass over their texts and the pass again
        assertThat(llm.getCompletionRequests()).hasSize(3);
        // progress counts the questions (and the start), not the passes over the texts
        assertThat(collect.progress).containsExactly("0/31", "31/31");
        // the questions ask for plain texts and for no furigana
        String first = llm.getCompletionRequests().getFirst().getPromptText();
        assertThat(first).contains("never romaji").contains("Write plain text only");
        String firstBody = llm.getCompletionRequests().getFirst().getBody().toString();
        assertThat(firstBody).doesNotContain("\"parts\"").doesNotContain("\"reading\"");
        // the pass over the texts: only the texts with kanji, the schema wants the reading, one text each
        String pass = llm.getCompletionRequests().get(1).getPromptText();
        assertThat(pass).contains("furigana").contains("1. " + WITH_KANJI).contains("2. 今日の天気はいいです。")
                .doesNotContain("\n3. ").doesNotContain("{{");
        assertThat(llm.getCompletionRequests().get(1).getBody().toString()).doesNotContain("\"readings\"").contains("\"reading\"")
                .contains("\"minItems\":2").contains("\"maxItems\":2");
        // and what went wrong is told to the model
        assertThat(llm.getCompletionRequests().get(2).getPromptText()).contains("Your last answer was rejected")
                .contains("does not fit the text after \"の天気はいいです\"");

        // the furigana is in the saved texts
        JsonObject instructions = made.get(7).getAttributes().getAsJsonObject("$testData").getAsJsonObject("instructions");
        assertThat(instructions.get("rawString").getAsString()).isEqualTo(WITH_KANJI);
        assertThat(instructions.getAsJsonArray("metadata")).hasSize(2);
        assertThat(instructions.getAsJsonArray("metadata").get(1).getAsJsonObject().get("start").getAsInt()).isEqualTo(4);
        JsonObject sentence = made.get(21).getAttributes().getAsJsonObject("$testData").getAsJsonObject("sentence");
        assertThat(sentence.getAsJsonArray("metadata").toString()).contains("\"value\":\"てんき\"").contains("\"start\":3,\"end\":5");
        // the kanji questions: levels from A1 to C2, the kanji of the matching JLPT level
        assertThat(first).contains("\"section\" : \"kanji\"").contains("JLPT level N5").contains("JLPT level N4")
                .contains("JLPT level N3").contains("JLPT level N2").contains("JLPT level N1").contains("\"level\" : \"C2\"");
        assertThat(firstBody).contains(KANJI).contains("targetKanji");
    }

    @org.junit.jupiter.api.Test
    void aKanjiQuestionNeedsItsTargetInTheSentence() throws Exception {
        login();
        Language profile = profile(Languages.JAPANESE);
        List<JsonObject> questions = questionsOf(japaneseTypes());
        questions.get(25).addProperty("targetKanji", "犬");
        for (int i = 0; i < 3; i++) {
            llm.enqueue(MockLLMResponse.text(answer(questions)));
        }

        assertThatThrownBy(() -> make(japanese, profile, new Collect()))
                .hasMessageContaining("Question 26").hasMessageContaining("not in the sentence");
        assertThat(testService.findAllForUser()).isEmpty();
    }

    @org.junit.jupiter.api.Test
    void theProfileMustBeOfTheLanguage() throws Exception {
        login();
        Language profile = profile(Languages.GERMAN);
        assertThatThrownBy(() -> japanese.createGaugeTest(profile, createAI(), new Collect()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @org.junit.jupiter.api.Test
    void aFailureOfTheProviderEndsTheTestWithoutAskingAgain() throws Exception {
        login();
        Language profile = profile(Languages.GERMAN);
        llm.enqueue(MockLLMResponse.error(500, "down"));

        Collect collect = new Collect();
        assertThatThrownBy(() -> make(german, profile, collect)).hasCauseInstanceOf(Exception.class);

        // the failure is not a wrong answer: the service does not ask again
        assertThat(testService.findAllForUser()).isEmpty();
    }

    @org.junit.jupiter.api.Test
    void cancellingWhileTheModelWritesStopsTheGeneration() throws Exception {
        login();
        Language profile = profile(Languages.GERMAN);
        java.util.concurrent.CountDownLatch gate = new java.util.concurrent.CountDownLatch(1);
        llm.enqueue(MockLLMResponse.text(answer(questionsOf(TYPES))).waitFor(gate));

        Collect collect = new Collect();
        CancellationToken token = german.createGaugeTest(profile, createAI(), collect);
        token.cancel();
        gate.countDown();
        assertThatThrownBy(collect::await).isInstanceOf(java.util.concurrent.CancellationException.class);

        assertThat(collect.progress).containsExactly("0/21");
        assertThat(testService.findAllForUser()).isEmpty();
    }

    @org.junit.jupiter.api.Test
    void anyTestCanBeAskedForWithItsOwnQuestions() throws Exception {
        login();
        Language profile = profile(Languages.GERMAN);
        TestQuestionRequest one = new TestQuestionRequest("grammar", WRITING, "about the articles");
        one.setLevel(CEFR.B2);
        TestQuestionRequest two = new TestQuestionRequest("grammar", WORD_ORDER, null);
        two.setLevel(CEFR.A1);
        llm.enqueue(MockLLMResponse.text(answer(List.of(question(WRITING), question(WORD_ORDER)))));

        Collect collect = new Collect();
        collect.token.complete(german.createTest(profile, createAI(), "Articles", List.of(one, two), collect));
        Test test = collect.await();

        assertThat(test.getName()).isEqualTo("Articles");
        assertThat(test.getType()).isEqualTo(com.github.enerccio.lingollm.domain.collections.TestType.REGULAR);
        assertThat(questionsOf(test)).hasSize(2);
        assertThat(llm.getCompletionRequests()).hasSize(1);
        assertThat(llm.getCompletionRequests().getFirst().getPromptText()).contains("exactly 2 questions").contains("about the articles")
                .contains("\"level\" : \"B2\"");
        assertThat(questionsOf(test)).extracting(q -> q.getTestQuestionFactory().replaceAll(".*\\.", ""))
                .containsExactly("WritingQuestionFactory", "WordOrderQuestionFactory");
    }
}
