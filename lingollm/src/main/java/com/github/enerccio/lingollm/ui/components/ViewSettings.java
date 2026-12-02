package com.github.enerccio.lingollm.ui.components;

import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridSortOrder;
import com.vaadin.flow.data.provider.SortDirection;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * How a view of a language profile was left (its filters, sorting, selected tab...), kept in the profile
 * ({@link Language#getViewSettings()}) under the key of the view, so the view opens again as it was left. The view binds
 * its controls, then calls {@link #restore()} once they are built: each control gets the stored value, and from then on
 * every change is stored at once. A stored value that no longer fits (an option that is gone) is skipped.
 */
@Configurable
public class ViewSettings {

    private static final Logger log = LoggerFactory.getLogger(ViewSettings.class);

    @Autowired
    private LanguageService languageService;

    private final Supplier<Language> profile;
    private final String key;
    private final List<Runnable> restorers = new ArrayList<>();
    private JsonObject values = new JsonObject();
    private boolean restoring;

    /**
     * @param profile gives the profile the view shows
     * @param key     the name of the view in the profile ({@code words}, {@code writing.kanji}...)
     */
    public ViewSettings(Supplier<Language> profile, String key) {
        this.profile = profile;
        this.key = key;
    }

    /** A text field. */
    public ViewSettings text(String name, HasValue<?, String> field) {
        return value(name, field, value -> value == null || value.isEmpty() ? null : new JsonPrimitive(value),
                JsonElement::getAsString);
    }

    /** A check box. */
    public ViewSettings bool(String name, HasValue<?, Boolean> field) {
        return value(name, field, value -> value == null ? null : new JsonPrimitive(value), JsonElement::getAsBoolean);
    }

    /** A choice of an enum, stored by the name of the constant. */
    public <E extends Enum<E>> ViewSettings choice(String name, HasValue<?, E> field, Class<E> type) {
        return value(name, field, value -> value == null ? null : new JsonPrimitive(value.name()),
                json -> Enum.valueOf(type, json.getAsString()));
    }

    /** A choice of a number. */
    public ViewSettings integer(String name, HasValue<?, Integer> field) {
        return value(name, field, value -> value == null ? null : new JsonPrimitive(value), JsonElement::getAsInt);
    }

    /**
     * A control of any value.
     *
     * @param write the value as JSON, null for none
     * @param read  the value of the JSON; it may throw when the JSON no longer fits
     */
    public <T> ViewSettings value(String name, HasValue<?, T> field, Function<T, JsonElement> write,
                                  Function<JsonElement, T> read) {
        restorers.add(() -> {
            JsonElement stored = values.get(name);
            if (stored != null && !stored.isJsonNull()) {
                field.setValue(read.apply(stored));
            }
        });
        field.addValueChangeListener(event -> changed(name, write.apply(event.getValue())));
        return this;
    }

    /**
     * The sort order of a grid: the columns by their key (columns without a key are not kept) and their direction.
     */
    public <T> ViewSettings sort(String name, Grid<T> grid) {
        restorers.add(() -> {
            JsonElement stored = values.get(name);
            if (stored == null || !stored.isJsonArray()) {
                return;
            }
            List<GridSortOrder<T>> order = new ArrayList<>();
            for (JsonElement element : stored.getAsJsonArray()) {
                JsonObject sorted = element.getAsJsonObject();
                Grid.Column<T> column = grid.getColumnByKey(sorted.get("column").getAsString());
                if (column != null && column.isSortable()) {
                    order.add(new GridSortOrder<>(column, SortDirection.valueOf(sorted.get("direction").getAsString())));
                }
            }
            if (!order.isEmpty()) {
                grid.sort(order);
            }
        });
        grid.addSortListener(event -> {
            JsonArray order = new JsonArray();
            for (GridSortOrder<T> sorted : event.getSortOrder()) {
                if (sorted.getSorted().getKey() != null) {
                    JsonObject element = new JsonObject();
                    element.addProperty("column", sorted.getSorted().getKey());
                    element.addProperty("direction", sorted.getDirection().name());
                    order.add(element);
                }
            }
            changed(name, order.isEmpty() ? null : order);
        });
        return this;
    }

    /**
     * Something the view keeps itself (e.g. the selected tab): {@code apply} gets the stored value on
     * {@link #restore()}, the view calls {@link #changed} when it changes.
     */
    public ViewSettings custom(String name, Consumer<JsonElement> apply) {
        restorers.add(() -> {
            JsonElement stored = values.get(name);
            if (stored != null && !stored.isJsonNull()) {
                apply.accept(stored);
            }
        });
        return this;
    }

    /** Gives every bound control its stored value; changes made meanwhile are not stored again. */
    public void restore() {
        Language language = profile.get();
        JsonElement stored = language == null || language.getViewSettings() == null ? null
                : language.getViewSettings().get(key);
        values = stored != null && stored.isJsonObject() ? stored.getAsJsonObject().deepCopy() : new JsonObject();
        restoring = true;
        try {
            for (Runnable restorer : restorers) {
                try {
                    restorer.run();
                } catch (RuntimeException e) {
                    log.debug("A stored setting of the view {} no longer fits, it is skipped", key, e);
                }
            }
        } finally {
            restoring = false;
        }
    }

    /** Whether {@link #restore()} is giving the controls their values, so the view can skip work until it is done. */
    public boolean isRestoring() {
        return restoring;
    }

    /** Stores a changed value of the view, null removes it; nothing is stored while restoring. */
    public void changed(String name, JsonElement value) {
        if (restoring) {
            return;
        }
        JsonElement old = values.get(name);
        if (value == null || value.isJsonNull()) {
            if (old == null) {
                return;
            }
            values.remove(name);
        } else {
            if (value.equals(old)) {
                return;
            }
            values.add(name, value);
        }
        Language language = profile.get();
        if (language == null || language.getId() == null) {
            return;
        }
        try {
            languageService.saveViewSettings(language, key, values.size() == 0 ? null : values);
        } catch (Exception e) {
            log.warn("The settings of the view {} could not be stored", key, e);
        }
    }

    /** Only for the tests: the stored values. */
    public JsonObject values() {
        return values;
    }
}
