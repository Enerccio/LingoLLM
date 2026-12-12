package com.github.enerccio.lingollm.domain.model.impl;

import com.github.enerccio.lingollm.domain.collections.StudyOrder;
import com.github.enerccio.lingollm.domain.collections.StudyTieOrder;
import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.github.enerccio.lingollm.ui.lang.LanguageDefaults;
import com.google.gson.JsonObject;
import jakarta.persistence.*;

/**
 * A language profile of a user: the language being learned (from a template, see {@link Languages}) with the name the
 * user gave it and its own settings. Everything a user learns is bound to a profile ({@link LanguageBoundEntity}).
 */
@Entity
@Table(name = "languages")
public class Language extends ExtendableEntity {

    @Enumerated(EnumType.STRING)
    private Languages language;

    @Lob
    private String nameOverride;

    @ExtendedAttribute
    @Transient
    private String note;

    /**
     * What the user changed of the defaults of the language ({@code Languages.defaults}): a text that is not set (null
     * or blank) is taken from the defaults of the language, see {@code LanguageService}. Injected, so its keys are stored
     * as {@code defaults_*} attributes of the extended content.
     */
    @ExtendedAttribute(inject = true, injectPrefix = "defaults")
    @Transient
    private LanguageDefaults defaults = new LanguageDefaults();

    /** The level the user says they have in this language. */
    @ExtendedAttribute
    @Transient
    private CEFR userGrade;

    /** Free text on top of {@link #userGrade}: what the user can and cannot do, strong and weak points. */
    @ExtendedAttribute
    @Transient
    private String userGradeFineDetails;

    @ExtendedAttribute
    @Transient
    private Boolean studyRepeatFailed;

    /**
     * How many new cards a study session takes at most; {@code null} for the default
     * ({@code StudyService.DEFAULT_NEW_CARDS}), 0 for none.
     */
    @ExtendedAttribute
    @Transient
    private Integer studyNewCards;

    /** Whether the next lesson of a topic is written overnight ({@code TopicGenerationService}); {@code null} is on. */
    @ExtendedAttribute
    @Transient
    private Boolean topicsOvernight;

    /**
     * The hour (0 to 23, as the server counts time) from which the next lesson of a topic is written overnight;
     * {@code null} for the default ({@code TopicGenerationService.DEFAULT_HOUR}).
     */
    @ExtendedAttribute
    @Transient
    private Integer topicHour;

    /**
     * How many due cards of earlier lessons a lesson of a topic reviews after its exercises; {@code null} for the
     * default ({@code TopicGenerationService.DEFAULT_REVIEW_CARDS}), 0 for none.
     */
    @ExtendedAttribute
    @Transient
    private Integer topicReviewCards;

    /**
     * How many sentences a lesson of a topic has the learner translate at its end; {@code null} for the default
     * ({@code TopicGenerationService.DEFAULT_SENTENCES}), 0 for none.
     */
    @ExtendedAttribute
    @Transient
    private Integer topicSentences;

    /** Whether typed Japanese answers turn romaji into kana ({@code KanaInput}); {@code null} is on. */
    @ExtendedAttribute
    @Transient
    private Boolean kanaInput;

    /**
     * Whether the on'yomi of kanji are shown in hiragana instead of katakana (Japanese only; {@code null} is no). Only how
     * they are shown: the glyphs keep them in katakana.
     */
    @ExtendedAttribute
    @Transient
    private Boolean onyomiHiragana;

    /**
     * The order of the cards of a session of <i>All due cards</i> ({@code StudyCardOrder}); {@code null} is the default, most needed.
     */
    @ExtendedAttribute
    @Transient
    private StudyOrder studyOrder;

    /** The order of the cards of the same level when the order is most needed; {@code null} is random. */
    @ExtendedAttribute
    @Transient
    private StudyTieOrder studyTieOrder;

    /**
     * The ids the phone gave the study answers it sent over the HTTP API, the newest last, separated by spaces: an answer
     * sent again (the connection was lost before the reply) is not graded twice. Only the last ones are kept.
     */
    @ExtendedAttribute
    @Transient
    private String syncedAnswers;

    /**
     * Data only the {@link Languages language} knows (its own exercises, progress...). Injected, so its keys are
     * stored as {@code languageSpecificData_*} attributes of the extended content.
     */
    @ExtendedAttribute(inject = true, injectPrefix = "languageSpecificData")
    @Transient
    private JsonObject languageSpecificData = new JsonObject();

    /**
     * The uuid of the model ({@code AI}) that writes everything for this profile, {@code null} for the user's default
     * model ({@code ModelChooser}).
     */
    @ExtendedAttribute
    @Transient
    private String model;

