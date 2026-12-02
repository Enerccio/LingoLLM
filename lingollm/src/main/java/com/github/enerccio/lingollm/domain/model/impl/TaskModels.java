package com.github.enerccio.lingollm.domain.model.impl;

import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * The models of the tasks of a profile or of the user's settings: an injected JSON object from {@link ModelTask#getKey()}
 * to the identifier of a model (the uuid of an {@code AI}). A task without a model has no key.
 */
public final class TaskModels {

    private TaskModels() {
    }

    /** The model of the task in the object, null for none. */
    public static String get(JsonObject models, ModelTask task) {
        if (models == null || task == null) {
            return null;
        }
        JsonElement value = models.get(task.getKey());
        return value == null || !value.isJsonPrimitive() ? null : value.getAsString();
    }

    /** Sets (or with null removes) the model of the task; returns the object, a new one when there was none. */
    public static JsonObject set(JsonObject models, ModelTask task, String uuid) {
        JsonObject target = models == null ? new JsonObject() : models;
        if (uuid == null || uuid.isBlank()) {
            target.remove(task.getKey());
        } else {
            target.addProperty(task.getKey(), uuid);
        }
        return target;
    }
}
