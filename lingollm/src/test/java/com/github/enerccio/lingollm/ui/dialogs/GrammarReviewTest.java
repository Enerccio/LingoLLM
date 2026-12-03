package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.StudyGrade;
import com.github.enerccio.lingollm.domain.model.GrammarSentence;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.GrammarWritingService;
import com.github.enerccio.lingollm.domain.service.GrammarWritingService.GrammarCallback;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.dto.StudySession;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The model writes the explanation and marked sentences of a grammar point; a study session reviews a grammar point
 * with sentences by typing the blanked part, with one second try.
 */
class GrammarReviewTest extends LingoLLMTestBase {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private GrammarWritingService writingService;

    private Language language;
    private UI ui;

    @BeforeEach
    void profile() throws Exception {
        login();
        ui = new UI();
        UI.setCurrent(ui);
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        l.setUserGrade(CEFR.A2);
        language = languageService.save(l);
    }

    @AfterEach
    void noUi() {
        UI.setCurrent(null);
    }

    private Grammar weil() throws Exception {
        Grammar grammar = new Grammar();
        grammar.setName("weil");
        grammar.setMeaning("because");
        grammar.setLanguage(language);
        grammar.setExamples(List.of("Ich bleibe, weil es regnet."));
        return grammarService.save(grammar);
    }

    private static JsonObject sentence(String sentence, String target) {
        JsonObject object = new JsonObject();
        object.addProperty("sentence", sentence);
        object.addProperty("target", target);
        object.addProperty("hint", "");
        object.addProperty("reading", "");
        object.addProperty("cue", "conjunction");
        object.add("alternatives", new JsonArray());
        JsonArray nearMisses = new JsonArray();
        JsonObject miss = new JsonObject();
        miss.addProperty("answer", "da");
        miss.addProperty("nudge", "Try the everyday one.");
        nearMisses.add(miss);
        object.add("nearMisses", nearMisses);
        object.addProperty("translation", "**Because** of " + sentence);
        return object;
    }

    private static String answer(String explanation, String... sentencesAndTargets) {
        JsonObject answer = new JsonObject();
        if (explanation != null) {
            answer.addProperty("explanation", explanation);
        }
        answer.addProperty("clue", "Sagt den **Grund**.");
        JsonArray sentences = new JsonArray();
        for (int i = 0; i < sentencesAndTargets.length; i += 2) {
            sentences.add(sentence(sentencesAndTargets[i], sentencesAndTargets[i + 1]));
        }
        answer.add("sentences", sentences);
        return answer.toString();
    }

    private Grammar write(Grammar grammar, AI ai, boolean explanation) throws Exception {
        CompletableFuture<Grammar> written = new CompletableFuture<>();
        writingService.write(grammar, ai, explanation, new GrammarCallback() {
            @Override
            public void onWritten(Grammar g) {
                written.complete(g);
            }

            @Override
            public void onError(Throwable error) {
                written.completeExceptionally(error);
            }
        });
        return written.get(10, TimeUnit.SECONDS);
    }

    @Test
    void theModelWritesTheExplanationAndSentencesAndIsAskedAgainForABadTarget() throws Exception {
        Grammar grammar = weil();
        AI ai = createAI();
        // the third target is not in its sentence: asked again
        llm.enqueue(MockLLMResponse.text(answer("## weil", "Er lacht, weil er froh ist.", "weil",
                "Wir gehen, weil es spät ist.", "weil", "Sie schläft, weil sie müde ist.", "denn",
                "Ich esse, weil ich Hunger habe.", "weil", "Du lernst, weil du willst.", "weil")));
        llm.enqueue(MockLLMResponse.text(answer("## weil\nA subordinating conjunction.", "Er lacht, weil er froh ist.",
                "weil", "Wir gehen, weil es spät ist.", "weil", "Sie schläft, weil sie müde ist.", "weil",
                "Ich esse, weil ich Hunger habe.", "weil", "Du lernst, weil du willst.", "weil")));
        Grammar written = write(grammar, ai, true);

        assertThat(llm.getCompletionRequests()).hasSize(2);
        String prompt = llm.getCompletionRequests().get(0).getPromptText();
        assertThat(prompt).contains("grammar point \"weil\"").contains("Write \"explanation\"")
                .contains("- Ich bleibe, weil es regnet.").doesNotContain("{{");
        assertThat(llm.getCompletionRequests().get(1).getPromptText()).contains("/sentences/2/target");
        assertThat(written.getExplanation()).isEqualTo("## weil\nA subordinating conjunction.");
        assertThat(written.getClue()).isEqualTo("Sagt den **Grund**.");
        assertThat(grammarService.find(grammar.getId()).getSentences()).hasSize(5)
                .first().satisfies(s -> {
                    assertThat(s.before()).isEqualTo("Er lacht, ");
                    assertThat(s.after()).isEqualTo(" er froh ist.");
                    assertThat(s.cue()).isEqualTo("conjunction");
                    assertThat(s.nearMisses()).extracting(GrammarSentence.NearMiss::answer).containsExactly("da");
                    assertThat(s.translationPieces()).containsExactly("", "Because", " of Er lacht, weil er froh ist.");
                });

        // more sentences: no explanation, the known ones are listed, the explanation stays
        llm.enqueue(MockLLMResponse.text(answer(null, "A, weil B.", "weil", "C, weil D.", "weil", "E, weil F.",
                "weil", "G, weil H.", "weil", "I, weil J.", "weil")));
        Grammar more = write(written, ai, false);
        String morePrompt = llm.getCompletionRequests().getLast().getPromptText();
        assertThat(morePrompt).doesNotContain("Write \"explanation\"").contains("- Er lacht, weil er froh ist.");
        assertThat(more.getSentences()).hasSize(10);
        assertThat(more.getExplanation()).isEqualTo("## weil\nA subordinating conjunction.");

        // a sentence the point has already, three times: the writing fails, nothing is saved
        for (int i = 0; i < GrammarWritingService.MAX_ATTEMPTS; i++) {
            llm.enqueue(MockLLMResponse.text(answer(null, "A, weil B.", "weil", "K, weil L.", "weil",
                    "M, weil N.", "weil", "O, weil P.", "weil", "Q, weil R.", "weil")));
        }
        assertThatThrownBy(() -> write(more, ai, false)).hasMessageContaining("already");
        assertThat(grammarService.find(grammar.getId()).getSentences()).hasSize(10);
    }

