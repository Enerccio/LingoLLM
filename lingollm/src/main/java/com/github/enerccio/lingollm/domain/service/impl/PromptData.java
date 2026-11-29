package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.llm.commons.domain.templates.TemplateData;

import java.util.Map;

/**
 * The variables of one of LingoLLM's prompts for the platform's {@code TemplateService}: a map of names to values (lists
 * and maps inside are read by Handlebars as usual). A name that is not in the map falls back to the platform's macros.
 */
public class PromptData extends TemplateData {

    private final Map<String, ?> values;

    public PromptData(Map<String, ?> values) {
        this.values = values == null ? Map.of() : values;
    }

    @Override
    public boolean hasProperty(String name) {
        return values.containsKey(name) || super.hasProperty(name);
    }

    @Override
    public Object resolveProperty(String name) {
        return values.containsKey(name) ? values.get(name) : super.resolveProperty(name);
    }
}
