package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.FreeChatMessage;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;

import java.util.List;

/**
 * The conversation with a tutor after a lesson: a {@code FreeChat} of the lesson ({@link Lesson#getChat()}) whose system
 * message ({@code rootPrompt}) is the lesson chat prompt of the language with the lesson's title, items and mistakes,
 * written when the chat starts. The tutor speaks first; the messages are a line (every one follows the one before).
 */
public interface LessonChatService {

    /**
     * @return the messages of the chat of the lesson, oldest first; empty when it has not started
     */
    List<FreeChatMessage> findMessages(Lesson lesson) throws Exception;

    /**
     * Has the tutor answer. A learner's message is saved first (and stays when the answer fails, so it can be asked
     * again with no text); with no text the tutor answers the conversation as it is: it begins a chat that has no
     * messages (the chat is made then), or answers the learner's last message. The call returns at once; the answer is
     * streamed to the callback from another thread and saved at the end.
     *
     * @param text what the learner wrote, null or blank for none
     * @return cancels the answer
     * @throws IllegalStateException when there is nothing to answer (no text and the tutor had the last word)
     */
    CancellationToken reply(Lesson lesson, AI ai, String text, ChatCallback callback) throws Exception;

    interface ChatCallback {

        /** The learner's message was saved (before the tutor answers). */
        default void onSent(FreeChatMessage message) throws Exception {
        }

        /** A piece of the answer as the model writes it. */
        default void onChunk(String text) throws Exception {
        }

        /** The answer is complete and saved. */
        void onReply(FreeChatMessage reply) throws Exception;

        /** The tutor could not answer. */
        void onError(Throwable error) throws Exception;

        /** The answer was cancelled; nothing of it is saved. */
        default void onCancel() throws Exception {
        }
    }
}
