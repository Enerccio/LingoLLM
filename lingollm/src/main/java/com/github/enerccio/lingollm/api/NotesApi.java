package com.github.enerccio.lingollm.api;

import com.github.enerccio.lingollm.domain.collections.NoteCategory;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.UserNote;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.UserNoteService;
import com.github.enerccio.llm.commons.api.ApiException;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The notes of a language profile over the HTTP API ({@link NotesApiRoute}): what the Notes tab does. A note is a JSON
 * object:
 * <ul>
 *     <li>{@code uuid}, {@code created}, {@code modified} (ISO instants): read only;</li>
 *     <li>{@code title} (required, at most 255 characters), {@code category} (a {@link NoteCategory} constant,
 *     {@code OTHER} when not given), {@code text} (Markdown) and {@code forLessonPlanner} (whether the model gets the
 *     note when it writes a lesson).</li>
 * </ul>
 * A change sends only the fields it changes; {@code null} clears {@code text}. An unknown field or a wrong value is a
 * 400; a note of another profile is a 404.
 */
public class NotesApi {

    /** The fields a client may write. */
    static final Set<String> WRITABLE = Set.of("title", "category", "text", "forLessonPlanner");

    /** The fields a client may only read (sent back unchanged they are accepted). */
    static final Set<String> READ_ONLY = Set.of("uuid", "created", "modified");

    /** The longest title (the column). */
    static final int MAX_TITLE = 255;

    /** Only the descriptions of the fields, for the routes. */
    static final Map<String, String> FIELDS = Map.of(
            "title", "the title (required, at most " + MAX_TITLE + " characters)",
            "category", "GRAMMAR, WORDS or OTHER (the default)",
            "text", "the text, Markdown",
            "forLessonPlanner", "whether the model gets the note when it writes a lesson (false by default)");

    @Autowired
    private LanguageService languageService;

    @Autowired
    private UserNoteService noteService;

    /** The notes of the profile, the newest change first; only those of the category when it is given. */
    public JsonArray list(String profileUuid, String category) throws Exception {
        Language profile = profile(profileUuid);
        NoteCategory only = category == null ? null : category(category);
        JsonArray notes = new JsonArray();
        for (UserNote note : noteService.findNewestFirst(profile)) {
            if (only == null || note.getCategory() == only) {
                notes.add(toJson(note));
            }
        }
        return notes;
    }

    /** One note of the profile. */
    public JsonObject get(String profileUuid, String noteUuid) throws Exception {
        return toJson(find(profile(profileUuid), noteUuid));
    }

    /** Writes a note in the profile: {@code title} is required. */
    public JsonObject create(String profileUuid, byte[] body) throws Exception {
        Language profile = profile(profileUuid);
        JsonObject json = LanguageProfilesApi.parse(body);
        if (!json.has("title")) {
            throw new IllegalArgumentException("title is required");
        }
        UserNote note = new UserNote();
        note.setLanguage(profile);
        apply(note, json);
        return toJson(noteService.save(note));
    }

    /** Changes the fields of the note the body names. */
    public JsonObject update(String profileUuid, String noteUuid, byte[] body) throws Exception {
        UserNote note = find(profile(profileUuid), noteUuid);
        apply(note, LanguageProfilesApi.parse(body));
        return toJson(noteService.save(note));
    }

    /** Deletes the note (to the trash). */
    public JsonObject delete(String profileUuid, String noteUuid) throws Exception {
        UserNote note = find(profile(profileUuid), noteUuid);
        noteService.delete(note, false);
        JsonObject answer = new JsonObject();
        answer.addProperty("uuid", note.getUuid());
        answer.addProperty("deleted", true);
        return answer;
    }

    /** Checks every field first, then sets them, so a wrong one changes nothing. */
    private void apply(UserNote note, JsonObject json) {
        for (String field : json.keySet()) {
            if (!WRITABLE.contains(field) && !READ_ONLY.contains(field)) {
                throw new IllegalArgumentException("Unknown field: " + field);
            }
        }
        if (json.has("uuid") && note.getUuid() != null
                && !Objects.equals(LanguageProfilesApi.string(json.get("uuid"), "uuid"), note.getUuid())) {
            throw new IllegalArgumentException("uuid can't change");
        }
        String title = json.has("title") ? StringUtils.trimToNull(LanguageProfilesApi.string(json.get("title"), "title"))
                : note.getTitle();
        if (title == null) {
            throw new IllegalArgumentException("title can't be empty");
        }
        if (title.length() > MAX_TITLE) {
            throw new IllegalArgumentException("title can have at most " + MAX_TITLE + " characters");
        }
        NoteCategory category = note.getCategory();
        if (json.has("category")) {
            String name = LanguageProfilesApi.string(json.get("category"), "category");
            category = name == null ? NoteCategory.OTHER : category(name);
        }
        String text = json.has("text") ? StringUtils.trimToNull(LanguageProfilesApi.string(json.get("text"), "text"))
                : note.getText();
        boolean forLessonPlanner = note.isForLessonPlanner();
        if (json.has("forLessonPlanner")) {
            Boolean value = LanguageProfilesApi.bool(json.get("forLessonPlanner"), "forLessonPlanner");
            forLessonPlanner = Boolean.TRUE.equals(value);
        }

        note.setTitle(title);
        note.setCategory(category);
        note.setText(text);
        note.setForLessonPlanner(forLessonPlanner);
    }

    private static NoteCategory category(String name) {
        try {
            return NoteCategory.valueOf(name);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("No such category: " + name);
        }
    }

    private Language profile(String uuid) throws Exception {
        Language profile = StringUtils.isBlank(uuid) ? null : languageService.findForUser(uuid);
        if (profile == null || profile.isDeleted()) {
            throw new ApiException(404, "No such language profile");
        }
        return profile;
    }

    /** The note of the profile, a 404 for a note of another profile (or user) or a deleted one. */
    private UserNote find(Language profile, String uuid) throws Exception {
        UserNote note = StringUtils.isBlank(uuid) ? null : noteService.findForUser(uuid);
        if (note == null || note.isDeleted() || note.getLanguage() == null
                || !Objects.equals(note.getLanguage().getId(), profile.getId())) {
            throw new ApiException(404, "No such note");
        }
        return note;
    }

    /** The note as the API gives it. */
    static JsonObject toJson(UserNote note) {
        JsonObject json = new JsonObject();
        json.addProperty("uuid", note.getUuid());
        json.addProperty("title", note.getTitle());
        json.addProperty("category", note.getCategory() == null ? NoteCategory.OTHER.name() : note.getCategory().name());
        json.addProperty("text", note.getText());
        json.addProperty("forLessonPlanner", note.isForLessonPlanner());
        json.addProperty("created", LanguageProfilesApi.instant(note.getCreation()));
        json.addProperty("modified", LanguageProfilesApi.instant(note.getModification()));
        return json;
    }
}
