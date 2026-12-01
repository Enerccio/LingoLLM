package com.github.enerccio.lingollm.ui.components;

import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;

import java.util.List;

/**
 * Which way words and glyphs go on a deck: writing → reading (what WaniKani tracks), reading → writing, or both, each
 * a card with its own SRS level. The value is the list of the directions, forward first.
 */
public class DirectionGroup extends RadioButtonGroup<List<SrsDirection>> {

    public static final List<SrsDirection> FORWARD = List.of(SrsDirection.FORWARD);
    public static final List<SrsDirection> REVERSE = List.of(SrsDirection.REVERSE);
    public static final List<SrsDirection> BOTH = List.of(SrsDirection.FORWARD, SrsDirection.REVERSE);

    public DirectionGroup(Localization loc) {
        setLabel(loc.getValue(LL_L.LABEL_DIRECTION));
        setItems(FORWARD, REVERSE, BOTH);
        setItemLabelGenerator(directions -> directions.size() > 1 ? loc.getValue(LL_L.LABEL_BOTH_DIRECTIONS)
                : loc.getValue(directions.getFirst().getLabel()));
        setHelperText(loc.getValue(LL_L.MSG_REVERSE_STARTS_REVIEWS));
        setValue(FORWARD);
    }
}
