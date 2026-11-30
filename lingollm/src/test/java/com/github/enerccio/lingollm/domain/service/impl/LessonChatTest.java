package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.LessonItemOutcome;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.impl.FreeChatMessage;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.domain.service.FreeChatService;
import com.github.enerccio.lingollm.domain.service.FreeChatService.ChatCallback;
import com.github.enerccio.lingollm.domain.service.LessonChatService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.test.llm.MockLLMRequest;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The tutor of a lesson begins the chat, answers the learner with the whole conversation, and everything is saved. */
class LessonChatTest extends LingoLLMTestBase {

    @Autowired
    private LessonChatService lessonChatService;

    @Autowired
    private FreeChatService chatService;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private StatisticsService statisticsService;

    private Lesson lesson;
    private AI ai;

    @BeforeEach
    void lesson() throws Exception {
        login();
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        l.setUserGrade(CEFR.A2);
        Language language = languageService.save(l);
        ai = createAI();
        Lesson lesson = new Lesson();
        lesson.setLanguage(language);
        lesson.setDay(statisticsService.today());
        lesson.setKind(LessonKind.DAILY);
        lesson.setTitle("Weil");
        lesson.setExplanation("text");
        lesson.setItems(List.of(
                new LessonItemRef(LessonItemRef.Type.GRAMMAR, LessonItemRef.Role.NEW, null, "weil", "", "because"),
                new LessonItemRef(LessonItemRef.Type.WORD, LessonItemRef.Role.REVIEW, null, "Katze", "", "cat")));
        lesson.setQuestionItems(List.of());
        lesson.setOutcomes(List.of(new LessonItemOutcome(true, SrsLevel.NONE, SrsLevel.APPRENTICE_1),
                new LessonItemOutcome(false, SrsLevel.APPRENTICE_2, SrsLevel.APPRENTICE_1)));
        lesson.setFinished(true);
        this.lesson = lessonService.save(lesson);
    }

    private FreeChatMessage reply(String text, List<String> chunks) throws Exception {
        CompletableFuture<FreeChatMessage> reply = new CompletableFuture<>();
        chatService.reply(lessonChatService.chatFor(lesson), ai, text, new ChatCallback() {
            @Override
            public void onChunk(String chunk) {
                chunks.add(chunk);
            }

            @Override
            public void onReply(FreeChatMessage message) {
                reply.complete(message);
            }

            @Override
            public void onError(Throwable error) {
                reply.completeExceptionally(error);
            }
        });
        return reply.get(10, TimeUnit.SECONDS);
    }

