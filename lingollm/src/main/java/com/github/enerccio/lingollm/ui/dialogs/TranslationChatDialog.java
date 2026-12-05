package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.service.TranslationExerciseService;
import com.github.enerccio.lingollm.domain.service.TranslationExerciseService.AskCallback;
import com.github.enerccio.lingollm.domain.service.TranslationExerciseService.Turn;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Furigana;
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

import java.util.ArrayList;
import java.util.List;

/**
 * **Ask about it**: a temporary chat with the model about one sentence of a translation exercise
 * ({@link TranslationExerciseService#ask}). The model knows the sentence, a good translation, the learner's
 * translation and what the grading said. Nothing of the chat is saved: it is kept only by this dialog and is gone when
 * it closes (closing also cancels an answer on its way).
 */
@Configurable
public class TranslationChatDialog extends Dialog {

    private static final Logger log = LoggerFactory.getLogger(TranslationChatDialog.class);

    @Autowired
    private Localization loc;

    @Autowired
    private TranslationExerciseService exerciseService;

    private final Translation translation;
    private final int sentence;
    private final AI ai;

    /** The chat so far, what the model is sent with the next question. */
    private final List<Turn> history = new ArrayList<>();
    private final Div messages = new Div();
    private final TextArea input = new TextArea();
    private final Span status = new Span();
    private Button sendButton;

    private CancellationToken answering;
    private boolean busy;
    private Div streaming;
    private Markdown streamingText;
    private final StringBuilder streamed = new StringBuilder();

    /**
     * @param translation the exercise
     * @param sentence    the number of the sentence the chat is about, from 0
     * @param ai          the model that answers
     */
    public TranslationChatDialog(Translation translation, int sentence, AI ai) {
        this.translation = translation;
        this.sentence = sentence;
        this.ai = ai;
    }

    public void create() {
        setHeaderTitle(loc.getValue(LL_L.LABEL_ASK_ABOUT_IT) + " - " + String.format(
                loc.getValue(LL_L.MSG_SENTENCE_OF), sentence + 1, translation.getSentences().size()));
        setWidth("760px");
        setHeight("80vh");
        setResizable(true);

        messages.addClassName(LingoLLMCssStyles.CHAT_MESSAGES);
        Scroller scroller = new Scroller(messages);
        scroller.addClassName(CssStyles.FULL_WIDTH);

        input.addClassName(CssStyles.FULL_WIDTH);
        input.setHelperText(loc.getValue(LL_L.MSG_ASK_TEMPORARY));
        input.setMaxLength(2000);
        sendButton = new Button(loc.getValue(LL_L.LABEL_SEND), event -> send());
        sendButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        sendButton.addClickShortcut(Key.ENTER, KeyModifier.CONTROL);
        HorizontalLayout inputRow = new HorizontalLayout(input, sendButton);
        inputRow.addClassName(CssStyles.FULL_WIDTH);
        inputRow.setAlignItems(FlexComponent.Alignment.BASELINE);
        inputRow.setFlexGrow(1, input);
        status.setText(String.format(loc.getValue(LL_L.MSG_IS_WRITING), loc.getValue(LL_L.LABEL_TUTOR)));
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
        setBusy(false);
    }

    private Div bubble(boolean tutor, String text) {
        Span who = new Span(loc.getValue(tutor ? LL_L.LABEL_TUTOR : LL_L.LABEL_LEARNER));
        who.addClassNames(CssStyles.TEXT_SECONDARY, CssStyles.TEXT_XS, CssStyles.DISPLAY_BLOCK);
        Component body;
        if (tutor) {
            body = new Markdown(Furigana.bracketsToRuby(text));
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

    private void send() {
        String question = StringUtils.strip(input.getValue());
        if (busy || StringUtils.isEmpty(question)) {
            return;
        }
        input.clear();
        ask(question);
    }

    /** Has the model answer the question. */
    void ask(String question) {
        UI ui = UI.getCurrent();
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        messages.add(bubble(false, question));
        setBusy(true);
        try {
            CancellationToken token = exerciseService.ask(translation, sentence, List.copyOf(history), question, ai,
                    new AskCallback() {
                        @Override
                        public void onChunk(String chunk) {
                            access(ui, attributes, () -> {
                                if (!busy) {
                                    return;
                                }
                                if (streaming == null) {
                                    streaming = bubble(true, "");
                                    streamingText = (Markdown) streaming.getChildren().skip(1).findFirst().orElseThrow();
                                    messages.add(streaming);
                                    streamed.setLength(0);
                                }
                                streamed.append(chunk);
                                streamingText.setContent(Furigana.bracketsToRuby(streamed.toString()));
                                streaming.scrollIntoView();
                            });
                        }

                        @Override
                        public void onReply(String reply) {
                            access(ui, attributes, () -> {
                                if (!busy) {
                                    return;
                                }
                                if (streaming == null) {
                                    streaming = bubble(true, reply);
                                    messages.add(streaming);
                                } else {
                                    streamingText.setContent(Furigana.bracketsToRuby(reply));
                                }
                                streaming.scrollIntoView();
                                history.add(new Turn(LLMRole.USER, question));
                                history.add(new Turn(LLMRole.ASSISTANT, reply));
                                answered(false);
                            });
                        }

                        @Override
                        public void onError(Throwable error) {
                            access(ui, attributes, () -> {
                                answered(true);
                                Notification.error(String.format(loc.getValue(LL_L.MSG_CHAT_FAILED),
                                        InferenceErrors.messageOf(loc, error)), Notification.DURATION_INFINITE);
                            });
                        }

                        @Override
                        public void onCancel() {
                            access(ui, attributes, () -> answered(true));
                        }
                    });
            if (busy) {
                answering = token;
            }
        } catch (Exception e) {
            answered(true);
            UIUtils.internalServerError(loc, e);
        }
    }

    /**
     * The answer ended. A failed one is removed with the question, which goes back to the field to be sent again.
     */
    private void answered(boolean failed) {
        if (failed) {
            if (streaming != null) {
                messages.remove(streaming);
            }
            List<Component> shown = messages.getChildren().toList();
            if (!shown.isEmpty() && busy) {
                Component last = shown.getLast();
                Component body = last.getChildren().skip(1).findFirst().orElse(null);
                if (body instanceof Span span && StringUtils.isEmpty(input.getValue())) {
                    input.setValue(span.getText());
                    messages.remove(last);
                }
            }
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

    /** Only for the tests: types the question and clicks Send. */
    void sendForTest(String question) {
        input.setValue(StringUtils.defaultString(question));
        send();
    }

    /** Only for the tests: the model is answering. */
    boolean isAnswering() {
        return busy;
    }

    /** Only for the tests: the chat the model gets with the next question. */
    List<Turn> history() {
        return List.copyOf(history);
    }
}