    @Test
    void typedAnswersAreComparedLoosely() {
        GrammarSentence sentence = new GrammarSentence("雨が降っている。", "ている", "It is raining.");
        assertThat(sentence.matches(" ている ")).isTrue();
        assertThat(sentence.matches("ている。")).isTrue();
        assertThat(sentence.matches("てる")).isFalse();
        GrammarSentence german = new GrammarSentence("Ich bleibe, weil es regnet.", "Weil", "");
        assertThat(german.matches("weil")).isTrue();
        assertThat(german.matches("ｗｅｉｌ")).as("wide forms").isTrue();

        // grammar split in the sentence: the parts typed with a space, in order
        GrammarSentence split = new GrammarSentence("Ich bleibe zu Hause, weil ich krank bin.", "weil … bin",
                "I stay **because** I **am** ill.", "sein", "", "conjunction", List.of("da bin"), List.of());
        assertThat(split.isValid()).isTrue();
        assertThat(split.segments()).extracting(GrammarSentence.Segment::blank)
                .containsExactly(false, true, false, true, false);
        assertThat(split.matches("weil bin")).isTrue();
        assertThat(split.matches("weilbin")).isTrue();
        assertThat(split.matches("bin weil")).isFalse();
        assertThat(split.matches("da bin")).as("an alternative").isTrue();
        assertThat(new GrammarSentence("Weil ich krank bin, bleibe ich.", "bin … Weil", "").isValid()).as("out of order")
                .isFalse();

        // the reading of Japanese is accepted, a near miss is found
        GrammarSentence japanese = new GrammarSentence("地図アプリを使えばいいですよ。", "使えばいい",
                "You **should just use** a map app.", "使う", "つかえばいい", "advice, conditional", List.of(),
                List.of(new GrammarSentence.NearMiss("つかったらいい", "Try the 〜ば form.")));
        assertThat(japanese.matches("つかえばいい")).isTrue();
        assertThat(japanese.matches("使えばいい")).isTrue();
        assertThat(japanese.matches("つかったらいい")).isFalse();
        assertThat(japanese.nearMiss("つかったらいい").nudge()).isEqualTo("Try the 〜ば form.");
        assertThat(japanese.nearMiss("つかえばいい")).isNull();
    }

