package com.github.enerccio.lingollm.ui.dialogs;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.collections.StudyGrade;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Deck;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.components.DirectionGroup;
import com.github.enerccio.lingollm.ui.components.SrsBadge;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The end of a random test: the cards failed, and what to do with them, since the test moved no level. **Lower their
 * SRS level** grades each failed card {@link StudyGrade#FAIL} the way it was tested (as a wrong answer in the Study
 * tab); **Add to deck** copies the failed characters to a new or an existing deck ({@link AddToDeckDialog}, the tested
 * ways chosen) and lowers their level too, once.
 */
@Configurable
public class RandomTestResultDialog extends Dialog {

    @Autowired
    private Localization loc;

    @Autowired
    private StudyService studyService;

    @Autowired
    private GlyphService glyphService;

    private final Language language;
    private final List<SrsReview> failed;
    private final int tested;
    private final Runnable onChanged;
    private final Button lowerButton = new Button();
    private final Button deckButton = new Button();
    private boolean lowered;

    public RandomTestResultDialog(Language language, List<SrsReview> failed, int tested, Runnable onChanged) {
        this.language = language;
        this.failed = new ArrayList<>(failed);
        this.tested = tested;
        this.onChanged = onChanged;
    }

    public void create() {
        setHeaderTitle(loc.getValue(LL_L.LABEL_FAILED_CARDS));
        setWidth("560px");
        setMaxWidth("100%");

        VerticalLayout layout = new VerticalLayout();
        layout.setPadding(false);
        Span text = new Span(failed.isEmpty() ? String.format(loc.getValue(LL_L.MSG_RANDOM_TEST_NO_FAILS), tested)
                : String.format(loc.getValue(LL_L.MSG_RANDOM_TEST_FAILED), failed.size(), tested));
        layout.add(text);
        Div cards = new Div();
        cards.addClassName(LingoLLMCssStyles.TODAY_ROW);
        for (SrsReview card : failed) {
            Span chip = new Span(name(card.item()) + (card.direction() == SrsDirection.REVERSE ? " ←" : ""));
            chip.addClassNames(LingoLLMCssStyles.SRS_BADGE, SrsBadge.badgeClass(card.item().getSrsLevel(card.direction())));
            chip.setTitle(loc.getValue(card.direction().getLabel()) + ": "
                    + loc.getValue(card.item().getSrsLevel(card.direction()).getLabel()));
            cards.add(chip);
        }
        layout.add(cards);
        add(layout);

        lowerButton.setText(loc.getValue(LL_L.LABEL_LOWER_SRS_LEVEL));
        lowerButton.setIcon(Solid.ARROW_DOWN.create());
        lowerButton.addThemeVariants(ButtonVariant.LUMO_ERROR);
        lowerButton.addClickListener(event -> {
            lower();
            onChanged.run();
        });
        deckButton.setText(loc.getValue(LL_L.LABEL_ADD_TO_DECK));
        deckButton.setIcon(Solid.LAYER_GROUP.create());
        deckButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        deckButton.addClickListener(event -> {
            AddToDeckDialog dialog = deckDialog();
            dialog.create();
            dialog.open();
        });
        lowerButton.setVisible(!failed.isEmpty());
        deckButton.setVisible(!failed.isEmpty());
        Button closeButton = new Button(loc.getValue(L.LABEL_CLOSE), event -> close());
        if (failed.isEmpty()) {
            closeButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        }
        getFooter().add(lowerButton, deckButton, closeButton);
    }

    /** Lowers the level of every failed card the way it was tested (once); a default is stored. */
    public void lower() {
        if (lowered) {
            return;
        }
        try {
            // both ways of a default failed: the second grades the glyph stored by the first
            Map<SrsEntity, SrsEntity> saved = new IdentityHashMap<>();
            for (SrsReview card : failed) {
                SrsEntity item = saved.getOrDefault(card.item(), card.item());
                SrsEntity result = studyService.grade(language, new SrsReview(item, card.direction()), StudyGrade.FAIL,
                        ReviewSource.RANDOM_TEST).item();
                saved.put(card.item(), result);
            }
            lowered = true;
            lowerButton.setEnabled(false);
            Notification.success(String.format(loc.getValue(LL_L.MSG_SRS_LEVELS_LOWERED), failed.size()));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The dialog that copies the failed characters to a deck the tested ways and then lowers their level. */
    AddToDeckDialog deckDialog() {
        List<SrsEntity> items = new ArrayList<>();
        Set<SrsEntity> seen = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        for (SrsReview card : failed) {
            if (seen.add(card.item())) {
                items.add(card.item());
            }
        }
        Set<SrsDirection> ways = failed.stream().map(SrsReview::direction).collect(Collectors.toSet());
        AddToDeckDialog dialog = new AddToDeckDialog(language, items, () -> {
            // the deck stored the defaults: lower the levels of the stored glyphs
            resolveStored();
            lower();
            onChanged.run();
        });
        dialog.setInitialDirections(ways.size() > 1 ? DirectionGroup.BOTH
                : ways.contains(SrsDirection.REVERSE) ? DirectionGroup.REVERSE : DirectionGroup.FORWARD);
        return dialog;
    }

    /** Puts the stored glyphs in the place of the defaults a deck stored, so they are not stored twice. */
    private void resolveStored() {
        try {
            for (int i = 0; i < failed.size(); i++) {
                SrsReview card = failed.get(i);
                if (card.item() instanceof Glyph glyph && glyph.getId() == null) {
                    Glyph stored = glyphService.withStored(language, glyph.getScript(), List.of(glyph)).getFirst();
                    for (int j = i; j < failed.size(); j++) {
                        if (failed.get(j).item() == glyph) {
                            failed.set(j, new SrsReview(stored, failed.get(j).direction()));
                        }
                    }
                }
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private static String name(SrsEntity item) {
        return item instanceof Glyph glyph ? glyph.getName() : String.valueOf(item);
    }

    /** Only for the tests: copies the failed characters to the deck (a new one of the name when {@code null}). */
    public int copyTo(Deck deck, String newName) {
        AddToDeckDialog dialog = deckDialog();
        dialog.create();
        return dialog.addTo(deck, newName, dialog.getDirections());
    }

    /** Only for the tests: whether the levels were lowered. */
    public boolean isLowered() {
        return lowered;
    }
}
