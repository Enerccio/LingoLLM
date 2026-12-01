package com.github.enerccio.lingollm.domain.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.AopTestUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The schema of a test every language asks the model for stays small enough for strict structured outputs: no
 * optional property (the Anthropic API rejected the Czech test with an optional {@code metadata} in every text as a
 * grammar too large).
 */
class TestSchemaTest extends LingoLLMTestBase {

    @Autowired
    private List<LanguageDefinitionService> languages;

    @Test
    void aTestOfAnyLanguageHasNoOptionalProperty() {
        assertThat(languages).hasSizeGreaterThanOrEqualTo(3);
        for (LanguageDefinitionService language : languages) {
            BaseLanguageDefinitionService service = AopTestUtils.getUltimateTargetObject(language);
            JsonNode schema = service.allKindsSchema();
            List<String> optional = new ArrayList<>();
            collectOptional(schema, "", optional);
            assertThat(optional).as(service.getLanguage().name()).isEmpty();
            assertThat(schema.toString()).as(service.getLanguage().name()).doesNotContain("\"metadata\"");
        }
    }

    private static void collectOptional(JsonNode node, String path, List<String> optional) {
        if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                collectOptional(node.get(i), path + "/" + i, optional);
            }
            return;
        }
        if (!node.isObject()) {
            return;
        }
        JsonNode properties = node.get("properties");
        if (properties != null && properties.isObject()) {
            Set<String> required = new HashSet<>();
            node.path("required").forEach(name -> required.add(name.asText()));
            properties.fieldNames().forEachRemaining(name -> {
                if (!required.contains(name)) {
                    optional.add(path + "/properties/" + name);
                }
            });
        }
        node.properties().forEach(entry -> collectOptional(entry.getValue(), path + "/" + entry.getKey(), optional));
    }
}
