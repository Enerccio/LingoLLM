package com.github.enerccio.lingollm.ui.components;

import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.data.provider.SortDirection;
import com.vaadin.flow.component.grid.GridSortOrder;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Shift-click selects (and deselects) the rows between the last checkbox clicked and this one, as they are shown. */
class RangeSelectionTest {

    @Test
    void shiftClickTakesTheRangeAsShown() {
        Grid<String> grid = new Grid<>();
        Grid.Column<String> column = grid.addColumn(text -> text).setComparator(String::compareTo);
        RangeSelection<String> range = RangeSelection.enable(grid);
        grid.setItems("d", "b", "a", "e", "c");
        grid.sort(List.of(new GridSortOrder<>(column, SortDirection.ASCENDING)));

        // the client selects the clicked row itself, then reports the toggle
        grid.select("b");
        range.toggled("b", true, false);
        grid.select("d");
        range.toggled("d", true, true);
        assertThat(grid.getSelectedItems()).containsExactlyInAnyOrder("b", "c", "d");

        // without Shift only the row itself; a deselecting Shift-click deselects the range
        grid.select("a");
        range.toggled("a", true, false);
        grid.deselect("c");
        range.toggled("c", false, true);
        assertThat(grid.getSelectedItems()).containsExactly("d");
    }
}