    /**
     * The uuids of the models of the tasks that have their own ({@link ModelTask#getKey()} to the uuid of an
     * {@code AI}), which win over {@link #model}. Injected, so its keys are stored as {@code taskModels_*} attributes of
     * the extended content.
     */
    @ExtendedAttribute(inject = true, injectPrefix = "taskModels")
    @Transient
    private JsonObject taskModels = new JsonObject();

    /**
     * How the tabs of the profile were left (filters, sorting, the selected tab...), a JSON object per view, see
     * {@code ViewSettings}. Injected, so its keys are stored as {@code viewSettings_*} attributes of the extended
     * content.
     */
    @ExtendedAttribute(inject = true, injectPrefix = "viewSettings")
    @Transient
    private JsonObject viewSettings = new JsonObject();

    /**
     * The default of the profile for {@link Deck#getRepeatFailed()}: {@code null} takes the user's
     * ({@code UserSetting.getStudyRepeatFailed()}). No screen sets it yet.
     */
    public Boolean getStudyRepeatFailed() {
        return studyRepeatFailed;
    }

    public void setStudyRepeatFailed(Boolean studyRepeatFailed) {
        this.studyRepeatFailed = studyRepeatFailed;
    }

    public Boolean getKanaInput() {
        return kanaInput;
    }

    public void setKanaInput(Boolean kanaInput) {
        this.kanaInput = kanaInput;
    }

    public StudyOrder getStudyOrder() {
        return studyOrder;
    }

    public void setStudyOrder(StudyOrder studyOrder) {
        this.studyOrder = studyOrder;
    }

    public StudyTieOrder getStudyTieOrder() {
        return studyTieOrder;
    }

    public void setStudyTieOrder(StudyTieOrder studyTieOrder) {
        this.studyTieOrder = studyTieOrder;
    }

    public String getSyncedAnswers() {
        return syncedAnswers;
    }

    public void setSyncedAnswers(String syncedAnswers) {
        this.syncedAnswers = syncedAnswers;
    }

    public Boolean getOnyomiHiragana() {
        return onyomiHiragana;
    }

    public void setOnyomiHiragana(Boolean onyomiHiragana) {
        this.onyomiHiragana = onyomiHiragana;
    }

    /** Whether the on'yomi are shown in hiragana ({@link #getOnyomiHiragana()}). */
    public boolean isOnyomiInHiragana() {
        return Boolean.TRUE.equals(onyomiHiragana);
    }

    public Boolean getTopicsOvernight() {
        return topicsOvernight;
    }

    public void setTopicsOvernight(Boolean topicsOvernight) {
        this.topicsOvernight = topicsOvernight;
    }

    public Integer getTopicHour() {
        return topicHour;
    }

    public void setTopicHour(Integer topicHour) {
        this.topicHour = topicHour;
    }

    public Integer getTopicReviewCards() {
        return topicReviewCards;
    }

    public void setTopicReviewCards(Integer topicReviewCards) {
        this.topicReviewCards = topicReviewCards;
    }

    public Integer getTopicSentences() {
        return topicSentences;
    }

    public void setTopicSentences(Integer topicSentences) {
        this.topicSentences = topicSentences;
    }

    public Integer getStudyNewCards() {
        return studyNewCards;
    }

    public void setStudyNewCards(Integer studyNewCards) {
        this.studyNewCards = studyNewCards;
    }

    public Languages getLanguage() {
        return language;
    }

    public void setLanguage(Languages language) {
        this.language = language;
    }

    public String getNameOverride() {
        return nameOverride;
    }

    public void setNameOverride(String nameOverride) {
        this.nameOverride = nameOverride;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public LanguageDefaults getDefaults() {
        return defaults;
    }

    public void setDefaults(LanguageDefaults defaults) {
        this.defaults = defaults == null ? new LanguageDefaults() : defaults;
    }

    public JsonObject getLanguageSpecificData() {
        return languageSpecificData;
    }

    public void setLanguageSpecificData(JsonObject languageSpecificData) {
        this.languageSpecificData = languageSpecificData;
    }

    public CEFR getUserGrade() {
        return userGrade;
    }

    public void setUserGrade(CEFR userGrade) {
        this.userGrade = userGrade;
    }

    public String getUserGradeFineDetails() {
        return userGradeFineDetails;
    }

    public void setUserGradeFineDetails(String userGradeFineDetails) {
        this.userGradeFineDetails = userGradeFineDetails;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    /** The uuid of the model of the task, null when the task has none of its own. */
    public String getTaskModel(ModelTask task) {
        return TaskModels.get(taskModels, task);
    }

    /** Sets the model of the task, null to use {@link #getModel()}. */
    public void setTaskModel(ModelTask task, String uuid) {
        taskModels = TaskModels.set(taskModels, task, uuid);
    }

    public JsonObject getViewSettings() {
        return viewSettings;
    }

    public void setViewSettings(JsonObject viewSettings) {
        this.viewSettings = viewSettings == null ? new JsonObject() : viewSettings;
    }
}
