package com.github.enerccio.lingollm.domain.service;

import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;

/**
 * The conversation with a tutor after a lesson: a {@code FreeChat} of the lesson ({@link Lesson#getChat()}) whose system
 * message is the lesson chat prompt of the language with the lesson's title, items and mistakes. The conversation
 * itself goes through {@link FreeChatService#reply}.
 */
public interface LessonChatService {

    /**
     * @return the chat of the lesson, made (and linked to the lesson) the first time
     */
    FreeChat chatFor(Lesson lesson) throws Exception;

}
