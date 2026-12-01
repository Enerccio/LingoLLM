package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.ImageAttachment;
import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.domain.model.impl.FreeChatMessage;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.FreeChatService;
import com.github.enerccio.lingollm.domain.service.FreeChatService.ChatCallback;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.domain.collections.PromptPlacement;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.test.TestImages;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Images in a chat: they are saved with the learner's message, go to a multimodal model as image parts placed as the
 * AI is set, and a model that takes no images gets a note instead. Renaming a chat.
 */
class FreeChatImagesTest extends LingoLLMTestBase {

    @Autowired
    private FreeChatService chatService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private ResourceService resourceService;

    private FreeChat chat;
    private ImageAttachment image;

    @BeforeEach
    void chat() throws Exception {
        login();
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        Language language = languageService.save(l);
        FreeChat chat = new FreeChat();
        chat.setLanguage(language);
        chat.setPrompt("Tiere");
        chat.setRootPrompt("You are a partner.");
        this.chat = chatService.save(chat);
        Resource resource = resourceService.uploadImage("cat.png", TestImages.image(16, 16, "png"));
        image = new ImageAttachment(resource.getUuid(), "");
    }

    private AI ai(boolean multimodal, PromptPlacement placement) throws Exception {
        AI ai = createAI();
        ai.setMultimodal(multimodal);
        ai.setImagePlacement(placement);
        return aiService.save(ai);
    }

    private FreeChatMessage reply(AI ai, String text, List<ImageAttachment> images) throws Exception {
        CompletableFuture<FreeChatMessage> reply = new CompletableFuture<>();
        chatService.reply(chat, ai, text, images, new ChatCallback() {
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

    /** The types of the content parts of the last message of the last request ("text", "image_url"). */
    private List<String> lastMessageParts() {
        JsonArray messages = llm.getCompletionRequests().getLast().getBody().getAsJsonArray("messages");
        JsonElement content = messages.get(messages.size() - 1).getAsJsonObject().get("content");
        List<String> types = new ArrayList<>();
        if (content.isJsonPrimitive()) {
            types.add("text");
            return types;
        }
        for (JsonElement part : content.getAsJsonArray()) {
            JsonObject object = part.getAsJsonObject();
            types.add(object.get("type").getAsString());
        }
        return types;
    }

    @Test
    void imagesGoToAMultimodalModelWhereItWantsThem() throws Exception {
        llm.enqueue(MockLLMResponse.text("Hallo!"));
        reply(ai(true, PromptPlacement.AFTER), null, List.of());

        llm.enqueue(MockLLMResponse.text("Eine Katze!"));
        reply(ai(true, PromptPlacement.AFTER), "Was ist das?", List.of(image));
        assertThat(lastMessageParts()).containsExactly("text", "image_url");

        List<FreeChatMessage> messages = chatService.findMessages(chat);
        FreeChatMessage sent = messages.get(1);
        assertThat(sent.getContents()).isEqualTo("Was ist das?");
        assertThat(sent.getAttachments()).containsExactly(image);
        assertThat(resourceService.describeLink(resourceService.findImage(image.resource())).present()).isTrue();

        // the same conversation for a model that wants the images first
        llm.enqueue(MockLLMResponse.text("Ja."));
        reply(ai(true, PromptPlacement.BEFORE), "Eine Katze?", List.of());
        JsonArray request = llm.getCompletionRequests().getLast().getBody().getAsJsonArray("messages");
        JsonArray parts = request.get(request.size() - 3).getAsJsonObject().getAsJsonArray("content");
        assertThat(parts.get(0).getAsJsonObject().get("type").getAsString()).isEqualTo("image_url");
    }

    @Test
    void aMessageMayBeOnlyAnImageAndATextModelGetsANote() throws Exception {
        llm.enqueue(MockLLMResponse.text("Hallo!"));
        reply(ai(false, PromptPlacement.AFTER), null, List.of());

        llm.enqueue(MockLLMResponse.text("Ich sehe nichts."));
        reply(ai(false, PromptPlacement.AFTER), " ", List.of(image));
        assertThat(lastMessageParts()).containsExactly("text");
        assertThat(llm.getCompletionRequests().getLast().getLastMessage().content())
                .isEqualTo(String.format(FreeChatServiceImpl.IMAGES_NOT_SEEN, 1));
        assertThat(chatService.findMessages(chat).get(1).getContents()).isEmpty();
    }

    @Test
    void aChatIsRenamedAndTheTopicStays() throws Exception {
        assertThat(chat.nameOrTopic()).isEqualTo("Tiere");
        FreeChat renamed = chatService.rename(chat, "  Meine Katze ");
        assertThat(renamed.getTitle()).isEqualTo("Meine Katze");
        assertThat(chatService.find(chat.getId()).nameOrTopic()).isEqualTo("Meine Katze");
        assertThat(chatService.find(chat.getId()).getPrompt()).isEqualTo("Tiere");

        assertThat(chatService.rename(chat, " ").nameOrTopic()).isEqualTo("Tiere");
    }
}