    @Test
    void theTutorBeginsAndAnswersWithTheWholeConversation() throws Exception {
        assertThat(chatService.findMessages(lessonChatService.chatFor(lesson))).isEmpty();

        llm.enqueue(MockLLMResponse.chunks("Hallo! ", "Warum lernst du Deutsch?"));
        List<String> chunks = new CopyOnWriteArrayList<>();
        FreeChatMessage first = reply(null, chunks);
        assertThat(first.getRole()).isEqualTo(LLMRole.ASSISTANT);
        assertThat(first.getContents()).isEqualTo("Hallo! Warum lernst du Deutsch?");
        assertThat(chunks).containsExactly("Hallo! ", "Warum lernst du Deutsch?");
        MockLLMRequest request = llm.getCompletionRequests().getLast();
        List<MockLLMRequest.Message> sent = request.getMessages();
        assertThat(sent).extracting(MockLLMRequest.Message::role).containsExactly("system", "user");
        assertThat(sent.getFirst().content()).contains("German tutor").contains("CEFR level A2")
                .contains("the lesson \"Weil\"").contains("weil").contains("Katze")
                .contains("they got these wrong").doesNotContain("{{");
        assertThat(sent.getFirst().content().substring(sent.getFirst().content().indexOf("got these wrong")))
                .contains("Katze").doesNotContain("because");

        llm.enqueue(MockLLMResponse.text("Correction: Ich lerne Deutsch, weil ich in Berlin wohne.\n\nSchön!"));
        FreeChatMessage second = reply("  Ich lerne Deutsch, weil ich wohne in Berlin. ", new CopyOnWriteArrayList<>());
        sent = llm.getCompletionRequests().getLast().getMessages();
        assertThat(sent).extracting(MockLLMRequest.Message::role)
                .containsExactly("system", "user", "assistant", "user");
        assertThat(sent.get(2).content()).isEqualTo("Hallo! Warum lernst du Deutsch?");
        assertThat(sent.getLast().content()).isEqualTo("Ich lerne Deutsch, weil ich wohne in Berlin.");

        List<FreeChatMessage> messages = chatService.findMessages(lessonChatService.chatFor(lesson));
        assertThat(messages).extracting(FreeChatMessage::getRole)
                .containsExactly(LLMRole.ASSISTANT, LLMRole.USER, LLMRole.ASSISTANT);
        assertThat(messages.get(1).getParent().getId()).isEqualTo(messages.getFirst().getId());
        assertThat(messages.getLast().getId()).isEqualTo(second.getId());
        assertThat(messages.getFirst().getParent()).isNull();

        // the tutor had the last word: nothing to answer
        assertThatThrownBy(() -> chatService.reply(lessonChatService.chatFor(lesson), ai, " ", new ChatCallback() {
            @Override
            public void onReply(FreeChatMessage reply) {
            }

            @Override
            public void onError(Throwable error) {
            }
        })).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void theChatOfALessonIsMadeOnceAndIsNoFreeChat() throws Exception {
        FreeChat chat = lessonChatService.chatFor(lesson);
        assertThat(lessonChatService.chatFor(lesson).getId()).isEqualTo(chat.getId());
        assertThat(lessonService.find(lesson.getId()).getChat().getId()).isEqualTo(chat.getId());
        assertThat(chat.getPrompt()).isEqualTo("Weil");
        assertThat(chatService.findFreeNewestFirst(lesson.getLanguage())).isEmpty();

        FreeChat free = chatService.createFreeChat(lesson.getLanguage(), " cats ", List.of());
        assertThat(free.getPrompt()).isEqualTo("cats");
        assertThat(free.getRootPrompt()).contains("The learner wants to talk about: cats");
        assertThat(chatService.findFreeNewestFirst(lesson.getLanguage())).extracting(FreeChat::getId)
                .containsExactly(free.getId());

        // deleting the lesson deletes its chat
        lessonService.delete(lessonService.find(lesson.getId()), false);
        FreeChat deleted = chatService.find(chat.getId());
        assertThat(deleted == null || deleted.isDeleted()).isTrue();
    }

    @Test
    void aFailedAnswerKeepsTheLearnersMessageToAskAgain() throws Exception {
        llm.enqueue(MockLLMResponse.text("Hallo!"));
        reply(null, new CopyOnWriteArrayList<>());
        llm.enqueue(MockLLMResponse.error(400, "too long"));
        assertThatThrownBy(() -> reply("Hallo", new CopyOnWriteArrayList<>())).isInstanceOf(ExecutionException.class)
                .hasMessageContaining("too long");
        assertThat(chatService.findMessages(lessonChatService.chatFor(lesson))).extracting(FreeChatMessage::getRole)
                .containsExactly(LLMRole.ASSISTANT, LLMRole.USER);

        // asked again with no text: the learner's message is answered
        llm.enqueue(MockLLMResponse.text("Wie geht's?"));
        reply(null, new CopyOnWriteArrayList<>());
        assertThat(llm.getCompletionRequests().getLast().getLastMessage().content()).isEqualTo("Hallo");
        assertThat(chatService.findMessages(lessonChatService.chatFor(lesson))).extracting(FreeChatMessage::getContents)
                .containsExactly("Hallo!", "Hallo", "Wie geht's?");
    }
}
