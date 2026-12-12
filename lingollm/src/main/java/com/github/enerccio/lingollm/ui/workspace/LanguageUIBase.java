package com.github.enerccio.lingollm.ui.workspace;

import com.vaadin.flow.component.grid.Grid;
import com.github.enerccio.lingollm.loc.LL_L;

import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.lingollm.ui.components.LanguageStringComponent;
import com.github.enerccio.lingollm.ui.components.LanguageStringComponent.AnnotationConcealer;
import com.github.enerccio.lingollm.ui.components.ViewSettings;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.github.enerccio.llm.commons.ui.widgets.TabDock;
import com.github.enerccio.lingollm.ui.workspace.phone.PhoneWorkspace;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.vaadin.flow.component.tabs.Tab;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Base of the UI of a language: what the workspace shows for the language profile the user works with, a
 * {@link TabDock} of {@link LanguageUIComponent}s (today, the lessons, the study, the level, the tests, the free chat, the
 * fiction, the grammar, the words, the decks, the statistics). On a desktop the learner can drag a tab into a sheet of its
 * own beside or under the others (the layout and the tab each sheet shows are kept in the profile, view key
 * {@code workspace}); no tab can be closed or minimized. On a phone it is one plain tab sheet whose tabs scroll sideways.
 * Until the profile has a level ({@link Language#getUserGrade()}) only the {@link GradeUIComponent} is usable, the other
 * tabs (and the layout) are frozen. A language with its own exercises
 * extends it and adds its tabs in {@link #createComponents()}.
 */
@Configurable
public abstract class LanguageUIBase implements LanguageUI {

    @Autowired
    protected LanguageService languageService;

    @Autowired
    protected Localization loc;

    protected final Workspace workspace;
    protected final Languages languageTemplate;
    protected Language language;

    private TabDock dock;
    private GradeUIComponent gradeComponent;
    // the tabs by their id in the dock (the simple name of the class of the component)
    private final Map<String, LanguageUIComponent> components = new LinkedHashMap<>();
    private final Map<String, Tab> tabs = new LinkedHashMap<>();
    // the tabs on the screen: the one each sheet of the dock shows
    private Set<String> visible = new LinkedHashSet<>();
    // whether the user looks at the learning tab of the workspace, so the visible components are entered
    private boolean shown;

    public LanguageUIBase(Languages language, Workspace workspace) {
        this.languageTemplate = language;
        this.workspace = workspace;
    }

    @Override
    public String getIcon() {
        return languageTemplate.icon;
    }

    @Override
    public Language getLanguage() {
        return language;
    }

    @Override
    public void setLanguage(Language language) {
        this.language = language;
    }

    /**
     * What the application knows about the language, e.g. how it writes the level test.
     */
    protected abstract LanguageDefinitionService getDefinition();

    /**
     * The tabs of the language: Today first, the level next to the tests (it is the one shown while the profile has no
     * level). A language adds its own after the ones of the base.
     */
    protected List<LanguageUIComponent> createComponents() {
        gradeComponent = new GradeUIComponent(this);
        List<LanguageUIComponent> components = new ArrayList<>();
        components.add(new TodayComponent(this));
        components.add(new LessonsComponent(this));
        components.add(new TopicsComponent(this));
        components.add(new StudyComponent(this));
        components.add(gradeComponent);
        components.add(new TestsComponent(this));
        components.add(new ExercisesComponent(this));
        components.add(new FreeChatComponent(this));
        components.add(new FictionComponent(this));
        components.add(new TranslationsComponent(this));
        components.add(new GrammarComponent(this));
        components.add(new WordsComponent(this));
        components.add(new NotesComponent(this));
        components.add(new DecksComponent(this));
        components.add(new StatisticsComponent(this));
        return components;
    }

    /**
     * The scripts whose glyphs the learner practises in this language (the cards of a deck can be their glyphs), none
     * by default.
     */
    public List<GlyphScript> getGlyphScripts() {
        return List.of();
    }

    /**
     * The glyphs of the script as the static data of the language has them (not stored, see
     * {@code GlyphService.withStored}), none by default.
     */
    public List<Glyph> getDefaultGlyphs(GlyphScript script) {
        return List.of();
    }

    /**
     * The words of the static data of the language of the profile, for work without a screen (the HTTP API, the
     * overnight preparation of topics).
     */
    public static List<Word> defaultWordsOf(Language profile) {
        LanguageUIBase owner = (LanguageUIBase) profile.getLanguage().create(null);
        owner.setLanguage(profile);
        return owner.getDefaultWords();
    }

    /**
     * The words of the static data of the language (not stored, see {@code WordService.withStored}), none by default.
     */
    public List<Word> getDefaultWords() {
        return List.of();
    }

    /**
     * Adds the columns the language has for its words to the grid of the Words tab (after the CEFR level), sortable with
     * a key (it is kept in the view settings), none by default. Japanese: the WaniKani level.
     */
    public void addWordColumns(Grid<Word> grid) {
    }

    /**
     * What the language adds to the toolbar of the Grammar tab (e.g. an import of grammar points), none by default.
     *
     * @param onChanged to run when the controls changed the grammar points of the profile
     */
    public ToolbarPart createGrammarTools(Runnable onChanged) {
        return null;
    }

    /**
     * What covers the annotations of the strings this UI shows until the learner clicks them (e.g. the furigana over
     * burned kanji), null for nothing. Asked again whenever the profile or what the learner knows changes.
     */
    protected AnnotationConcealer createAnnotationConcealer() throws Exception {
        return null;
    }

    /**
     * Makes the strings shown from now on concealed by {@link #createAnnotationConcealer()}: called when the UI is
     * made, shown or refreshed, and by a tab that changed what the concealer depends on.
     */
    public void updateAnnotationConcealer() throws Exception {
        UI ui = UI.getCurrent();
        if (ui != null) {
            LanguageStringComponent.setDefaultConcealer(ui, createAnnotationConcealer());
        }
    }

    @Override
    public Component create() throws Exception {
        updateAnnotationConcealer();
        // side by side sheets don't fit on a phone
        dock = new TabDock(!(workspace instanceof PhoneWorkspace));
        dock.addClassName(CssStyles.FULL_SIZE);

        components.clear();
        tabs.clear();
        for (LanguageUIComponent component : createComponents()) {
            String id = idOf(component);
            components.put(id, component);
            // every tab stays on the screen: none can be minimized (or closed)
            dock.setMinimizable(id, false);
            tabs.put(id, dock.add(id, component.getName(), component.create()));
        }

        // how the learner left the tabs of the profile: the layout of the dock and the tab each sheet shows
        ViewSettings view = new ViewSettings(this::getLanguage, "workspace");
        view.custom("dock", stored -> {
            if (stored.isJsonObject()) {
                dock.setLayout(stored.getAsJsonObject());
            }
        });
        view.custom("tabs", stored -> {
            if (stored.isJsonObject()) {
                dock.restoreState(stored.getAsJsonObject());
            }
        });
        // the one tab of the profiles from before the dock
        view.custom("tab", stored -> {
            if (stored.isJsonPrimitive() && components.containsKey(stored.getAsString())) {
                dock.select(stored.getAsString());
            }
        });
        view.restore();
        updateTabs();

        visible = visibleIds();
        dock.setOnLayoutChange(() -> view.changed("dock", dock.getLayout()));
        dock.setOnStateChange(() -> {
            if (!isGradeMissing()) {
                view.changed("tabs", dock.storeState());
            }
            visibilityChanged();
        });
        return dock;
    }

    private static String idOf(LanguageUIComponent component) {
        return component.getClass().getSimpleName();
    }

    /** The tabs the sheets of the dock show. */
    private Set<String> visibleIds() {
        Set<String> ids = new LinkedHashSet<>();
        JsonElement selected = dock == null ? null : dock.storeState().get("selected");
        if (selected != null && selected.isJsonArray()) {
            selected.getAsJsonArray().forEach(id -> {
                if (components.containsKey(id.getAsString())) {
                    ids.add(id.getAsString());
                }
            });
        }
        return ids;
    }

    /** A sheet shows another tab: the one it hid is left, the one it shows is entered (while the user looks). */
    private void visibilityChanged() {
        Set<String> now = visibleIds();
        if (shown) {
            for (String id : visible) {
                if (!now.contains(id)) {
                    components.get(id).onLeave();
                }
            }
            for (String id : now) {
                if (!visible.contains(id)) {
                    components.get(id).onEnter();
                }
            }
        }
        visible = now;
    }

    /**
     * Whether the profile has no level yet, so the user is led to the grade tab and nothing else can be used.
     */
    protected boolean isGradeMissing() {
        return language == null || language.getUserGrade() == null;
    }

    /**
     * Freezes the tabs other than the grade one (and the layout of the dock) while the profile has no level, and
     * unfreezes them once it has. Called when the profile changes.
     */
    protected void updateTabs() {
        if (dock == null) {
            return;
        }
        boolean gradeMissing = isGradeMissing();
        String gradeId = gradeComponent == null ? null : idOf(gradeComponent);
        dock.setTabsEnabled(!gradeMissing, gradeId);
        if (gradeMissing && gradeId != null) {
            dock.select(gradeId);
        }
    }

    /** The tab of the type, {@code null} when this language has none. */
    public <T extends LanguageUIComponent> T component(Class<T> type) {
        return components.values().stream().filter(type::isInstance).map(type::cast).findFirst().orElse(null);
    }

    /**
     * Shows the tab of the type (when it can be used) in whichever sheet the learner put it, and returns it,
     * {@code null} when there is none.
     */
    public <T extends LanguageUIComponent> T show(Class<T> type) {
        T component = component(type);
        if (component != null && isEnabled(component)) {
            dock.select(idOf(component));
        }
        return component;
    }

    /** Only for the tests: the tabs in order. */
    List<LanguageUIComponent> components() {
        return List.copyOf(components.values());
    }

    /**
     * Only for the tests: the tab shown last (by the learner or {@link #show}), else the one the first sheet shows.
     */
    LanguageUIComponent selected() {
        if (dock == null) {
            return null;
        }
        String current = dock.getCurrentId();
        if (current == null || !visibleIds().contains(current)) {
            current = visibleIds().stream().findFirst().orElse(null);
        }
        return current == null ? null : components.get(current);
    }

    /** Only for the tests: the tabs on the screen. */
    List<LanguageUIComponent> visibleComponents() {
        return visibleIds().stream().map(components::get).toList();
    }

    /** Only for the tests: the dock. */
    TabDock dock() {
        return dock;
    }

    /** Only for the tests: whether the tab can be used. */
    boolean isEnabled(LanguageUIComponent component) {
        Tab tab = component == null ? null : tabs.get(idOf(component));
        return tab != null && tab.isEnabled();
    }

    /**
     * The level was saved: the profile is the saved one now and the other tabs are usable.
     */
    void gradeSaved(Language saved) {
        profileSaved(saved);
    }

    /**
     * A tab saved the profile: the profile is the saved one now (the tabs, the concealer follow it).
     */
    public void profileSaved(Language saved) {
        this.language = saved;
        updateTabs();
        try {
            updateAnnotationConcealer();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @Override
    public void refresh() throws Exception {
        updateAnnotationConcealer();
        updateTabs();
        components.values().forEach(LanguageUIComponent::refresh);
    }

    @Override
    public void onTabSwitched() throws Exception {
        shown = true;
        updateAnnotationConcealer();
        visible = visibleIds();
        visible.forEach(id -> components.get(id).onEnter());
    }

    @Override
    public void onTabClosed() throws Exception {
        shown = false;
        visible.forEach(id -> components.get(id).onLeave());
    }

    /**
     * Gives the hint shown on the grade tab that the other tabs wait for the level.
     */
    protected String getGradeRequiredText() {
        return loc.getValue(LL_L.MSG_GRADE_REQUIRED);
    }

}
