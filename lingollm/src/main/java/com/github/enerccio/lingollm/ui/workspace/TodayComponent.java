package com.github.enerccio.lingollm.ui.workspace;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.DailyStatistic;
import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.service.DashboardService;
import com.github.enerccio.lingollm.domain.service.DashboardService.ReviewForecast;
import com.github.enerccio.lingollm.domain.service.FreeChatService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.components.SrsBadge;
import com.github.enerccio.lingollm.ui.workspace.DeckItems.DeckItem;
import com.github.enerccio.lingollm.ui.workspace.StudyComponent.Batch;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.Scroller;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The tab Today of a language profile, the first one: what to do now and how it goes, gathered from the other tabs
 * and leading to them. The next step (study the deck with the most due cards, else write or finish today's lesson,
 * else practise the recent mistakes, else when the next review comes), tiles (reviews due now, the login streak, the
 * level, lessons and SRS changes today), the decks to study, today's and the last lesson, the recent chats, the
 * progress of the words, of each script and of the grammar by SRS level group (both ways), and the reviews of the next
 * 24 hours ({@link DashboardService#forecast}). It only reads; every action opens another tab or its dialog.
 */
@Configurable
public class TodayComponent implements LanguageUIComponent {

    /** The hours of the forecast. */
    static final int FORECAST_HOURS = 24;

    /** The groups of SRS levels the progress shows, each by the level that names it. */
    static final List<SrsLevel> GROUPS = List.of(SrsLevel.NONE, SrsLevel.APPRENTICE_1, SrsLevel.GURU_1,
            SrsLevel.MASTER, SrsLevel.ENLIGHTENED, SrsLevel.BURNED);

    /** How many items a kind has in each group of SRS levels one way. */
    record Progress(String kind, SrsDirection direction, Map<SrsLevel, Integer> groups) {

        int total() {
            return groups.values().stream().mapToInt(Integer::intValue).sum();
        }

        int learned() {
            return total() - groups.getOrDefault(SrsLevel.NONE, 0);
        }
    }

    @Autowired
    private Localization loc;

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private StudyService studyService;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private FreeChatService freeChatService;

    @Autowired
    private StatisticsService statisticsService;

    private final LanguageUIBase owner;
    private final DeckItems deckItems = new DeckItems();
    private final Div content = new Div();

    // what the last refresh found, for the tests
    private List<Batch> batches = List.of();
    private ReviewForecast forecast;
    private List<Progress> progress = List.of();
    private String nextStep;

    public TodayComponent(LanguageUIBase owner) {
        this.owner = owner;
    }

    @Override
    public String getName() {
        return loc.getValue(LL_L.LABEL_TODAY);
    }

    @Override
    public Component create() {
        content.addClassName(LingoLLMCssStyles.TODAY);
        Scroller scroller = new Scroller(content);
        scroller.addClassName(CssStyles.FULL_SIZE);
        refresh();
        return scroller;
    }

    @Override
    public void refresh() {
        content.removeAll();
        Language language = owner.getLanguage();
        if (language == null || language.getId() == null) {
            return;
        }
        try {
            Date now = studyService.now();
            StudyComponent study = owner.component(StudyComponent.class);
            batches = study == null ? List.of() : study.batches();
            forecast = dashboardService.forecast(language, now, FORECAST_HOURS);
            Lesson todayLesson = lessonService.findToday(language);
            Lesson lastLesson = lessonService.findNewestFirst(language).stream()
                    .filter(lesson -> lesson.isFinished() && lesson != todayLesson
                            && (todayLesson == null || !lesson.getId().equals(todayLesson.getId())))
                    .findFirst().orElse(null);
            int mistakes = lessonService.findMistakes(language, 10).size();
            progress = progress();

            content.add(nextStep(todayLesson, mistakes));
            content.add(tiles(language));
            Component decks = decks();
            if (decks != null) {
                content.add(decks);
            }
            content.add(lessons(todayLesson, lastLesson, mistakes));
            Component chats = chats(language);
            if (chats != null) {
                content.add(chats);
            }
            content.add(progressSection());
            content.add(forecastSection());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    // --- the next step ---

    private Component nextStep(Lesson todayLesson, int mistakes) {
        Div section = section(null);
        Batch best = batches.stream().filter(batch -> batch.counts().total() > 0)
                .max(Comparator.comparingInt((Batch batch) -> batch.counts().due())
                        .thenComparingInt(batch -> batch.counts().total()))
                .orElse(null);
        Button button = null;
        if (best != null) {
            nextStep = "study";
            button = new Button(String.format(loc.getValue(LL_L.MSG_STUDY_CARDS), best.counts().total(),
                    best.deck().getName()), Solid.GRADUATION_CAP.create(), event -> study(best));
        } else if (todayLesson == null || !todayLesson.isFinished()) {
            nextStep = "lesson";
            button = new Button(loc.getValue(todayLesson == null ? LL_L.LABEL_WRITE_TODAYS_LESSON
                    : LL_L.LABEL_CONTINUE_TODAYS_LESSON), Solid.BOOK_OPEN.create(), event -> openLesson(todayLesson));
        } else if (mistakes > 0) {
            nextStep = "mistakes";
            button = new Button(loc.getValue(LL_L.LABEL_PRACTISE_MISTAKES), Solid.ROTATE.create(),
                    event -> owner.show(LessonsComponent.class));
        } else {
            nextStep = "done";
            section.add(new Span(loc.getValue(LL_L.MSG_ALL_DONE)));
        }
        if (button != null) {
            button.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_LARGE);
            section.add(button);
        }
        Span next = new Span(nextReviewText());
        next.addClassName(CssStyles.TEXT_SECONDARY);
        section.add(next);
        return section;
    }

    private String nextReviewText() {
        if (forecast == null || forecast.nextReview() == null) {
            return loc.getValue(LL_L.MSG_NO_REVIEWS_SCHEDULED);
        }
        return String.format(loc.getValue(LL_L.MSG_NEXT_REVIEW_AT),
                loc.getDateHourFormat().format(forecast.nextReview()));
    }

    private void study(Batch batch) {
        StudyComponent study = owner.component(StudyComponent.class);
        if (study != null) {
            study.study(batch, this::refresh);
        }
    }

    private void openLesson(Lesson lesson) {
        LessonsComponent lessons = owner.show(LessonsComponent.class);
        if (lessons != null && lesson != null) {
            lessons.open(lesson);
        }
    }

    // --- the tiles ---

    private Component tiles(Language language) throws Exception {
        Div tiles = new Div();
        tiles.addClassName(LingoLLMCssStyles.STAT_TILES);
        Div due = tile(String.valueOf(forecast.totalDueNow()), loc.getValue(LL_L.LABEL_REVIEWS_DUE));
        if (forecast.dueNowReverse() > 0) {
            Span reverse = new Span(String.format(loc.getValue(LL_L.MSG_DUE_REVERSE), forecast.dueNowReverse()));
            reverse.addClassName(CssStyles.TEXT_SECONDARY);
            due.add(reverse);
        }
        tiles.add(due);
        tiles.add(tile(String.valueOf(statisticsService.loginStreak(language)), loc.getValue(LL_L.LABEL_LOGIN_STREAK)));
        Div level = tile(language.getUserGrade() == null ? "-" : language.getUserGrade().name(),
                loc.getValue(LL_L.LABEL_LEVEL));
        level.addClickListener(event -> owner.show(GradeUIComponent.class));
        tiles.add(level);
        List<DailyStatistic> today = statisticsService.lastDays(language, 1);
        DailyStatistic day = today.isEmpty() ? null : today.getLast();
        tiles.add(tile(String.valueOf(day == null ? 0 : day.getLessons()), loc.getValue(LL_L.LABEL_LESSONS_TODAY)));
        tiles.add(tile(String.valueOf(day == null ? 0 : day.getSrsChanges()),
                loc.getValue(LL_L.LABEL_SRS_CHANGES_TODAY)));
        return tiles;
    }

    private static Div tile(String value, String label) {
        Span number = new Span(value);
        number.addClassName(LingoLLMCssStyles.STAT_VALUE);
        Span text = new Span(label);
        text.addClassName(LingoLLMCssStyles.STAT_LABEL);
        Div tile = new Div(number, text);
        tile.addClassName(LingoLLMCssStyles.STAT_TILE);
        return tile;
    }

    // --- the lists ---

    /** The decks with something to study, most due first (at most three), {@code null} when none. */
    private Component decks() {
        List<Batch> toStudy = batches.stream().filter(batch -> batch.counts().total() > 0)
                .sorted(Comparator.comparingInt((Batch batch) -> batch.counts().due()).reversed())
                .limit(3).toList();
        if (toStudy.isEmpty()) {
            return null;
        }
        Div section = section(LL_L.LABEL_DECKS_TO_STUDY);
        for (Batch batch : toStudy) {
            Button study = new Button(loc.getValue(LL_L.LABEL_STUDY), event -> study(batch));
            study.addThemeVariants(ButtonVariant.LUMO_SMALL);
            section.add(row(new Span(batch.deck().getName()), secondary(loc.getValue(LL_L.LABEL_DUE) + " "
                    + batch.counts().due() + " · " + loc.getValue(LL_L.LABEL_LESSON_ITEM_NEW) + " "
                    + batch.counts().fresh()), study));
        }
        return section;
    }

    private Component lessons(Lesson todayLesson, Lesson lastLesson, int mistakes) {
        Div section = section(LL_L.LABEL_LESSONS);
        if (todayLesson == null) {
            Button write = new Button(loc.getValue(LL_L.LABEL_WRITE_TODAYS_LESSON), event -> openLesson(null));
            write.addThemeVariants(ButtonVariant.LUMO_SMALL);
            section.add(row(secondary(loc.getValue(LL_L.MSG_NO_LESSON_TODAY)), write));
        } else {
            section.add(lessonRow(LL_L.LABEL_TODAYS_LESSON, todayLesson));
        }
        if (lastLesson != null) {
            section.add(lessonRow(LL_L.LABEL_LAST_LESSON, lastLesson));
        }
        if (mistakes > 0) {
            Button practise = new Button(loc.getValue(LL_L.LABEL_PRACTISE_MISTAKES),
                    event -> owner.show(LessonsComponent.class));
            practise.addThemeVariants(ButtonVariant.LUMO_SMALL);
            section.add(row(secondary(String.format(loc.getValue(LL_L.MSG_MISTAKES_TO_PRACTISE), mistakes)),
                    practise));
        }
        return section;
    }

    private Component lessonRow(LL_L label, Lesson lesson) {
        Button open = new Button(StringUtils.defaultIfBlank(lesson.getTitle(), loc.getValue(label)),
                event -> openLesson(lesson));
        open.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        String state = lesson.isFinished() ? loc.getValue(LL_L.LABEL_FINISHED) : "";
        return row(secondary(loc.getValue(label)), open, secondary(state));
    }

    /** The three newest free chats, {@code null} when there are none. */
    private Component chats(Language language) throws Exception {
        List<FreeChat> chats = freeChatService.findFreeNewestFirst(language).stream().limit(3).toList();
        if (chats.isEmpty()) {
            return null;
        }
        Div section = section(LL_L.LABEL_RECENT_CHATS);
        for (FreeChat chat : chats) {
            Button open = new Button(StringUtils.defaultIfBlank(StringUtils.abbreviate(chat.nameOrTopic(), 80),
                    loc.getValue(LL_L.LABEL_FREE_CHAT)), event -> {
                FreeChatComponent component = owner.show(FreeChatComponent.class);
                if (component != null) {
                    component.open(chat);
                }
            });
            open.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
            section.add(row(open));
        }
        return section;
    }

    // --- the progress ---

    /** The words, the glyphs of each script and the grammar by SRS level group, words and glyphs both ways. */
    List<Progress> progress() throws Exception {
        List<Progress> rows = new ArrayList<>();
        List<SrsEntity> words = deckItems.words(owner).stream().map(DeckItem::item).toList();
        if (!words.isEmpty()) {
            addBothWays(rows, loc.getValue(LL_L.LABEL_WORDS), words);
        }
        Map<GlyphScript, List<SrsEntity>> scripts = new LinkedHashMap<>();
        for (DeckItem item : deckItems.glyphs(owner)) {
            scripts.computeIfAbsent(item.script(), script -> new ArrayList<>()).add(item.item());
        }
        scripts.forEach((script, glyphs) -> addBothWays(rows,
                script == null ? loc.getValue(LL_L.ENUM_DOMAIN_GLYPH) : loc.getValue(script.getLabel()), glyphs));
        List<SrsEntity> grammar = deckItems.grammar(owner).stream().map(DeckItem::item).toList();
        if (!grammar.isEmpty()) {
            rows.add(new Progress(loc.getValue(LL_L.LABEL_GRAMMAR), SrsDirection.FORWARD,
                    groups(grammar, SrsDirection.FORWARD)));
        }
        return rows;
    }

    private static void addBothWays(List<Progress> rows, String kind, List<SrsEntity> items) {
        rows.add(new Progress(kind, SrsDirection.FORWARD, groups(items, SrsDirection.FORWARD)));
        rows.add(new Progress(kind, SrsDirection.REVERSE, groups(items, SrsDirection.REVERSE)));
    }

    private static Map<SrsLevel, Integer> groups(List<SrsEntity> items, SrsDirection direction) {
        Map<SrsLevel, Integer> groups = new EnumMap<>(SrsLevel.class);
        GROUPS.forEach(group -> groups.put(group, 0));
        for (SrsEntity item : items) {
            groups.merge(group(item.getSrsLevel(direction)), 1, Integer::sum);
        }
        return groups;
    }

    /** The level that names the group of the level (apprentice and guru stages together). */
    static SrsLevel group(SrsLevel level) {
        return switch (level) {
            case APPRENTICE_1, APPRENTICE_2, APPRENTICE_3, APPRENTICE_4 -> SrsLevel.APPRENTICE_1;
            case GURU_1, GURU_2 -> SrsLevel.GURU_1;
            default -> level;
        };
    }

    private Component progressSection() {
        Div section = section(LL_L.LABEL_PROGRESS);
        for (Progress row : progress) {
            if (row.direction() == SrsDirection.REVERSE && row.learned() == 0) {
                // nothing practised the reverse way yet: the row would be all "not learned"
                continue;
            }
            List<Component> parts = new ArrayList<>();
            Span kind = new Span(row.kind() + (row.direction() == SrsDirection.REVERSE
                    ? " · " + loc.getValue(SrsDirection.REVERSE.getLabel()) : ""));
            parts.add(kind);
            parts.add(secondary(String.format(loc.getValue(LL_L.MSG_LEARNED_OF), row.learned(), row.total())));
            for (SrsLevel group : GROUPS) {
                int count = row.groups().getOrDefault(group, 0);
                if (group == SrsLevel.NONE || count == 0) {
                    continue;
                }
                Span badge = new Span(groupLabel(group) + " " + count);
                badge.addClassNames(LingoLLMCssStyles.SRS_BADGE, SrsBadge.badgeClass(group));
                parts.add(badge);
            }
            section.add(row(parts.toArray(Component[]::new)));
        }
        return section;
    }

    private String groupLabel(SrsLevel group) {
        return switch (group) {
            case APPRENTICE_1 -> loc.getValue(LL_L.ENUM_SRS_GROUP_APPRENTICE);
            case GURU_1 -> loc.getValue(LL_L.ENUM_SRS_GROUP_GURU);
            default -> loc.getValue(group.getLabel());
        };
    }

    // --- the forecast ---

    private Component forecastSection() {
        Div section = section(LL_L.LABEL_FORECAST);
        int[] hours = forecast.perHour();
        int max = 1;
        for (int count : hours) {
            max = Math.max(max, count);
        }
        Div bars = new Div();
        bars.addClassName(LingoLLMCssStyles.TODAY_FORECAST);
        Instant start = studyService.now().toInstant();
        DateTimeFormatter hour = DateTimeFormatter.ofPattern("HH:00").withZone(ZoneId.systemDefault());
        for (int i = 0; i < hours.length; i++) {
            Div bar = new Div();
            bar.addClassName(LingoLLMCssStyles.TODAY_FORECAST_BAR);
            // the height is the count of the hour, known only now
            bar.getStyle().set("height", (hours[i] * 100 / max) + "%");
            bar.setTitle(hour.format(start.plusSeconds(3600L * (i + 1))) + ": " + hours[i]);
            bars.add(bar);
        }
        section.add(bars);
        return section;
    }

    // --- helpers ---

    private Div section(LL_L title) {
        Div section = new Div();
        section.addClassName(LingoLLMCssStyles.TODAY_SECTION);
        if (title != null) {
            section.add(new H4(loc.getValue(title)));
        }
        return section;
    }

    private static Div row(Component... parts) {
        Div row = new Div(parts);
        row.addClassName(LingoLLMCssStyles.TODAY_ROW);
        return row;
    }

    private static Span secondary(String text) {
        Span span = new Span(text);
        span.addClassName(CssStyles.TEXT_SECONDARY);
        return span;
    }

    @Override
    public void onEnter() {
        refresh();
    }

    @Override
    public void onLeave() {
    }

    /** Only for the tests: what the next step is ("study", "lesson", "mistakes", "done"). */
    String getNextStep() {
        return nextStep;
    }

    /** Only for the tests: the decks as the last refresh had them. */
    List<Batch> getBatches() {
        return batches;
    }

    /** Only for the tests: the forecast of the last refresh. */
    ReviewForecast getForecast() {
        return forecast;
    }

    /** Only for the tests: the progress rows of the last refresh. */
    List<Progress> getProgress() {
        return progress;
    }

    /** Only for the tests: runs for each section. */
    void forEachSection(Consumer<Component> action) {
        content.getChildren().forEach(action);
    }
}
