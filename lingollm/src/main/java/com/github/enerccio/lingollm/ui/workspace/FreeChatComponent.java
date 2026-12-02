package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.domain.service.FreeChatService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.dialogs.ChatDialog;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.dialogs.TextInputDialog;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;
import java.util.function.Consumer;

/**
 * The tab Free chat of a language profile: the free chats (not those of lessons), newest first, with their topic.
 * <i>New chat</i> asks for a topic (empty lets the model choose) and the model, makes the chat
 * ({@link FreeChatService#createFreeChat}) and opens it; a click on a chat asks for the model and opens it in a
 * {@link ChatDialog}; the bin deletes it (to the trash).
 */
@Configurable
public class FreeChatComponent implements LanguageUIComponent {

    @Autowired
    private Localization loc;

    @Autowired
    private FreeChatService freeChatService;

    private final LanguageUIBase owner;

    private final Span emptyText = new Span();
    private Grid<FreeChat> grid;

    public FreeChatComponent(LanguageUIBase owner) {
        this.owner = owner;
    }

    @Override
    public String getName() {
        return loc.getValue(LL_L.LABEL_FREE_CHAT);
    }

    @Override
    public Component create() {
        VerticalLayout layout = new VerticalLayout();
        layout.addClassName(CssStyles.FULL_SIZE);
        layout.setPadding(false);

        Button newButton = new Button(loc.getValue(LL_L.LABEL_NEW_CHAT), Solid.PLUS.create(), event -> askTopic());
        newButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        emptyText.setText(loc.getValue(LL_L.MSG_NO_CHATS));

        grid = new Grid<>();
        grid.addClassName(CssStyles.FULL_SIZE);
        grid.addColumn(chat -> chat.getCreation() == null ? "" : loc.getDateHourFormat().format(chat.getCreation()))
                .setHeader(loc.getValue(L.LABEL_CREATED)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(this::topicOf).setHeader(loc.getValue(LL_L.LABEL_TOPIC)).setFlexGrow(1);
        grid.addComponentColumn(chat -> {
            Button rename = new Button(Solid.PEN.create(), event -> askRename(chat));
            rename.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            rename.setTooltipText(loc.getValue(L.LABEL_RENAME));
            rename.setAriaLabel(loc.getValue(L.LABEL_RENAME));
            Button delete = new Button(Solid.TRASH.create(), event -> askDelete(chat));
            delete.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
            delete.setTooltipText(loc.getValue(L.LABEL_DELETE));
            delete.setAriaLabel(loc.getValue(L.LABEL_DELETE));
            HorizontalLayout buttons = new HorizontalLayout(rename, delete);
            buttons.setSpacing(false);
            return buttons;
        }).setAutoWidth(true).setFlexGrow(0);
        grid.addItemClickListener(event -> open(event.getItem()));

        layout.add(newButton, emptyText, grid);
        refresh();
        return layout;
    }

    private String topicOf(FreeChat chat) {
        return StringUtils.defaultIfBlank(chat.nameOrTopic(), loc.getValue(LL_L.MSG_TOPIC_BY_PARTNER));
    }

    @Override
    public void refresh() {
        if (grid == null) {
            return;
        }
        try {
            List<FreeChat> chats = freeChatService.findFreeNewestFirst(owner.getLanguage());
            grid.setItems(chats);
            grid.setVisible(!chats.isEmpty());
            emptyText.setVisible(chats.isEmpty());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @Override
    public void onEnter() {
        refresh();
    }

    @Override
    public void onLeave() {
    }

    private void askTopic() {
        new TextInputDialog.Builder(loc.getValue(LL_L.MSG_TOPIC_QUESTION), topic -> chooseModel(ai -> start(topic, ai)))
                .inputMessageLabel(loc.getValue(LL_L.LABEL_TOPIC))
                .showCancel(true)
                .build().open();
    }

    private void chooseModel(Consumer<AI> onChosen) {
        try {
            new ModelChooser().choose(ModelTask.CHAT, loc.getValue(LL_L.LABEL_FREE_CHAT),
                    LL_L.MSG_CHAT_NO_MODEL, onChosen);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Makes a free chat about the topic and opens it: the model begins. */
    void start(String topic, AI ai) {
        try {
            FreeChat chat = freeChatService.createFreeChat(owner.getLanguage(), topic, owner.getDefaultWords());
            refresh();
            show(chat, ai);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    void open(FreeChat chat) {
        chooseModel(ai -> show(chat, ai));
    }

    private void show(FreeChat chat, AI ai) {
        try {
            FreeChat loaded = freeChatService.find(chat.getId());
            if (loaded == null) {
                refresh();
                return;
            }
            ChatDialog dialog = new ChatDialog(loaded, ai, loc.getValue(LL_L.LABEL_FREE_CHAT) + ": " + topicOf(loaded),
                    LL_L.LABEL_PARTNER);
            dialog.create();
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Asks for the new name of the chat; an empty one shows the topic again. */
    private void askRename(FreeChat chat) {
        new TextInputDialog.Builder(loc.getValue(L.LABEL_RENAME), name -> rename(chat, name))
                .inputMessageLabel(loc.getValue(L.LABEL_NAME))
                .initialValue(StringUtils.defaultString(chat.nameOrTopic()))
                .showCancel(true)
                .build().open();
    }

    /** Gives the chat a name, a blank one takes it away. */
    void rename(FreeChat chat, String name) {
        try {
            freeChatService.rename(chat, name);
            refresh();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void askDelete(FreeChat chat) {
        ConfirmDialog.show(loc.getValue(L.MSG_CONFIRM_DELETE), () -> delete(chat));
    }

    /** Deletes the chat with its messages (to the trash). */
    void delete(FreeChat chat) {
        try {
            FreeChat loaded = freeChatService.find(chat.getId());
            if (loaded != null) {
                freeChatService.delete(loaded, false);
            }
            refresh();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Only for the tests: the chats in the list. */
    List<FreeChat> shownChats() {
        return grid.getListDataView().getItems().toList();
    }

    /** Only for the tests: the topic shown for the chat. */
    String shownTopic(FreeChat chat) {
        return topicOf(chat);
    }
}
