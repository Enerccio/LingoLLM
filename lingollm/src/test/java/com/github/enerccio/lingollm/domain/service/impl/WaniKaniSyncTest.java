package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.WaniKaniService;
import com.github.enerccio.lingollm.domain.service.WaniKaniService.SyncResult;
import com.github.enerccio.lingollm.domain.service.WaniKaniService.WaniKaniException;
import com.github.enerccio.lingollm.domain.service.impl.languages.WaniKaniServiceImpl;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Joyo;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.KanjiGlyph;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The SRS levels of kanji come over from WaniKani: a fake API answers the subjects and assignments in two pages each.
 */
class WaniKaniSyncTest extends LingoLLMTestBase {

    private static final String KEY = "test-key";

    @Autowired
    private WaniKaniService waniKaniService;

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private LanguageService languageService;

    private HttpServer server;
    private String base;
    private String originalUrl;
    private final Map<String, String> pages = new ConcurrentHashMap<>();
    private Language language;

    @BeforeEach
    void setUp() throws Exception {
        login();
        Language l = new Language();
        l.setLanguage(Languages.JAPANESE);
        language = languageService.save(l);

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::answer);
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort() + "/v2";
        WaniKaniServiceImpl impl = (WaniKaniServiceImpl) waniKaniService;
        originalUrl = impl.getApiUrl();
        impl.setApiUrl(base);
    }

    @AfterEach
    void tearDown() {
        ((WaniKaniServiceImpl) waniKaniService).setApiUrl(originalUrl);
        server.stop(0);
    }

    private void answer(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().toString().substring("/v2".length());
        String body = pages.get(path);
        int status = 200;
        if (!("Bearer " + KEY).equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
            status = 401;
            body = "{\"error\":\"Unauthorized\",\"code\":401}";
        } else if (body == null) {
            status = 404;
            body = "{}";
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private String collection(String next, String data) {
        return "{\"object\":\"collection\",\"pages\":{\"next_url\":" + (next == null ? "null" : "\"" + base + next + "\"")
                + "},\"data\":[" + data + "]}";
    }

    private static String subject(long id, String characters) {
        return "{\"id\":" + id + ",\"object\":\"kanji\",\"data\":{\"characters\":\"" + characters + "\"}}";
    }

    private static String assignment(long subject, int stage) {
        return "{\"id\":" + (1000 + subject) + ",\"object\":\"assignment\",\"data\":{\"subject_id\":" + subject
                + ",\"subject_type\":\"kanji\",\"srs_stage\":" + stage + "}}";
    }

    @Test
    void takesTheLevelsOfTheJoyoKanjiOver() throws Exception {
        pages.put("/subjects?types=kanji", collection("/subjects?types=kanji&page_after_id=2",
                subject(1, "日") + "," + subject(2, "月")));
        pages.put("/subjects?types=kanji&page_after_id=2", collection(null,
                subject(3, "火") + "," + subject(4, "々") + "," + subject(5, "水")));
        pages.put("/assignments?subject_types=kanji", collection("/assignments?subject_types=kanji&page_after_id=3",
                assignment(1, 9) + "," + assignment(2, 5)));
        pages.put("/assignments?subject_types=kanji&page_after_id=3", collection(null,
                assignment(3, 0) + "," + assignment(4, 9) + "," + assignment(5, 3)));
        // 水 has a level of its own already, changed by hand
        Glyph water = KanjiGlyph.of(Joyo.getInstance().find("水").orElseThrow());
        water.setLanguage(language);
        water.setSrsLevel(SrsLevel.MASTER);
        KanjiGlyph.setWords(water, List.of("水曜日"));
        glyphService.save(water);

        SyncResult result = waniKaniService.synchronize(language, KEY);

        // 々 is no Jōyō kanji, 火 is not learned (as its default): not stored
        assertThat(result.assignments()).isEqualTo(5);
        assertThat(result.updated()).isEqualTo(3);
        assertThat(glyphService.findAllForUser(language, GlyphScript.KANJI))
                .extracting(Glyph::getName, Glyph::getSrsLevel)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("日", SrsLevel.BURNED),
                        org.assertj.core.groups.Tuple.tuple("月", SrsLevel.GURU_1),
                        org.assertj.core.groups.Tuple.tuple("水", SrsLevel.APPRENTICE_3));
        Glyph storedWater = glyphService.findByNames(language, GlyphScript.KANJI, List.of("水")).getFirst();
        assertThat(KanjiGlyph.getWords(storedWater)).containsExactly("水曜日");
        assertThat(glyphService.burned(language, GlyphScript.KANJI)).containsExactly("日");

        // nothing changed on WaniKani: nothing is written again
        assertThat(waniKaniService.synchronize(language, KEY).updated()).isZero();
    }

    @Test
    void aRefusedKeyIsSaidSo() {
        pages.put("/subjects?types=kanji", collection(null, ""));

        assertThatThrownBy(() -> waniKaniService.synchronize(language, "wrong"))
                .isInstanceOfSatisfying(WaniKaniException.class, e -> assertThat(e.isUnauthorized()).isTrue());
    }
}
