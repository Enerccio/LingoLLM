package com.github.enerccio.lingollm.domain.collections;

import com.github.enerccio.lingollm.loc.LL_L;

/** How a topic opens ({@code UserSetting.topicView}): guided step by step with the tutor, or the classic window. */
public enum TopicView {
    /** Guided in the phone layout, classic on a wider screen. */
    BY_SCREEN,
    /** One step at a time with the tutor ({@code GuidedTopicDialog}). */
    GUIDED,
    /** The window with the plan and the steps ({@code TopicDialog}). */
    CLASSIC;

    /** The key of the name of the choice on the screen. */
    public LL_L getLabel() {
        return switch (this) {
            case BY_SCREEN -> LL_L.ENUM_TOPIC_VIEW_BY_SCREEN;
            case GUIDED -> LL_L.ENUM_TOPIC_VIEW_GUIDED;
            case CLASSIC -> LL_L.ENUM_TOPIC_VIEW_CLASSIC;
        };
    }

    /**
     * @param phone whether the page has the phone layout
     * @return whether a topic opens guided
     */
    public boolean isGuided(boolean phone) {
        return this == GUIDED || this == BY_SCREEN && phone;
    }
}
