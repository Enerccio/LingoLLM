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
        object.addProperty("translation", "Translation of " + sentence);
        return object;
    }

    private static String answer(String explanation, String... sentencesAndTargets) {
        JsonObject answer = new JsonObject();
        if (explanation != null) {
            answer.addProperty("explanation", explanation);
        }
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
        assertThat(grammarService.find(grammar.getId()).getSentences()).hasSize(5)
                .first().satisfies(s -> {
                    assertThat(s.before()).isEqualTo("Er lacht, ");
                    assertThat(s.after()).isEqualTo(" er froh ist.");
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
    }

    @Test
    void aGrammarPointWithSentencesIsReviewedByTyping() throws Exception {
        Grammar grammar = weil();
        grammar.setSentences(List.of(new GrammarSentence("Er lacht, weil er froh ist.", "weil", "He laughs...")));
        grammar.setSrsLevel(SrsLevel.APPRENTICE_3);
        grammar = grammarService.save(grammar);
        SrsReview card = new SrsReview(grammar, SrsDirection.FORWARD);

        // a typo, then right: Normal
        StudyDialog dialog = new StudyDialog(language, "Grammar", new StudySession(List.of(card), false, new Random(1)),
                () -> {
                });
        dialog.setRandom(new Random(1));
        dialog.create();
        assertThat(dialog.getSentence().target()).isEqualTo("weil");
        dialog.showAnswer();
        assertThat(dialog.isAnswerShown()).as("typed, not shown").isFalse();
        dialog.typeAnswer("wiel");
        assertThat(dialog.isAnswerShown()).isFalse();
        dialog.typeAnswer("weil");
        assertThat(dialog.isAnswerShown()).isTrue();
        assertThat(dialog.getTypedGrade()).isEqualTo(StudyGrade.NORMAL);
        dialog.next();
        assertThat(dialog.getSession().isFinished()).isTrue();
        Grammar graded = grammarService.find(grammar.getId());
        assertThat(graded.getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_4);

        // wrong twice: Fail
        StudyDialog again = new StudyDialog(language, "Grammar",
                new StudySession(List.of(new SrsReview(graded, SrsDirection.FORWARD)), false, new Random(1)), () -> {
        });
        again.create();
        again.typeAnswer("denn");
        again.typeAnswer("obwohl");
        assertThat(again.getTypedGrade()).isEqualTo(StudyGrade.FAIL);
        again.next();
        assertThat(grammarService.find(grammar.getId()).getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_3);
    }
}
