package com.github.enerccio.lingollm.ui.workspace;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.TopicView;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.settings.UserSetting;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.service.ComplexTopicService;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService;
import com.github.enerccio.lingollm.domain.service.dto.TopicStep;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.dialogs.GuidedTopicDialog;
import com.github.enerccio.lingollm.ui.dialogs.TopicDialog;
import com.github.enerccio.lingollm.ui.dialogs.TopicWriting;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The tab Topics of a language profile: a new topic (what it is about and how many lessons; the model plans it and
 * writes its first lesson while a modal dialog shows it) and the topics of the profile, unfinished first, with how far
 * the learner is. A topic opens guided ({@link GuidedTopicDialog}) or in a {@link TopicDialog}, as the settings say.
 */
@Configurable
public class TopicsComponent implements LanguageUIComponent {

    /** How many lessons a new topic has unless the learner chooses. */
    static final int DEFAULT_LESSONS = 3;

    @Autowired
    private Localization loc;

    @Autowired
    private ComplexTopicService topicService;

    @Autowired
    private TopicGenerationService topicGenerationService;

    @Autowired
    private SettingService settingService;

    private final LanguageUIBase owner;

    private final TextField focusField = new TextField();
    private final IntegerField lessonsField = new IntegerField();
    private final Span emptyText = new Span();
    private Grid<ComplexTopic> grid;
    // the status of each topic shown, by its id
    private final Map<Long, String> statuses = new HashMap<>();
    private final TopicWriting writing = new TopicWriting();

    public TopicsComponent(LanguageUIBase owner) {
        this.owner = owner;
    }

    @Override
    public String getName() {
        return loc.getValue(LL_L.LABEL_TOPICS);
    }

    @Override
    public Component create() {
        VerticalLayout layout = new VerticalLayout();
        layout.addClassName(CssStyles.FULL_SIZE);
        layout.setPadding(false);

        Span heading = new Span(loc.getValue(LL_L.LABEL_NEW_TOPIC));
        heading.addClassName(CssStyles.SECTION_TITLE);
        focusField.setLabel(loc.getValue(LL_L.LABEL_TOPIC_FOCUS));
        focusField.setHelperText(loc.getValue(LL_L.MSG_TOPIC_FOCUS_HINT));
        focusField.setClearButtonVisible(true);
        focusField.setMaxLength(500);
        focusField.addClassName(CssStyles.FULL_WIDTH);
        lessonsField.setLabel(loc.getValue(LL_L.LABEL_LESSONS));
        lessonsField.setMin(1);
        lessonsField.setMax(ComplexTopicService.MAX_LESSONS);
        lessonsField.setStepButtonsVisible(true);
        lessonsField.setValue(DEFAULT_LESSONS);
        Button plan = new Button(loc.getValue(LL_L.LABEL_PLAN_TOPIC), Solid.ROBOT.create(), event -> plan());
        plan.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        HorizontalLayout row = new HorizontalLayout(lessonsField, plan);
        row.setAlignItems(FlexComponent.Alignment.BASELINE);
        row.addClassName(CssStyles.FLEX_WRAP);
        Div newTopic = new Div(heading, focusField, row);
        newTopic.addClassNames(CssStyles.SUBTLE_BOX, CssStyles.FULL_WIDTH, CssStyles.BORDER_BOX);

        emptyText.setText(loc.getValue(LL_L.MSG_NO_TOPICS));
        grid = new Grid<>();
        grid.addClassName(CssStyles.FULL_SIZE);
        grid.addColumn(topic -> StringUtils.defaultString(topic.getTitle()))
                .setHeader(loc.getValue(LL_L.LABEL_TITLE)).setFlexGrow(1);
        grid.addColumn(topic -> String.valueOf(topic.getParts().size()))
                .setHeader(loc.getValue(LL_L.LABEL_LESSONS)).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(topic -> statuses.getOrDefault(topic.getId(), ""))
                .setHeader(loc.getValue(L.LABEL_STATUS)).setAutoWidth(true).setFlexGrow(0);
        grid.addItemClickListener(event -> open(event.getItem()));

        layout.add(newTopic, emptyText, grid);
        refresh();
        return layout;
    }

