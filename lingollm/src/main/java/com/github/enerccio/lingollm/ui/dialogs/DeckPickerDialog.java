package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.ui.components.RangeSelection;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.components.DirectionGroup;
import com.github.enerccio.lingollm.ui.components.SrsBadge;
import com.github.enerccio.lingollm.ui.workspace.DeckItems.DeckItem;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.provider.ListDataProvider;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.data.value.ValueChangeMode;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Picks words, glyphs or grammar points to add to a deck: a filter (by the text, the reading or a meaning) over a grid
 * with check boxes, and for words and glyphs which way they are practised ({@link DirectionGroup}). The grid loads its
 * rows lazily, so the thousands of words of a language are fine.
 */
@Configurable
public class DeckPickerDialog extends Dialog {

    @Autowired
    private Localization loc;

    private final String title;
    private final List<DeckItem> items;
    private final Function<DeckItem, String> kind;
    private final boolean directional;
    private final BiConsumer<List<DeckItem>, List<SrsDirection>> onAdd;

    private Grid<DeckItem> grid;
    private TextField filterField;
    private DirectionGroup directions;

    /**
     * @param items       what can be picked
     * @param kind        the name of the kind of an item (a script, a word)
     * @param directional whether the way can be chosen (words and glyphs; grammar is only forward)
     * @param onAdd       gets the picked items in the order of the list and the directions
     */
    public DeckPickerDialog(String title, List<DeckItem> items, Function<DeckItem, String> kind, boolean directional,
                            BiConsumer<List<DeckItem>, List<SrsDirection>> onAdd) {
        this.title = title;
        this.items = items;
        this.kind = kind;
        this.directional = directional;
        this.onAdd = onAdd;
    }

    public void create() {
        setHeaderTitle(title);
        setWidth("900px");
        setMaxWidth("100%");
        setHeight("80vh");

        ListDataProvider<DeckItem> provider = new ListDataProvider<>(items);
        filterField = new TextField();
        filterField.setWidthFull();
        filterField.setPlaceholder(loc.getValue(L.LABEL_TOOLS_FILTER));
        filterField.setClearButtonVisible(true);
        filterField.setValueChangeMode(ValueChangeMode.LAZY);
        filterField.setPrefixComponent(Solid.MAGNIFYING_GLASS.create());
        filterField.addValueChangeListener(event -> {
            String filter = StringUtils.trimToEmpty(event.getValue()).toLowerCase(Locale.ROOT);
            provider.setFilter(item -> filter.isEmpty() || matches(item, filter));
        });

        grid = new Grid<>();
        grid.addClassName(CssStyles.FULL_SIZE);
        RangeSelection.enable(grid);
        grid.setItems(provider);
        grid.addColumn(new ComponentRenderer<>(item -> {
            Span text = new Span(item.text());
            text.addClassName(LingoLLMCssStyles.DECK_CARD_TEXT);
            return text;
        })).setHeader(loc.getValue(LL_L.LABEL_GLYPH)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(kind::apply).setHeader(loc.getValue(L.LABEL_TYPE)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(item -> StringUtils.defaultString(item.reading())).setHeader(loc.getValue(LL_L.LABEL_READING))
                .setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(item -> String.join(", ", item.meanings())).setHeader(loc.getValue(LL_L.LABEL_MEANINGS))
                .setFlexGrow(1);
        grid.addColumn(new ComponentRenderer<>(item -> new SrsBadge(loc, item.level())))
                .setHeader(loc.getValue(LL_L.LABEL_SRS_LEVEL)).setAutoWidth(true).setFlexGrow(0);

        Span selectedCount = new Span(String.format(loc.getValue(LL_L.MSG_GLYPHS_SELECTED), 0));
        grid.addSelectionListener(event -> selectedCount.setText(
                String.format(loc.getValue(LL_L.MSG_GLYPHS_SELECTED), event.getAllSelectedItems().size())));

        directions = new DirectionGroup(loc);
        directions.setVisible(directional);

        VerticalLayout layout = new VerticalLayout(filterField, directions, grid);
        layout.addClassName(CssStyles.FULL_SIZE);
        layout.setPadding(false);
        add(layout);

        Button addButton = new Button(loc.getValue(LL_L.LABEL_ADD_SELECTED), event -> add());
        addButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button cancelButton = new Button(loc.getValue(L.LABEL_CANCEL), event -> close());
        getFooter().add(selectedCount, cancelButton, addButton);
    }

    private static boolean matches(DeckItem item, String filter) {
        return contains(item.text(), filter) || contains(item.reading(), filter)
                || item.meanings().stream().anyMatch(meaning -> contains(meaning, filter));
    }

    private static boolean contains(String value, String filter) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(filter);
    }

    private void add() {
        Set<DeckItem> selected = grid.getSelectedItems();
        close();
        if (!selected.isEmpty()) {
            onAdd.accept(items.stream().filter(selected::contains).toList(),
                    directional ? directions.getValue() : DirectionGroup.FORWARD);
        }
    }
}
