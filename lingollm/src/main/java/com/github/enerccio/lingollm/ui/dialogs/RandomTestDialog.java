package com.github.enerccio.lingollm.ui.dialogs;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.dto.StudySession;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.components.DirectionGroup;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * The random test of the Writing tab: the learner chooses the SRS levels, the way, how long the characters have not
 * been practised and how many to test, and **Start** opens a {@link StudyDialog} in practice mode over a random choice
 * of them ({@link #pick}). The answers move no level; at the end {@link RandomTestResultDialog} offers to lower the
 * level of the failed ones or to copy them to a deck.
 */
@Configurable
public class RandomTestDialog extends Dialog {

    /** How many cards a test has unless the learner says otherwise. */
    public static final int DEFAULT_COUNT = 20;

    @Autowired
    private Localization loc;

    @Autowired
    private StudyService studyService;

    private final Language language;
    private final String title;
    private final List<Glyph> glyphs;
    private final Runnable onChanged;
    private Random random = new Random();

    private CheckboxGroup<SrsLevel> levels;
    private DirectionGroup directions;
    private IntegerField daysField;
    private IntegerField countField;
    private Checkbox repeatCheckbox;
    private final Span matching = new Span();
    private StudyDialog studyDialog;
    private RandomTestResultDialog resultDialog;

    /**
     * @param title     what is tested (the script)
     * @param glyphs    every character of the script as the learner has it (stored or default)
     * @param onChanged called when a level was lowered or a deck changed
     */
    public RandomTestDialog(Language language, String title, List<Glyph> glyphs, Runnable onChanged) {
        this.language = language;
        this.title = title;
        this.glyphs = glyphs;
        this.onChanged = onChanged;
    }

    public void create() {
        setHeaderTitle(loc.getValue(LL_L.LABEL_RANDOM_TEST) + " · " + title);
        setWidth("560px");
        setMaxWidth("100%");

        levels = new CheckboxGroup<>(loc.getValue(LL_L.LABEL_SRS_LEVELS));
        levels.setItems(SrsLevel.values());
        levels.setItemLabelGenerator(level -> loc.getValue(level.getLabel()));
        Set<SrsLevel> learned = EnumSet.allOf(SrsLevel.class);
        learned.remove(SrsLevel.NONE);
        learned.remove(SrsLevel.BURNED);
        levels.setValue(learned);
        levels.addValueChangeListener(event -> updateMatching());

        directions = new DirectionGroup(loc);
        directions.setHelperText(null);
        directions.addValueChangeListener(event -> updateMatching());

        daysField = new IntegerField(loc.getValue(LL_L.LABEL_NOT_PRACTISED_FOR));
        daysField.setMin(0);
        daysField.setStepButtonsVisible(true);
        daysField.setClearButtonVisible(true);
        daysField.addValueChangeListener(event -> updateMatching());

        countField = new IntegerField(loc.getValue(LL_L.LABEL_NUMBER_OF_CARDS));
        countField.setMin(1);
        countField.setValue(DEFAULT_COUNT);
        countField.setStepButtonsVisible(true);

        repeatCheckbox = new Checkbox(loc.getValue(LL_L.LABEL_REPEAT_FAILED));
        try {
            repeatCheckbox.setValue(studyService.isRepeatFailedByDefault(language));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        matching.addClassName(CssStyles.TEXT_SECONDARY);

        VerticalLayout layout = new VerticalLayout(levels, directions, daysField, countField, repeatCheckbox, matching);
        layout.setPadding(false);
        add(layout);

        Button startButton = new Button(loc.getValue(LL_L.LABEL_START), Solid.SHUFFLE.create(), event -> start());
        startButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button cancelButton = new Button(loc.getValue(L.LABEL_CANCEL), event -> close());
        getFooter().add(cancelButton, startButton);
        updateMatching();
    }

    private List<SrsReview> candidates() {
        return candidates(glyphs, levels.getValue(), ways(), daysField.getValue(), studyService.now());
    }

    private List<SrsDirection> ways() {
        List<SrsDirection> ways = directions.getValue();
        return ways == null || ways.isEmpty() ? DirectionGroup.FORWARD : ways;
    }

    private void updateMatching() {
        matching.setText(String.format(loc.getValue(LL_L.MSG_RANDOM_TEST_MATCHING), candidates().size()));
    }

    /**
     * The cards that can be tested: every item each of the ways (the reverse one only for reversible items) whose
     * level that way is one of {@code levels} and that was not practised that way for {@code days} days (one never
     * practised counts as not practised; {@code null} days for any).
     */
    public static List<SrsReview> candidates(Collection<? extends SrsEntity> items, Set<SrsLevel> levels,
                                             List<SrsDirection> ways, Integer days, Date now) {
        Date before = days == null ? null : new Date(now.getTime() - Duration.ofDays(days).toMillis());
        List<SrsReview> cards = new ArrayList<>();
        for (SrsEntity item : items) {
            for (SrsDirection way : ways) {
                if (way == SrsDirection.REVERSE && !item.isReversible()) {
                    continue;
                }
                if (!levels.contains(item.getSrsLevel(way))) {
                    continue;
                }
                Date last = item.getLastReviewed(way);
                if (before != null && last != null && last.after(before)) {
                    continue;
                }
                cards.add(new SrsReview(item, way));
            }
        }
        return cards;
    }

    /** At most {@code count} of the cards, chosen at random, in random order. */
    public static List<SrsReview> pick(List<SrsReview> cards, int count, Random random) {
        List<SrsReview> shuffled = new ArrayList<>(cards);
        Collections.shuffle(shuffled, random);
        return List.copyOf(shuffled.subList(0, Math.min(Math.max(count, 0), shuffled.size())));
    }

    /** Opens the practice session over a random choice of the cards; this dialog closes. */
    void start() {
        Integer count = countField.getValue();
        List<SrsReview> cards = pick(candidates(), count == null ? DEFAULT_COUNT : count, random);
        if (cards.isEmpty()) {
            Notification.warning(loc.getValue(LL_L.MSG_RANDOM_TEST_NOTHING));
            return;
        }
        StudySession session = new StudySession(cards, repeatCheckbox.getValue(), random);
        studyDialog = new StudyDialog(language, getHeaderTitle(), session, () -> {
        });
        studyDialog.setPractice(failed -> showResult(failed, cards.size()));
        studyDialog.create();
        close();
        studyDialog.open();
    }

    private void showResult(List<SrsReview> failed, int tested) {
        resultDialog = new RandomTestResultDialog(language, failed, tested, onChanged);
        resultDialog.create();
        resultDialog.open();
    }

    /** Only for the tests: the choice of the test. */
    public void choose(Set<SrsLevel> levels, List<SrsDirection> ways, Integer days, int count) {
        this.levels.setValue(levels);
        directions.setValue(ways);
        daysField.setValue(days);
        countField.setValue(count);
    }

    /** Only for the tests: starts the test and returns its session dialog ({@code null} when nothing matched). */
    public StudyDialog startTest() {
        studyDialog = null;
        start();
        return studyDialog;
    }

    /** Only for the tests: the dialog of the result, once the session ended. */
    public RandomTestResultDialog getResultDialog() {
        return resultDialog;
    }

    /** Only for the tests: the random choice. */
    public void setRandom(Random random) {
        this.random = random;
    }
}