    @Test
    void aGrammarPointWithSentencesIsReviewedByTyping() throws Exception {
        Grammar grammar = weil();
        grammar.setSentences(List.of(new GrammarSentence("Er lacht, weil er froh ist.", "weil", "He laughs...")));
        grammar.setSrsLevel(SrsLevel.APPRENTICE_3);
        grammar.setExplanation("## weil\n\nGives a reason; the verb goes to the end.");
        grammar = grammarService.save(grammar);
        SrsReview card = new SrsReview(grammar, SrsDirection.FORWARD);

        // right at once: the learner chooses the grade (no Fail), Enter takes Normal
        StudyDialog dialog = new StudyDialog(language, "Grammar", new StudySession(List.of(card), false, new Random(1)),
                () -> {
                });
        dialog.setRandom(new Random(1));
        dialog.create();
        assertThat(dialog.getSentence().target()).isEqualTo("weil");
        dialog.showAnswer();
        assertThat(dialog.isAnswerShown()).as("typed, not shown").isFalse();
        dialog.typeAnswer("weil");
        assertThat(dialog.isAnswerShown()).isTrue();
        assertThat(dialog.getTypedGrade()).isEqualTo(StudyGrade.NORMAL);
        // the article is behind the Definition button, not in the answer
        assertThat(dialog.getDefinition()).isNotNull();
        assertThat(dialog.getDefinition().isOpened()).isFalse();
        assertThat(dialog.getDefinition().getChildren()).singleElement()
                .isInstanceOfSatisfying(com.vaadin.flow.component.markdown.Markdown.class,
                        markdown -> assertThat(markdown.getContent()).contains("Gives a reason"));
        assertThat(dialog.shownGrades()).containsExactly(StudyGrade.HARD, StudyGrade.NORMAL, StudyGrade.EASY);
        dialog.next();
        assertThat(dialog.getSession().isFinished()).isTrue();
        Grammar graded = grammarService.find(grammar.getId());
        assertThat(graded.getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_4);

        // wrong, corrected: Hard is suggested
        StudyDialog corrected = new StudyDialog(language, "Grammar",
                new StudySession(List.of(new SrsReview(graded, SrsDirection.FORWARD)), false, new Random(1)), () -> {
        });
        corrected.create();
        corrected.typeAnswer("wiel");
        assertThat(corrected.isAnswerShown()).isFalse();
        assertThat(corrected.typedMessageText()).startsWith("Wrong.");
        corrected.typeAnswer("weil");
        assertThat(corrected.getTypedGrade()).isEqualTo(StudyGrade.HARD);
        corrected.answer(StudyGrade.EASY);
        graded = grammarService.find(grammar.getId());
        assertThat(graded.getSrsLevel()).as("the grade the learner chose").isEqualTo(SrsLevel.GURU_2);

        // a different wrong answer may be typed again; the same one checked twice fails, no grade to choose
        StudyDialog again = new StudyDialog(language, "Grammar",
                new StudySession(List.of(new SrsReview(graded, SrsDirection.FORWARD)), false, new Random(1)), () -> {
        });
        again.create();
        again.typeAnswer("denn");
        again.typeAnswer("obwohl");
        assertThat(again.isAnswerShown()).isFalse();
        again.typeAnswer("obwohl");
        assertThat(again.isAnswerShown()).isTrue();
        assertThat(again.getTypedGrade()).isEqualTo(StudyGrade.FAIL);
        assertThat(again.shownGrades()).isEmpty();
        again.next();
        assertThat(grammarService.find(grammar.getId()).getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_4);
    }

    @Test
    void aNearMissIsNeitherRightNorWrongAndTheHintsCycle() throws Exception {
        Grammar grammar = weil();
        grammar.setClue("Sagt den **Grund**.");
        grammar.setSentences(List.of(new GrammarSentence("Ich bleibe zu Hause, weil ich krank bin.", "weil … bin",
                "I stay home **because** I **am** ill.", "sein", "", "conjunction", List.of(),
                List.of(new GrammarSentence.NearMiss("da bin", "Try the everyday one.")))));
        grammar.setSrsLevel(SrsLevel.APPRENTICE_3);
        grammar = grammarService.save(grammar);
        StudyDialog dialog = new StudyDialog(language, "Grammar",
                new StudySession(List.of(new SrsReview(grammar, SrsDirection.FORWARD)), false, new Random(1)), () -> {
        });
        dialog.create();

        // the translation first, then the clue, none, only the words of the blank
        assertThat(dialog.getHintLevel()).isEqualTo(StudyDialog.DEFAULT_HINT_LEVEL);
        assertThat(dialog.hintTexts()).containsExactly("I stay home because I am ill.");
        dialog.nextHint();
        assertThat(dialog.hintTexts()).containsExactly("I stay home because I am ill.", "Sagt den Grund.");
        dialog.nextHint();
        assertThat(dialog.hintTexts()).isEmpty();
        dialog.nextHint();
        assertThat(dialog.hintTexts()).containsExactly("because … am");

        dialog.typeAnswer("da bin");
        assertThat(dialog.isAnswerShown()).isFalse();
        assertThat(dialog.typedMessageText()).isEqualTo("Try the everyday one.");
        // the near miss twice is still no failure
        dialog.typeAnswer("da bin");
        assertThat(dialog.isAnswerShown()).isFalse();
        dialog.typeAnswer("weil bin");
        assertThat(dialog.getTypedGrade()).as("a near miss is no wrong try").isEqualTo(StudyGrade.NORMAL);
    }
}
