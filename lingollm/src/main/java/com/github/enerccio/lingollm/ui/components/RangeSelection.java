package com.github.enerccio.lingollm.ui.components;

import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridMultiSelectionModel;
import com.vaadin.flow.component.grid.dataview.GridListDataView;

import java.util.List;
import java.util.Optional;

/**
 * Shift-click selects a range in a multi-select {@link Grid} with in-memory items: the rows from the last checkbox
 * clicked (the anchor) to the one clicked with Shift take its state (all selected, or all deselected), in the order the
 * grid shows them (sorted and filtered). Vaadin's grid only reports the toggles ({@code item-toggle}), the range is
 * made here. The selection can also be dragged over the checkboxes.
 */
public final class RangeSelection<T> {

    private final Grid<T> grid;
    private final GridMultiSelectionModel<T> model;
    private T anchor;

    private RangeSelection(Grid<T> grid) {
        this.grid = grid;
        this.model = (GridMultiSelectionModel<T>) grid.getSelectionModel();
    }

    /** Turns the grid to multi-select (when it is not) and adds the range selection. */
    public static <T> RangeSelection<T> enable(Grid<T> grid) {
        if (!(grid.getSelectionModel() instanceof GridMultiSelectionModel)) {
            grid.setSelectionMode(Grid.SelectionMode.MULTI);
        }
        RangeSelection<T> selection = new RangeSelection<>(grid);
        selection.model.setDragSelect(true);
        selection.model.addClientItemToggleListener(event -> selection.toggled(event.getItem(), event.isSelected(),
                event.isShiftKey()));
        return selection;
    }

    /** A checkbox was clicked: with Shift the range from the anchor takes the new state. The item is the new anchor. */
    void toggled(T item, boolean selected, boolean shift) {
        if (shift && anchor != null) {
            GridListDataView<T> view = grid.getListDataView();
            Optional<Integer> from = view.getItemIndex(anchor);
            Optional<Integer> to = view.getItemIndex(item);
            if (from.isPresent() && to.isPresent()) {
                List<T> range = view.getItems().skip(Math.min(from.get(), to.get()))
                        .limit(Math.abs(from.get() - to.get()) + 1L).toList();
                if (selected) {
                    model.selectItems(cast(range));
                } else {
                    model.deselectItems(cast(range));
                }
            }
        }
        anchor = item;
    }

    @SuppressWarnings("unchecked")
    private T[] cast(List<T> items) {
        return (T[]) items.toArray();
    }
}
