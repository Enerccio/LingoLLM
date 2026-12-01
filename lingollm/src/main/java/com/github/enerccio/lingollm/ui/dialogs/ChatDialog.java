package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.model.ImageAttachment;
import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.ui.components.MessageImages;
import com.github.enerccio.lingollm.domain.model.impl.FreeChatMessage;
import com.github.enerccio.lingollm.domain.service.FreeChatService;
import com.github.enerccio.lingollm.domain.service.FreeChatService.ChatCallback;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.KeyModifier;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Furigana;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.markdown.Markdown;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.InMemoryUploadHandler;
import com.vaadin.flow.component.popover.Popover;
import com.vaadin.flow.component.popover.PopoverPosition;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.Scroller;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.server.VaadinSession;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A chat with the model ({@link FreeChatService#reply}): a free chat or the chat of a lesson. The messages, the
 * model's answer as it is written, and a text area to answer (Ctrl+Enter sends). The model begins a chat that has no
 * messages, and answers a learner's message left without an answer (the answer failed) when the dialog opens or Send
 * is clicked with no text. Closing the dialog cancels an answer on its way.
 */
@Configurable
public class ChatDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(ChatDialog.class);

    @Autowired
    private Localization loc;

    @Autowired
    private FreeChatService chatService;

    @Autowired
    private ResourceService resourceService;

    private final FreeChat chat;
    private final AI ai;
    private final String title;
    private final LL_L partner;

    private final Div messages = new Div();
    private final TextArea input = new TextArea();
    private final Span status = new Span();
    private Button sendButton;
    /** Adds images to the next message, shown for a multimodal model only. */
    private Upload upload;
    /** The images of the next message, uploaded already. */
    private final List<ImageAttachment> pendingImages = new ArrayList<>();
    private final Div pending = new Div();
    private MessageImages thumbnails;

    private CancellationToken answering;
    private boolean busy;
    private Div streaming;
    private Markdown streamingText;
    /** What the model has written of the answer so far, the readings in brackets not yet turned into furigana. */
    private final StringBuilder streamed = new StringBuilder();
    private LLMRole lastRole;
    /** The learner's message shown last: a correction in the model's answer goes over it. */
    private Div lastLearner;
    /** The corrections shown, by the bubble of the learner's message. */
    private final Map<Div, Correction> corrections = new HashMap<>();

    /** The mark of a corrected message: the button and the text in its popover. */
    private record Correction(Button button, Popover popover, Markdown text) {
    }

    /**
     * @param ai      the model that answers
     * @param title   the title of the dialog
     * @param partner the name of the model in the chat ("Tutor", "Partner")
     */
    public ChatDialog(FreeChat chat, AI ai, String title, LL_L partner) {
        this.chat = chat;
        this.ai = ai;
        this.title = title;
        this.partner = partner;
    }

    public void create() {
        setHeaderTitle(StringUtils.defaultString(title));
        setWidth("760px");
        setHeight("80vh");
        setResizable(true);

        messages.addClassName(LingoLLMCssStyles.CHAT_MESSAGES);
        Scroller scroller = new Scroller(messages);
        scroller.addClassName(CssStyles.FULL_WIDTH);

        input.addClassName(CssStyles.FULL_WIDTH);
        input.setHelperText(loc.getValue(LL_L.MSG_CHAT_HINT));
        sendButton = new Button(loc.getValue(LL_L.LABEL_SEND), event -> sendClicked());
        sendButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        sendButton.addClickShortcut(Key.ENTER, KeyModifier.CONTROL);
        thumbnails = new MessageImages(List.of());
        pending.addClassName(LingoLLMCssStyles.CHAT_PENDING_IMAGES);
        pending.setVisible(false);
        Button imageButton = new Button(VaadinIcon.PICTURE.create());
        imageButton.setTooltipText(loc.getValue(L.LABEL_ADD_IMAGE));
        imageButton.setAriaLabel(loc.getValue(L.LABEL_ADD_IMAGE));
        upload = new Upload(new InMemoryUploadHandler((metadata, data) -> addImage(metadata.fileName(), data)));
        upload.setAcceptedMimeTypes("image/png", "image/jpeg", "image/gif", "image/webp");
        upload.setMaxFileSize(ResourceService.MAX_IMAGE_BYTES);
        upload.setDropAllowed(false);
        upload.setUploadButton(imageButton);
        upload.addClassName(LingoLLMCssStyles.CHAT_UPLOAD);
        upload.addFileRejectedListener(event -> Notification.error(loc.getValue(LL_L.ERROR_INVALID_IMAGE)));
        upload.setVisible(ai != null && ai.isMultimodal());
        HorizontalLayout inputRow = new HorizontalLayout(input, upload, sendButton);
        inputRow.addClassName(CssStyles.FULL_WIDTH);
        inputRow.setAlignItems(FlexComponent.Alignment.BASELINE);
        inputRow.setFlexGrow(1, input);
        status.setText(String.format(loc.getValue(LL_L.MSG_IS_WRITING), loc.getValue(partner)));
        status.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.TEXT_S);

        VerticalLayout content = new VerticalLayout(scroller, status, pending, inputRow);
        content.setPadding(false);
        content.setSizeFull();
        content.setFlexGrow(1, scroller);
        add(content);
        getFooter().add(new Button(loc.getValue(L.LABEL_CLOSE), event -> close()));
        addOpenedChangeListener(event -> {
            if (!event.isOpened()) {
                stopAnswering();
                dropPendingImages();
            }
        });

        try {
            List<FreeChatMessage> stored = chatService.findMessages(chat);
            stored.forEach(message -> messages.add(bubble(message.getRole(), message.getContents(),
                    message.getAttachments())));
            lastRole = stored.isEmpty() ? null : stored.getLast().getRole();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        setBusy(false);
        if (lastRole != LLMRole.ASSISTANT) {
            ask(null);
        }
    }

    /**
     * The bubble of a message. The correction at the start of a model's answer goes over the learner's message before
     * it ({@link TutorReply}).
     */
    private Div bubble(LLMRole role, String text, List<ImageAttachment> images) {
        boolean tutor = role == LLMRole.ASSISTANT;
        Span who = new Span(loc.getValue(tutor ? partner : LL_L.LABEL_LEARNER));
        who.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.TEXT_XS, CssStyles.DISPLAY_BLOCK);
        Component body;
        if (tutor) {
            body = new Markdown(Furigana.bracketsToRuby(answerText(text, true)));
        } else {
            Span span = new Span(StringUtils.defaultString(text));
            span.addClassName(CssStyles.PRE_WRAP);
            body = span;
        }
        Div bubble = new Div(who, body);
        if (images != null && !images.isEmpty()) {
            bubble.add(new MessageImages(images));
        }
        bubble.addClassNames(LingoLLMCssStyles.CHAT_MESSAGE,
                tutor ? LingoLLMCssStyles.CHAT_MESSAGE_TUTOR : LingoLLMCssStyles.CHAT_MESSAGE_LEARNER);
        if (!tutor) {
            lastLearner = bubble;
        }
        return bubble;
    }

    /**
     * The part of the model's answer the answer's bubble shows: without the correction, which goes over the learner's
     * last message. An answer with no learner's message before it keeps its correction.
     */
    private String answerText(String answer, boolean complete) {
        if (lastLearner == null) {
            return StringUtils.defaultString(answer);
        }
        TutorReply reply = TutorReply.parse(answer, complete);
        setCorrection(lastLearner, reply.correction());
        return reply.text();
    }

    /** Marks the learner's message as corrected: a button that shows the correction in a popover. */
    private void setCorrection(Div learner, String correction) {
        if (correction == null) {
            return;
        }
        Correction shown = corrections.computeIfAbsent(learner, bubble -> {
            Button button = new Button(VaadinIcon.EXCLAMATION_CIRCLE_O.create());
            button.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_ERROR);
            button.setTooltipText(loc.getValue(LL_L.LABEL_CORRECTION));
            button.setAriaLabel(loc.getValue(LL_L.LABEL_CORRECTION));
            button.addClassName(LingoLLMCssStyles.CHAT_CORRECTION);
            Markdown text = new Markdown();
            Popover popover = new Popover();
            popover.setTarget(button);
            popover.setPosition(PopoverPosition.BOTTOM_END);
            popover.addClassName(LingoLLMCssStyles.CHAT_CORRECTION_POPOVER);
            popover.add(text);
            bubble.add(button);
            return new Correction(button, popover, text);
        });
        shown.text().setContent(Furigana.bracketsToRuby(correction));
    }

    /** Removes the correction an answer that was not finished put over the learner's message. */
    private void removeCorrection(Div learner) {
        Correction shown = learner == null ? null : corrections.remove(learner);
        if (shown != null) {
            shown.popover().setTarget(null);
            learner.remove(shown.button());
        }
    }

    /** Stores an uploaded image and shows it under the text of the next message. */
    void addImage(String fileName, byte[] data) {
        try {
            Resource resource = resourceService.uploadImage(fileName, data);
            pendingImages.add(new ImageAttachment(resource.getUuid(), ""));
            showPendingImages();
        } catch (IllegalArgumentException e) {
            Notification.error(loc.getValue(LL_L.ERROR_INVALID_IMAGE));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        } finally {
            if (upload != null) {
                upload.clearFileList();
            }
        }
    }

    private void showPendingImages() throws Exception {
        pending.removeAll();
        for (ImageAttachment image : pendingImages) {
            Resource resource = resourceService.findImage(image.resource());
            if (resource == null) {
                continue;
            }
            Button remove = new Button(VaadinIcon.CLOSE_SMALL.create(), event -> removeImage(image));
            remove.addThemeVariants(ButtonVariant.LUMO_TERTIARY_INLINE, ButtonVariant.LUMO_ICON);
            remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
            remove.setAriaLabel(loc.getValue(L.LABEL_REMOVE));
            Div item = new Div(thumbnails.figure(resource, null, "96px"), remove);
            item.addClassName(LingoLLMCssStyles.CHAT_PENDING_IMAGE);
            pending.add(item);
        }
        pending.setVisible(!pendingImages.isEmpty());
    }

    /** Takes an image back before it is sent (to the trash). */
    private void removeImage(ImageAttachment image) {
        try {
            pendingImages.remove(image);
            resourceService.softDelete(List.of(image.resource()));
            showPendingImages();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The dialog closed with images that were not sent: they go to the trash. */
    private void dropPendingImages() {
        if (pendingImages.isEmpty()) {
            return;
        }
        try {
            resourceService.softDelete(pendingImages.stream().map(ImageAttachment::resource).toList());
        } catch (Exception e) {
            log.warn("The images that were not sent could not be deleted", e);
        }
        pendingImages.clear();
        pending.removeAll();
        pending.setVisible(false);
    }

    private void sendClicked() {
        if (busy) {
            return;
        }
        String text = input.getValue();
        if (StringUtils.isBlank(text) && pendingImages.isEmpty() && lastRole == LLMRole.ASSISTANT) {
            return;
        }
        List<ImageAttachment> images = List.copyOf(pendingImages);
        pendingImages.clear();
        pending.removeAll();
        pending.setVisible(false);
        input.clear();
        ask(text, images);
    }

    /** Has the model answer, after the learner's text when there is one. */
    void ask(String text) {
        ask(text, List.of());
    }

    /** Has the model answer, after the learner's text and images when there are some. */
    void ask(String text, List<ImageAttachment> images) {
        UI ui = UI.getCurrent();
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        setBusy(true);
        try {
            CancellationToken token = chatService.reply(chat, ai, text, images, new ChatCallback() {
                @Override
                public void onSent(FreeChatMessage message) {
                    access(ui, attributes, () -> {
                        messages.add(bubble(LLMRole.USER, message.getContents(), message.getAttachments()));
                        lastRole = LLMRole.USER;
                    });
                }

                @Override
                public void onChunk(String chunk) {
                    access(ui, attributes, () -> {
                        if (!busy) {
                            return;
                        }
                        if (streaming == null) {
                            streaming = bubble(LLMRole.ASSISTANT, "", null);
                            streamingText = (Markdown) streaming.getChildren().skip(1).findFirst().orElseThrow();
                            messages.add(streaming);
                            streamed.setLength(0);
                        }
                        streamed.append(chunk);
                        streamingText.setContent(Furigana.bracketsToRuby(answerText(streamed.toString(), false)));
                        streaming.scrollIntoView();
                    });
                }

                @Override
                public void onReply(FreeChatMessage reply) {
                    access(ui, attributes, () -> {
                        if (streaming == null) {
                            streaming = bubble(LLMRole.ASSISTANT, reply.getContents(), null);
                            messages.add(streaming);
                        } else {
                            streamingText.setContent(Furigana.bracketsToRuby(answerText(reply.getContents(), true)));
                        }
                        streaming.scrollIntoView();
                        lastRole = LLMRole.ASSISTANT;
                        answered();
                    });
                }

                @Override
                public void onError(Throwable error) {
                    access(ui, attributes, () -> {
                        answered();
                        Notification.error(String.format(loc.getValue(LL_L.MSG_CHAT_FAILED),
                                InferenceErrors.messageOf(loc, error)), Notification.DURATION_INFINITE);
                    });
                }

                @Override
                public void onCancel() {
                    access(ui, attributes, ChatDialog.this::answered);
                }
            });
            if (busy) {
                answering = token;
            }
        } catch (Exception e) {
            answered();
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The answer ended: a half-written one is removed, the learner can write again. */
    private void answered() {
        if (streaming != null && lastRole != LLMRole.ASSISTANT) {
            messages.remove(streaming);
            removeCorrection(lastLearner);
        }
        streaming = null;
        streamingText = null;
        answering = null;
        setBusy(false);
    }

    private void stopAnswering() {
        CancellationToken token = answering;
        answering = null;
        if (token != null) {
            token.cancel();
        }
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        status.setVisible(busy);
        sendButton.setEnabled(!busy);
        if (!busy) {
            input.focus();
        }
    }

    /**
     * Runs the change in the session of the user: at once when this thread holds the session, else from the thread of
     * the inference through {@code ui.access}.
     */
    private void access(UI ui, RequestAttributes attributes, Runnable change) {
        VaadinSession session = ui == null ? null : ui.getSession();
        if (session == null || session.hasLock()) {
            change.run();
            return;
        }
        try {
            ui.access(() -> {
                try (InRequestScope _ = new InRequestScope(attributes)) {
                    change.run();
                } catch (Exception e) {
                    UIUtils.internalServerError(loc, e);
                }
            });
        } catch (UIDetachedException e) {
            log.warn("The UI is gone, the answer of the model is not shown");
        }
    }

    /** Only for the tests: the messages shown, as "who: text". */
    List<String> messageTexts() {
        return messages.getChildren().map(bubble -> {
            List<Component> parts = bubble.getChildren().toList();
            String who = ((Span) parts.getFirst()).getText();
            Component body = parts.get(1);
            String text = body instanceof Markdown markdown ? markdown.getContent() : ((Span) body).getText();
            return who + ": " + text;
        }).toList();
    }

    /** Only for the tests: the number of images shown in every message, in the order of the messages. */
    List<Integer> imageCounts() {
        return messages.getChildren().map(bubble -> bubble.getChildren()
                .filter(MessageImages.class::isInstance)
                .mapToInt(images -> (int) images.getChildren().count()).sum()).toList();
    }

    /** Only for the tests: types the text and clicks Send. */
    void sendForTest(String text) {
        input.setValue(StringUtils.defaultString(text));
        sendClicked();
    }

    /** Only for the tests: the images of the next message. */
    List<ImageAttachment> pendingImages() {
        return List.copyOf(pendingImages);
    }

    /** Only for the tests: whether images can be added (the model takes them). */
    boolean canAddImages() {
        return upload.isVisible();
    }

    /** Only for the tests: the corrections over the learner's messages, in the order of the messages. */
    List<String> correctionTexts() {
        return messages.getChildren().filter(corrections::containsKey)
                .map(bubble -> corrections.get(bubble).text().getContent()).toList();
    }

    /** Only for the tests: the model is answering. */
    boolean isAnswering() {
        return busy;
    }
}
