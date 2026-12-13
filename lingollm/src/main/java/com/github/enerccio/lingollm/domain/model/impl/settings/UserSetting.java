package com.github.enerccio.lingollm.domain.model.impl.settings;

import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.collections.TopicView;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.TaskModels;
import com.github.enerccio.lingollm.ui.lang.LanguageDefaults;
import com.github.enerccio.lingollm.ui.lang.LanguagePrompt;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.github.enerccio.llm.commons.domain.model.impl.settings.BaseUserSetting;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.Transient;

/**
 * The settings of a LingoLLM user, on top of the platform's ({@link BaseUserSetting}: default model and protocol, theme,
 * language of the interface). {@code SettingService} creates it ({@code userSettingClass} in
 * {@code services-config.xml}). Fields are extended attributes, so adding one needs no migration.
 * <p>
 * The discriminator must be the simple class name: {@code Setting} writes {@code getClass().getSimpleName()} into
 * {@code DTYPE}.
 */
@Entity
@DiscriminatorValue("UserSetting")
public class UserSetting extends BaseUserSetting {

    /**
     * The language profile the workspace was on when the user left, opened again at the next login. Null until the
     * user creates the first profile.
     */
    @ExtendedAttribute
    @Transient
    @CleanupReference(value = Policy.WEAK, target = Language.class)
    private Long lastLanguage;

    /**
     * Whether the Study tab shows a failed card again in the same session until it passes, for the decks and profiles
     * that do not say; {@code null} is yes.
     */
    @ExtendedAttribute
    @Transient
    private Boolean studyRepeatFailed;

    /** How a topic opens; {@code null} is {@link TopicView#BY_SCREEN}. */
    @ExtendedAttribute
    @Transient
    private TopicView topicView;

    /**
     * The uuids of the models of the tasks that have their own ({@link ModelTask#getKey()} to the uuid of an
     * {@code AI}), which win over the default model but not over the models of a profile ({@code ModelChooser}).
     * Injected, so its keys are stored as {@code taskModels_*} attributes of the extended content.
     */
    @ExtendedAttribute(inject = true, injectPrefix = "taskModels")
    @Transient
    private JsonObject taskModels = new JsonObject();

    private static final Gson GSON = new Gson();

    /**
     * The user's own prompts of every language they set some for, a JSON object from the name of the {@link Languages}
     * to its {@link LanguageDefaults} (only the texts that are set); a string, extended attributes are plain values.
     * They come between the prompts of a profile and the built-in ones ({@code LanguageService}).
     */
    @ExtendedAttribute
    @Transient
    private String languagePrompts;

    public Boolean getStudyRepeatFailed() {
        return studyRepeatFailed;
    }

    public void setStudyRepeatFailed(Boolean studyRepeatFailed) {
        this.studyRepeatFailed = studyRepeatFailed;
    }

    public TopicView getTopicView() {
        return topicView;
    }

    public void setTopicView(TopicView topicView) {
        this.topicView = topicView;
    }

    /**
     * @return the user's own prompts of the language, a new object every time; a prompt that is not set is null
     */
    public LanguageDefaults getLanguagePrompts(Languages language) {
        JsonObject all = allLanguagePrompts();
        JsonElement own = language == null ? null : all.get(language.name());
        LanguageDefaults prompts = own == null || !own.isJsonObject() ? null : GSON.fromJson(own, LanguageDefaults.class);
        return prompts == null ? new LanguageDefaults() : prompts;
    }

    /**
     * Keeps the user's own prompts of the language: a blank text is not kept (the built-in one is used), and a language
     * left with none is removed.
     */
    public void setLanguagePrompts(Languages language, LanguageDefaults prompts) {
        JsonObject all = allLanguagePrompts();
        JsonObject own = new JsonObject();
        if (prompts != null) {
            for (LanguagePrompt prompt : LanguagePrompt.values()) {
                String text = prompt.get(prompts);
                if (text != null && !text.isBlank()) {
                    LanguageDefaults one = new LanguageDefaults();
                    prompt.set(one, text);
                    GSON.toJsonTree(one).getAsJsonObject().entrySet().forEach(entry -> own.add(entry.getKey(), entry.getValue()));
                }
            }
        }
        if (own.isEmpty()) {
            all.remove(language.name());
        } else {
            all.add(language.name(), own);
        }
        languagePrompts = all.isEmpty() ? null : GSON.toJson(all);
    }

    private JsonObject allLanguagePrompts() {
        if (languagePrompts == null || languagePrompts.isBlank()) {
            return new JsonObject();
        }
        JsonElement parsed = JsonParser.parseString(languagePrompts);
        return parsed.isJsonObject() ? parsed.getAsJsonObject() : new JsonObject();
    }

    /** The uuid of the model of the task, null when the task uses the default model. */
    public String getTaskModel(ModelTask task) {
        return TaskModels.get(taskModels, task);
    }

    /** Sets the model of the task, null for the default model. */
    public void setTaskModel(ModelTask task, String uuid) {
        taskModels = TaskModels.set(taskModels, task, uuid);
    }

    public Long getLastLanguage() {
        return lastLanguage;
    }

    public void setLastLanguage(Long lastLanguage) {
        this.lastLanguage = lastLanguage;
    }

}
