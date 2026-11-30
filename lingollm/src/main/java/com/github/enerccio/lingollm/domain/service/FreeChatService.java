package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.domain.model.impl.FreeChatMessage;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.repository.FreeChatRepository;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;

import java.util.List;

/**
 * The chats of the learner with the model: free chats, and the chats of lessons ({@code LessonChatService} makes
 * those). A chat's system message is its {@link FreeChat#getRootPrompt() rootPrompt}, written when it is made; its
 * messages are a line (every one follows the one before) and the model speaks first.
 */
public interface FreeChatService extends LanguageBoundService<FreeChat, FreeChatRepository> {

    /**
     * @return the free chats of the profile (without the chats of lessons), newest first
     */
    List<FreeChat> findFreeNewestFirst(Language language) throws Exception;

    /**
     * Makes and saves a free chat about the topic, with the system message of {@link #writeRootPrompt}.
     *
     * @param topic what the learner wants to talk about ({@link FreeChat#getPrompt()}), null or blank to let the model
     *              choose
     */
    FreeChat createFreeChat(Language language, String topic, List<Word> defaultWords) throws Exception;

    /**
     * Writes the system message of a new free chat from the free chat prompt of the profile
     * ({@code LanguageService.getFreeChatPrompt}): the level of the learner and what they wrote about it, the topic,
     * a sample of the words they know and the items due for review (from {@code LessonItemService.pick}).
     *
     * @param topic        what the learner wants to talk about, null or blank to let the model choose
     * @param defaultWords the words of the static data of the language
     * @return the text for {@link FreeChat#setRootPrompt}
     */
    String writeRootPrompt(Language language, String topic, List<Word> defaultWords) throws Exception;

    /**
     * @return the messages of the chat, oldest first
     */
    List<FreeChatMessage> findMessages(FreeChat chat) throws Exception;

    /**
     * Has the model answer. A learner's message is saved first (and stays when the answer fails, so it can be asked
     * again with no text); with no text the model answers the conversation as it is: it begins a chat that has no
     * messages, or answers the learner's last message. The request is the system message, the fixed first message
     * {@code LanguageDefaults.CHAT_START}, then the conversation. The call returns at once; the answer is streamed to the
     * callback from another thread and saved at the end.
     *
     * @param text what the learner wrote, null or blank for none
     * @return cancels the answer
     * @throws IllegalStateException when there is nothing to answer (no text and the model had the last word)
     */
    CancellationToken reply(FreeChat chat, AI ai, String text, ChatCallback callback) throws Exception;

    interface ChatCallback {

        /** The learner's message was saved (before the model answers). */
        default void onSent(FreeChatMessage message) throws Exception {
        }

        /** A piece of the answer as the model writes it. */
        default void onChunk(String text) throws Exception {
        }

        /** The answer is complete and saved. */
        void onReply(FreeChatMessage reply) throws Exception;

        /** The model could not answer. */
        void onError(Throwable error) throws Exception;

        /** The answer was cancelled; nothing of it is saved. */
        default void onCancel() throws Exception {
        }
    }
}
