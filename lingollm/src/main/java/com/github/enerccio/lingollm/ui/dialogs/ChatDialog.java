package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.domain.model.impl.FreeChatMessage;
import com.github.enerccio.lingollm.domain.service.FreeChatService;
import com.github.enerccio.lingollm.domain.service.FreeChatService.ChatCallback;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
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
import com.vaadin.flow.component.markdown.Markdown;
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

import java.util.List;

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

    private final FreeChat chat;
    private final AI ai;
    private final String title;
    private final LL_L partner;

    private final Div messages = new Div();
    private final TextArea input = new TextArea();
    private final Span status = new Span();
    private Button sendButton;

    private CancellationToken answering;
    private boolean busy;
    private Div streaming;
    private Markdown streamingText;
    private LLMRole lastRole;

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
        HorizontalLayout inputRow = new HorizontalLayout(input, sendButton);
        inputRow.addClassName(CssStyles.FULL_WIDTH);
        inputRow.setAlignItems(FlexComponent.Alignment.BASELINE);
        inputRow.setFlexGrow(1, input);
        status.setText(String.format(loc.getValue(LL_L.MSG_IS_WRITING), loc.getValue(partner)));
        status.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.TEXT_S);

        VerticalLayout content = new VerticalLayout(scroller, status, inputRow);
        content.setPadding(false);
        content.setSizeFull();
        content.setFlexGrow(1, scroller);
        add(content);
        getFooter().add(new Button(loc.getValue(L.LABEL_CLOSE), event -> close()));
        addOpenedChangeListener(event -> {
            if (!event.isOpened()) {
                stopAnswering();
            }
        });

        try {
            List<FreeChatMessage> stored = chatService.findMessages(chat);
            stored.forEach(message -> messages.add(bubble(message.getRole(), message.getContents())));
            lastRole = stored.isEmpty() ? null : stored.getLast().getRole();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        setBusy(false);
        if (lastRole != LLMRole.ASSISTANT) {
            ask(null);
        }
    }

    private Div bubble(LLMRole role, String text) {
        boolean tutor = role == LLMRole.ASSISTANT;
        Span who = new Span(loc.getValue(tutor ? partner : LL_L.LABEL_LEARNER));
        who.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.TEXT_XS);
        Component body;
        if (tutor) {
            body = new Markdown(StringUtils.defaultString(text));
        } else {
            Span span = new Span(StringUtils.defaultString(text));
            span.addClassName(CssStyles.PRE_WRAP);
            body = span;
        }
        Div bubble = new Div(who, body);
        bubble.addClassNames(LingoLLMCssStyles.CHAT_MESSAGE,
                tutor ? LingoLLMCssStyles.CHAT_MESSAGE_TUTOR : LingoLLMCssStyles.CHAT_MESSAGE_LEARNER);
        return bubble;
    }

    private void sendClicked() {
        if (busy) {
            return;
        }
        String text = input.getValue();
        if (StringUtils.isBlank(text) && lastRole == LLMRole.ASSISTANT) {
            return;
        }
        input.clear();
        ask(text);
    }

    /** Has the model answer, after the learner's text when there is one. */
    void ask(String text) {
        UI ui = UI.getCurrent();
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        setBusy(true);
        try {
            CancellationToken token = chatService.reply(chat, ai, text, new ChatCallback() {
                @Override
                public void onSent(FreeChatMessage message) {
                    access(ui, attributes, () -> {
                        messages.add(bubble(LLMRole.USER, message.getContents()));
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
                            streaming = bubble(LLMRole.ASSISTANT, "");
                            streamingText = (Markdown) streaming.getChildren().skip(1).findFirst().orElseThrow();
                            messages.add(streaming);
                        }
                        streamingText.appendContent(chunk);
                        streaming.scrollIntoView();
                    });
                }

                @Override
                public void onReply(FreeChatMessage reply) {
                    access(ui, attributes, () -> {
                        if (streaming == null) {
                            streaming = bubble(LLMRole.ASSISTANT, reply.getContents());
                            messages.add(streaming);
                        } else {
                            streamingText.setContent(reply.getContents());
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

    /** Only for the tests: the model is answering. */
    boolean isAnswering() {
        return busy;
    }
}
