package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.model.ImageAttachment;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.domain.model.impl.FreeChatMessage;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.repository.FreeChatRepository;
import com.github.enerccio.lingollm.domain.service.FreeChatMessageService;
import com.github.enerccio.lingollm.domain.service.FreeChatService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonItemService;
import com.github.enerccio.lingollm.domain.service.dto.LessonItemRequest;
import com.github.enerccio.lingollm.domain.service.dto.LessonItems;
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
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMAttachment;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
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

public class FreeChatServiceImpl extends LanguageBoundServiceImpl<FreeChat, FreeChatRepository> implements FreeChatService {

    private static final Logger log = LoggerFactory.getLogger(FreeChatServiceImpl.class);

    /** How many due items and known words the partner of a free chat gets. */
    static final LessonItemRequest FREE_CHAT_ITEMS = new LessonItemRequest(0, 0, 10, 30);

    @Autowired
    private FreeChatMessageService messageService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private LessonItemService lessonItemService;

    @Autowired
    private TemplateService templateService;

    @Autowired
    private InferenceServices inferenceServices;

    @Autowired
    private ResourceService resourceService;

    /** Added to a learner's message with images for a model that takes none. */
    static final String IMAGES_NOT_SEEN = "[The learner attached %d image(s) here, which you can't see.]";

    @Override
    @CommonTxReadOnly
    public List<FreeChat> findFreeNewestFirst(Language language) throws Exception {
        if (language == null || language.getId() == null) {
            return List.of();
        }
        return getRepository().findFreeNewestFirst(currentUser, language);
    }

    @Override
    @CommonTx
    public FreeChat createFreeChat(Language language, String topic, List<Word> defaultWords) throws Exception {
        FreeChat chat = new FreeChat();
        chat.setLanguage(languageService.find(language));
        chat.setPrompt(StringUtils.trimToNull(topic));
        chat.setRootPrompt(writeRootPrompt(language, topic, defaultWords));
        return save(chat);
    }

    @Override
    @CommonTxReadOnly
    public List<FreeChatMessage> findMessages(FreeChat chat) throws Exception {
        FreeChat loaded = chat == null || chat.getId() == null ? null : find(chat.getId());
        return loaded == null ? List.of() : messageService.findByChat(loaded);
    }

    @Override
    @CommonTx
    public FreeChat rename(FreeChat chat, String title) throws Exception {
        FreeChat loaded = chat == null || chat.getId() == null ? null : find(chat.getId());
        if (loaded == null) {
            throw new IllegalArgumentException("No such chat");
        }
        loaded.setTitle(StringUtils.trimToNull(title));
        return save(loaded);
    }

