package com.github.enerccio.lingollm.api;

import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.llm.commons.api.ApiDispatcher;
import com.github.enerccio.llm.commons.api.ApiRequest;
import com.github.enerccio.llm.commons.api.ApiResponse;
import com.github.enerccio.llm.commons.domain.security.model.ApiScope;
import com.github.enerccio.llm.commons.domain.security.service.ApiKeyService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The platform's HTTP API answers in LingoLLM with a key made in the settings (API keys). */
class ApiTest extends LingoLLMTestBase {

    @Autowired
    private ApiDispatcher dispatcher;

    @Autowired
    private ApiKeyService apiKeyService;

    private ApiResponse call(String token, String path) {
        return dispatcher.handle(new ApiRequest("GET", ApiDispatcher.PREFIX + path, Map.of(),
                token == null ? null : "Bearer " + token, null));
    }

    @Test
    void aKeyReadsTheVersionAndTheUser() throws Exception {
        loginAdmin();
        String token = apiKeyService.create("test", List.of(ApiScope.READ), null).token();
        assertThat(call(null, "/version").status()).isEqualTo(401);
        ApiResponse version = call(token, "/version");
        assertThat(version.status()).isEqualTo(200);
        assertThat(version.bodyText()).contains("LingoLLM");
        assertThat(call(token, "/me").status()).isEqualTo(200);
    }
}
