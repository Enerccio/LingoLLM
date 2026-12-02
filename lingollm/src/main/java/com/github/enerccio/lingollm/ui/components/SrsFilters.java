package com.github.enerccio.lingollm.ui.components;

import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.collections.ReviewAccuracy;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.SrsStage;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.ReviewRecordService;
import com.github.enerccio.lingollm.domain.service.dto.ReviewCounts;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.combobox.ComboBox;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The SRS filters of a list of words, glyphs or grammar points: the {@link SrsStage} (a word or glyph matches when
 * either way is in it; <i>Not learned</i> only when neither way is learned) and how often its reviews were right
 * ({@link ReviewAccuracy}, from the review history, both ways and the deck copies counted).
 */
@Configurable
public class SrsFilters {

    @Autowired
    private Localization loc;

    @Autowired
    private ReviewRecordService reviewRecordService;

    private final ComboBox<SrsStage> stageFilter = new ComboBox<>();
    private final ComboBox<ReviewAccuracy> accuracyFilter = new ComboBox<>();

    /** @param onChange run when a filter changes */
    public SrsFilters(Runnable onChange) {
        stageFilter.setItems(SrsStage.values());
        stageFilter.setClearButtonVisible(true);
        stageFilter.addValueChangeListener(event -> onChange.run());
        accuracyFilter.setItems(ReviewAccuracy.values());
        accuracyFilter.setClearButtonVisible(true);
        accuracyFilter.addValueChangeListener(event -> onChange.run());
    }

    /** The two filters, for a toolbar. */
    public List<Component> create() {
        stageFilter.setPlaceholder(loc.getValue(LL_L.LABEL_SRS_LEVEL));
        stageFilter.setItemLabelGenerator(stage -> loc.getValue(stage.getLabel()));
        accuracyFilter.setPlaceholder(loc.getValue(LL_L.LABEL_RIGHT_ANSWERS));
        accuracyFilter.setItemLabelGenerator(accuracy -> loc.getValue(accuracy.getLabel()));
        return List.of(stageFilter, accuracyFilter);
    }

    /** Keeps the filters in the settings of the view ({@code srsStage}, {@code rightAnswers}). */
    public SrsFilters bind(ViewSettings view) {
        view.choice("srsStage", stageFilter, SrsStage.class)
                .choice("rightAnswers", accuracyFilter, ReviewAccuracy.class);
        return this;
    }

    /** Whether a filter is set. */
    public boolean isActive() {
        return stageFilter.getValue() != null || accuracyFilter.getValue() != null;
    }

    /**
     * The test of the filters for items of the type; the review counts are read once here (only when the accuracy is
     * filtered).
     */
    public Predicate<SrsEntity> matcher(Language language, DeckCardType type) throws Exception {
        SrsStage stage = stageFilter.getValue();
        ReviewAccuracy accuracy = accuracyFilter.getValue();
        Map<Long, ReviewCounts> counts = accuracy == null || language == null || language.getId() == null ? Map.of()
                : reviewRecordService.countByItem(language, type);
        return matcher(stage, accuracy, counts);
    }

    /** The test of the given filters (null for none) with the review counts by item id. */
    public static Predicate<SrsEntity> matcher(SrsStage stage, ReviewAccuracy accuracy, Map<Long, ReviewCounts> counts) {
        return item -> (stage == null || inStage(item, stage))
                && (accuracy == null || accuracy.matches(item.getId() == null ? null : counts.get(item.getId())));
    }

    private static boolean inStage(SrsEntity item, SrsStage stage) {
        SrsLevel forward = item.getSrsLevel(SrsDirection.FORWARD);
        SrsLevel reverse = item.isReversible() ? item.getSrsLevel(SrsDirection.REVERSE) : SrsLevel.NONE;
        if (stage == SrsStage.NOT_LEARNED) {
            return forward == SrsLevel.NONE && reverse == SrsLevel.NONE;
        }
        return stage.contains(forward) || item.isReversible() && stage.contains(reverse);
    }

    /** Only for the tests: sets the filters. */
    public void set(SrsStage stage, ReviewAccuracy accuracy) {
        stageFilter.setValue(stage);
        accuracyFilter.setValue(accuracy);
    }
}