    @Override
    @NoTx
    public CancellationToken reply(FreeChat chat, AI ai, String text, List<ImageAttachment> images,
                                   ChatCallback callback) throws Exception {
        if (chat == null || chat.getId() == null || ai == null || callback == null) {
            throw new IllegalArgumentException("A chat, an AI and a callback are required");
        }
        FreeChat loaded = find(chat.getId());
        if (loaded == null) {
            throw new IllegalArgumentException("No such chat");
        }
        List<FreeChatMessage> messages = new ArrayList<>(messageService.findByChat(loaded));
        List<ImageAttachment> attached = images == null ? List.of() : images;
        if (StringUtils.isNotBlank(text) || !attached.isEmpty()) {
            FreeChatMessage sent = message(loaded, messages, LLMRole.USER, StringUtils.strip(text), attached);
            messages.add(sent);
            callback.onSent(sent);
        } else if (!messages.isEmpty() && messages.getLast().getRole() == LLMRole.ASSISTANT) {
            throw new IllegalStateException("The model had the last word");
        }

        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, StringUtils.defaultString(loaded.getRootPrompt())));
        payload.add(LLMChatMessage.of(LLMRole.USER, LanguageDefaults.CHAT_START));
        for (FreeChatMessage message : messages) {
            payload.add(payloadOf(message, ai));
        }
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
                    callback.onReply(message(loaded, messages, LLMRole.ASSISTANT, reply, List.of()));
                } catch (Exception e) {
                    log.warn("The answer of the model could not be saved", e);
                    callback.onError(e);
                }
            }

            @Override
            public void onCancel() throws Exception {
                callback.onCancel();
            }

            @Override
            public void onError(Throwable exception) throws Exception {
                log.warn("The model could not answer in a chat: {}", exception.getMessage());
                callback.onError(exception);
            }

            @Override
            public boolean isDead() {
                return false;
            }
        });
    }

    /** Saves a message after the last one of the chat; its images are linked to it. */
    private FreeChatMessage message(FreeChat chat, List<FreeChatMessage> before, LLMRole role, String contents,
                                    List<ImageAttachment> images) throws Exception {
        FreeChatMessage message = new FreeChatMessage();
        message.setLanguage(chat.getLanguage());
        message.setParentChat(chat);
        message.setParent(before.isEmpty() ? null : before.getLast());
        message.setRole(role);
        message.setContents(StringUtils.defaultString(contents));
        message.setAttachments(images);
        FreeChatMessage saved = messageService.save(message);
        for (ImageAttachment image : images) {
            Resource resource = resourceService.findImage(image.resource());
            if (resource != null) {
                resourceService.link(resource, FreeChatMessage.class, saved.getId());
            }
        }
        return saved;
    }

    /**
     * A message of the conversation for the request: its images as attachments for a multimodal model, a note about
     * them for one that takes no images.
     */
    private LLMChatMessage payloadOf(FreeChatMessage message, AI ai) throws Exception {
        LLMChatMessage payload = LLMChatMessage.of(message.getRole(), StringUtils.defaultString(message.getContents()));
        List<Resource> images = new ArrayList<>();
        for (ImageAttachment image : message.getAttachments()) {
            Resource resource = resourceService.findImage(image.resource());
            if (resource != null) {
                images.add(resource);
            }
        }
        if (images.isEmpty()) {
            return payload;
        }
        if (!ai.isMultimodal()) {
            String note = String.format(IMAGES_NOT_SEEN, images.size());
            payload.setContent(payload.getContent().isEmpty() ? note : payload.getContent() + "\n\n" + note);
            return payload;
        }
        for (Resource resource : images) {
            payload.addAttachment(LLMAttachment.of(LLMAttachment.Kind.IMAGE, resource.getMimeType(),
                    resource.getOriginalName(), resourceService.getResourceData(resource)));
        }
        return payload;
    }

    @Override
    @CommonTxReadOnly
    public String writeRootPrompt(Language language, String topic, List<Word> defaultWords) throws Exception {
        Language profile = language == null ? null : languageService.find(language);
        if (profile == null) {
            throw new IllegalArgumentException("No such profile");
        }
        String template = languageService.getFreeChatPrompt(profile);
        if (StringUtils.isBlank(template)) {
            throw new IllegalStateException("There is no prompt for the free chats of " + profile.getLanguage());
        }
        LessonItems items = lessonItemService.pick(profile, defaultWords == null ? List.of() : defaultWords,
                FREE_CHAT_ITEMS);
        CEFR level = profile.getUserGrade() == null ? CEFR.A1 : profile.getUserGrade();
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("language", StringUtils.capitalize(profile.getLanguage().name().toLowerCase()));
        variables.put("level", level.name());
        variables.put("levelDescription", level.getDescription());
        variables.put("impressions", StringUtils.trimToEmpty(profile.getUserGradeFineDetails()));
        variables.put("topic", StringUtils.trimToEmpty(topic));
        variables.put("knownWords", String.join(", ", items.knownWords().stream().map(Word::getName).toList()));
        variables.put("practiseItems", items.reviews().stream()
                .map(review -> LessonItemRef.of(review.item(), LessonItemRef.Role.REVIEW, review.direction()).describe())
                .toList());
        return templateService.processTemplate(template, "freeChatPrompt", new PromptData(variables));
    }

    /**
     * A soft delete takes the messages of the chat with it.
     */
    @Override
    @CommonTx
    public FreeChat delete(FreeChat chat, boolean hard) throws Exception {
        if (!hard && chat != null && chat.getId() != null) {
            messageService.softDeleteForChat(chat);
        }
        return super.delete(chat, hard);
    }

}
