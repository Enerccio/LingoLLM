package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.ui.components.ViewSettings;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.NoteCategory;
import com.github.enerccio.lingollm.domain.model.impl.UserNote;
import com.github.enerccio.lingollm.domain.service.UserNoteService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.dialogs.NoteDialog;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.Date;
import java.util.List;

/**
 * The tab Notes of a language profile: the learner's own notes ({@link UserNote}), the newest change first, filtered
 * by category. A note is written and edited in a {@link NoteDialog}; the check box of a row says whether the lesson
 * planner (the model writing a daily or extra lesson) gets it, and can be changed in the list.
 */
@Configurable
public class NotesComponent implements LanguageUIComponent {

    /** How much of the text the list shows. */
    static final int PREVIEW_LENGTH = 120;

    @Autowired
    private Localization loc;

    @Autowired
    private UserNoteService noteService;

    private final LanguageUIBase owner;

    private final Span emptyText = new Span();
    private Select<NoteCategory> categoryFilter;
    private ViewSettings view;
    private Grid<UserNote> grid;

    public NotesComponent(LanguageUIBase owner) {
        this.owner = owner;
    }

    @Override
    public String getName() {
        return loc.getValue(LL_L.LABEL_NOTES);
    }

    @Override
    public Component create() {
        VerticalLayout layout = new VerticalLayout();
        layout.addClassName(CssStyles.FULL_SIZE);
        layout.setPadding(false);

        Button newButton = new Button(loc.getValue(LL_L.LABEL_NEW_NOTE), Solid.PLUS.create(), event -> edit(null));
        newButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        view = new ViewSettings(owner::getLanguage, "notes");
        categoryFilter = new Select<>();
        categoryFilter.setItems(NoteCategory.values());
        categoryFilter.setEmptySelectionAllowed(true);
        categoryFilter.setEmptySelectionCaption(loc.getValue(LL_L.LABEL_ALL_CATEGORIES));
        categoryFilter.setItemLabelGenerator(category -> category == null ? loc.getValue(LL_L.LABEL_ALL_CATEGORIES)
                : loc.getValue(category.getLabel()));
        categoryFilter.setPlaceholder(loc.getValue(LL_L.LABEL_ALL_CATEGORIES));
        categoryFilter.addValueChangeListener(event -> {
            if (!view.isRestoring()) {
                refresh();
            }
        });
        HorizontalLayout toolbar = new HorizontalLayout(newButton, categoryFilter);
        toolbar.addClassName(CssStyles.FLEX_WRAP);
        toolbar.setDefaultVerticalComponentAlignment(FlexComponent.Alignment.BASELINE);
        emptyText.setText(loc.getValue(LL_L.MSG_NO_NOTES));

        grid = new Grid<>();
        grid.addClassName(CssStyles.FULL_SIZE);
        grid.addColumn(note -> StringUtils.defaultString(note.getTitle())).setHeader(loc.getValue(LL_L.LABEL_TITLE))
                .setWidth("12em").setFlexGrow(1);
        grid.addColumn(note -> note.getCategory() == null ? "" : loc.getValue(note.getCategory().getLabel()))
                .setHeader(loc.getValue(LL_L.LABEL_CATEGORY)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(NotesComponent::preview).setHeader(loc.getValue(LL_L.LABEL_TEXT)).setWidth("16em")
                .setFlexGrow(2);
        grid.addComponentColumn(note -> {
            Checkbox box = new Checkbox(note.isForLessonPlanner());
            box.addValueChangeListener(event -> {
                if (event.isFromClient()) {
                    setForLessonPlanner(note, event.getValue());
                }
            });
            box.getElement().addEventListener("click", event -> {
            }).stopPropagation();
            return box;
        }).setHeader(loc.getValue(LL_L.LABEL_FOR_LESSON_PLANNER)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(note -> changed(note) == null ? "" : loc.getDateHourFormat().format(changed(note)))
                .setHeader(loc.getValue(LL_L.LABEL_CHANGED)).setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(note -> {
            Button delete = new Button(Solid.TRASH.create(),
                    event -> ConfirmDialog.show(loc.getValue(L.MSG_CONFIRM_DELETE), () -> delete(note)));
            delete.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR);
            delete.setTooltipText(loc.getValue(L.LABEL_DELETE));
            delete.getElement().addEventListener("click", event -> {
            }).stopPropagation();
            return delete;
        }).setAutoWidth(true).setFlexGrow(0);
        grid.addItemClickListener(event -> edit(event.getItem()));

        layout.add(toolbar, emptyText, grid);
        view.choice("category", categoryFilter, NoteCategory.class);
        view.restore();
        refresh();
        return layout;
    }

    private static Date changed(UserNote note) {
        return note.getModification() != null ? note.getModification() : note.getCreation();
    }

    /** The start of the text on one line. */
    static String preview(UserNote note) {
        String text = StringUtils.normalizeSpace(StringUtils.defaultString(note.getText()));
        return StringUtils.abbreviate(text, PREVIEW_LENGTH);
    }

    @Override
    public void refresh() {
        if (grid == null) {
            return;
        }
        try {
            NoteCategory category = categoryFilter.getValue();
            List<UserNote> notes = noteService.findNewestFirst(owner.getLanguage()).stream()
                    .filter(note -> category == null || note.getCategory() == category).toList();
            grid.setItems(notes);
            grid.setVisible(!notes.isEmpty());
            emptyText.setVisible(notes.isEmpty());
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

    /** Opens the note in a {@link NoteDialog}, a new one for {@code null}. */
    void edit(UserNote note) {
        try {
            UserNote loaded = note == null ? null : noteService.find(note.getId());
            NoteDialog dialog = new NoteDialog(loaded, owner.getLanguage(), this::refresh);
            dialog.create();
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Marks the note for the lesson planner or takes the mark away. */
    void setForLessonPlanner(UserNote note, boolean value) {
        try {
            UserNote loaded = noteService.find(note.getId());
            if (loaded != null) {
                loaded.setForLessonPlanner(value);
                noteService.save(loaded);
            }
            refresh();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Deletes the note (to the trash). */
    void delete(UserNote note) {
        try {
            UserNote loaded = noteService.find(note.getId());
            if (loaded != null) {
                noteService.delete(loaded, false);
            }
            refresh();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Only for the tests: the category filter. */
    Select<NoteCategory> categoryFilter() {
        return categoryFilter;
    }

    /** Only for the tests: the notes of the list. */
    List<UserNote> shownNotes() {
        return grid.getListDataView().getItems().toList();
    }
}