    @Override
    public void refresh() {
        if (grid == null) {
            return;
        }
        try {
            List<ComplexTopic> topics = topicService.findNewestFirst(owner.getLanguage());
            statuses.clear();
            for (ComplexTopic topic : topics) {
                statuses.put(topic.getId(), status(topic, topicService.findLessons(topic)));
            }
            grid.setItems(topics);
            grid.setVisible(!topics.isEmpty());
            emptyText.setVisible(topics.isEmpty());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Finished, the lesson the learner is at, the lesson that is not written yet, or why it could not be written. */
    String status(ComplexTopic topic, List<Lesson> lessons) {
        if (topic.isFinished()) {
            return loc.getValue(LL_L.LABEL_FINISHED);
        }
        List<TopicStep> steps = ComplexTopicService.steps(topic, lessons);
        TopicStep step = steps.get(Math.min(topic.getStep(), steps.size() - 1));
        int count = topic.getParts().size();
        return switch (step.kind()) {
            case WAITING -> StringUtils.isNotBlank(topic.getError())
                    ? String.format(loc.getValue(LL_L.MSG_TOPIC_STATUS_FAILED), step.lesson() + 1, count)
                    : String.format(loc.getValue(LL_L.MSG_TOPIC_STATUS_WAITING), step.lesson() + 1, count);
            case DONE -> loc.getValue(LL_L.LABEL_FINISHED);
            default -> String.format(loc.getValue(LL_L.MSG_TOPIC_STATUS_LESSON), step.lesson() + 1, count);
        };
    }

    @Override
    public void onEnter() {
        refresh();
    }

    @Override
    public void onLeave() {
    }

    /** Has the model plan a topic about what the field says, then opens it. */
    void plan() {
        String focus = StringUtils.trimToNull(focusField.getValue());
        if (focus == null) {
            focusField.setInvalid(true);
            focusField.setErrorMessage(loc.getValue(LL_L.MSG_TOPIC_FOCUS_REQUIRED));
            return;
        }
        focusField.setInvalid(false);
        int lessons = lessonsField.getValue() == null ? DEFAULT_LESSONS : lessonsField.getValue();
        writing.start(loc.getValue(LL_L.MSG_PLANNING_TOPIC),
                (ai, callback) -> topicGenerationService.create(owner.getLanguage(), ai, focus, lessons,
                        owner.getDefaultWords(), callback),
                topic -> {
                    focusField.clear();
                    refresh();
                    open(topic);
                });
    }

    /** Opens the topic as the settings say: guided ({@link GuidedTopicDialog}) or in the classic {@link TopicDialog}. */
    void open(ComplexTopic topic) {
        try {
            TopicView view = settingService.getOrCreate(UserSetting.class).getTopicView();
            if ((view == null ? TopicView.BY_SCREEN : view).isGuided(UIUtils.isPhone())) {
                openGuided(topic);
            } else {
                openClassic(topic);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The topic in the classic window; <i>Guided view</i> there switches to the guided one. */
    TopicDialog openClassic(ComplexTopic topic) {
        try {
            ComplexTopic loaded = topicService.find(topic.getId());
            if (loaded == null) {
                refresh();
                return null;
            }
            TopicDialog dialog = new TopicDialog(loaded, owner.getDefaultWords(), this::refresh);
            dialog.setOnPlanNext(this::planNext);
            dialog.setOnGuidedView(() -> openGuided(loaded));
            dialog.create();
            dialog.open();
            return dialog;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return null;
        }
    }

    /** The topic guided one step at a time; <i>Classic view</i> there switches to the classic window. */
    GuidedTopicDialog openGuided(ComplexTopic topic) {
        try {
            ComplexTopic loaded = topicService.find(topic.getId());
            if (loaded == null) {
                refresh();
                return null;
            }
            GuidedTopicDialog dialog = new GuidedTopicDialog(loaded, owner.getDefaultWords(), this::refresh);
            dialog.setOnClassicView(() -> openClassic(loaded));
            dialog.setOnPlanNext(this::planNext);
            dialog.create();
            dialog.open();
            return dialog;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return null;
        }
    }

    /** Puts the topic a report suggests into the field of a new topic, to be planned. */
    private void planNext(String focus) {
        focusField.setValue(focus);
        focusField.focus();
    }

    /** Only for the tests: the field of what a new topic is about. */
    TextField focusField() {
        return focusField;
    }

    /** Only for the tests: the topics in the grid. */
    List<ComplexTopic> shownTopics() {
        return grid.getListDataView().getItems().toList();
    }
}
