package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.model.LessonItemOutcome;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.domain.model.impl.FreeChatMessage;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.service.FreeChatMessageService;
import com.github.enerccio.lingollm.domain.service.FreeChatService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonChatService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.ui.lang.LanguageDefaults;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.service.InferenceService.ChunkType;
import com.github.enerccio.llm.commons.domain.service.InferenceService.InferenceAsyncCallback;
import com.github.enerccio.llm.commons.domain.service.InferenceService.InferenceAsyncController;
import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.github.enerccio.llm.commons.domain.service.TemplateService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.context.request.RequestAttributes;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class LessonChatServiceImpl implements LessonChatService {

    private static final Logger log = LoggerFactory.getLogger(LessonChatServiceImpl.class);

    @Autowired
    private LessonService lessonService;

    @Autowired
    private FreeChatService freeChatService;

    @Autowired
    private FreeChatMessageService messageService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private TemplateService templateService;

    @Autowired
    private InferenceServices inferenceServices;

    @Override
    @NoTx
    public List<FreeChatMessage> findMessages(Lesson lesson) throws Exception {
        FreeChat chat = chatOf(lesson);
        return chat == null ? List.of() : messageService.findByChat(chat);
    }

    /** The chat of the lesson, loaded; null when it has none. */
    private FreeChat chatOf(Lesson lesson) throws Exception {
        Lesson loaded = lesson == null || lesson.getId() == null ? null : lessonService.find(lesson.getId());
        return loaded == null || loaded.getChat() == null ? null : freeChatService.find(loaded.getChat().getId());
    }

    @Override
    @NoTx
    public CancellationToken reply(Lesson lesson, AI ai, String text, ChatCallback callback) throws Exception {
        if (lesson == null || lesson.getId() == null || ai == null || callback == null) {
            throw new IllegalArgumentException("A lesson, an AI and a callback are required");
        }
        Lesson loaded = lessonService.find(lesson.getId());
        if (loaded == null) {
            throw new IllegalArgumentException("No such lesson");
        }
        FreeChat chat = chatOf(loaded);
        if (chat == null) {
            chat = startChat(loaded);
        }
        List<FreeChatMessage> messages = new ArrayList<>(messageService.findByChat(chat));
        if (StringUtils.isNotBlank(text)) {
            FreeChatMessage sent = message(chat, messages, LLMRole.USER, text.strip());
            messages.add(sent);
            callback.onSent(sent);
        } else if (!messages.isEmpty() && messages.getLast().getRole() == LLMRole.ASSISTANT) {
            throw new IllegalStateException("The tutor had the last word");
        }

        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, chat.getRootPrompt()));
        payload.add(LLMChatMessage.of(LLMRole.USER, LanguageDefaults.LESSON_CHAT_START));
        for (FreeChatMessage message : messages) {
            payload.add(LLMChatMessage.of(message.getRole(), StringUtils.defaultString(message.getContents())));
        }
        FreeChat answered = chat;
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        StringBuilder answer = new StringBuilder();
        return inferenceServices.forAI(ai).stream(payload, new InferenceAsyncCallback() {
            @Override
            public void onChunk(InferenceAsyncController controller, ChunkType chunkType, String chunk) throws Exception {
                if (chunkType == ChunkType.RESPONSE) {
                    answer.append(chunk);
                    callback.onChunk(chunk);
                }
                // the stream is pulled: the next chunk (or the completion) comes when asked for
                controller.continueInference();
            }

            @Override
            public void onCompletion() throws Exception {
                try (InRequestScope _ = new InRequestScope(attributes)) {
                    String reply = answer.toString().strip();
                    if (reply.isEmpty()) {
                        callback.onError(new IllegalStateException("The model answered nothing"));
                        return;
                    }
                    callback.onReply(message(answered, messages, LLMRole.ASSISTANT, reply));
                } catch (Exception e) {
                    log.warn("The answer of the tutor could not be saved", e);
                    callback.onError(e);
                }
            }

            @Override
            public void onCancel() throws Exception {
                callback.onCancel();
            }

            @Override
            public void onError(Throwable exception) throws Exception {
                log.warn("The tutor could not answer: {}", exception.getMessage());
                callback.onError(exception);
            }

            @Override
            public boolean isDead() {
                return false;
            }
        });
    }

    /** Makes the chat of the lesson with the system message written from the lesson. */
    private FreeChat startChat(Lesson lesson) throws Exception {
        Language profile = languageService.find(lesson.getLanguage());
        String template = languageService.getLessonChatPrompt(profile);
        if (StringUtils.isBlank(template)) {
            throw new IllegalStateException("There is no prompt for the lesson chats of " + profile.getLanguage());
        }
        CEFR level = profile.getUserGrade() == null ? CEFR.A1 : profile.getUserGrade();
        List<LessonItemRef> items = lesson.getItems();
        List<LessonItemOutcome> outcomes = lesson.getOutcomes();
        List<String> mistakes = new ArrayList<>();
        for (int i = 0; i < items.size() && i < outcomes.size(); i++) {
            if (outcomes.get(i) != null && !outcomes.get(i).correct()) {
                mistakes.add(items.get(i).describe());
            }
        }
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("language", StringUtils.capitalize(profile.getLanguage().name().toLowerCase()));
        variables.put("level", level.name());
        variables.put("levelDescription", level.getDescription());
        variables.put("lessonTitle", StringUtils.defaultString(lesson.getTitle()));
        variables.put("lessonItems", items.stream().map(LessonItemRef::describe).toList());
        variables.put("mistakes", mistakes);

        FreeChat chat = new FreeChat();
        chat.setLanguage(profile);
        chat.setRootPrompt(templateService.processTemplate(template, "lessonChatPrompt", new PromptData(variables)));
        chat = freeChatService.save(chat);
        lesson.setChat(chat);
        lessonService.save(lesson);
        return chat;
    }

    /** Saves a message after the last one of the chat. */
    private FreeChatMessage message(FreeChat chat, List<FreeChatMessage> before, LLMRole role, String contents)
            throws Exception {
        FreeChatMessage message = new FreeChatMessage();
        message.setLanguage(chat.getLanguage());
        message.setParentChat(chat);
        message.setParent(before.isEmpty() ? null : before.getLast());
        message.setRole(role);
        message.setContents(contents);
        return messageService.save(message);
    }
}
