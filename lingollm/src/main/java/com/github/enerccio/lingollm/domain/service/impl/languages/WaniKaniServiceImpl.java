package com.github.enerccio.lingollm.domain.service.impl.languages;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.WaniKaniService;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Joyo;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.KanjiDef;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.KanjiGlyph;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class WaniKaniServiceImpl implements WaniKaniService {

    private static final Logger log = LoggerFactory.getLogger(WaniKaniServiceImpl.class);

    /** The revision of the API the requests are written for. */
    private static final String REVISION = "20170710";
    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    /** A misbehaving server must not keep the synchronization going for ever. */
    private static final int MAX_PAGES = 100;

    @Autowired
    private GlyphService glyphService;

    private String apiUrl = "https://api.wanikani.com/v2";

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @Override
    @NoTx
    public SyncResult synchronize(Language language, String apiKey) throws Exception {
        if (StringUtils.isBlank(apiKey)) {
            throw new WaniKaniException("No WaniKani API key", true);
        }
        String key = apiKey.trim();

        // the characters of the kanji subjects by their id (radicals and vocabulary are not asked for)
        Map<Long, String> characters = new HashMap<>();
        for (JsonObject subject : readAll(apiUrl + "/subjects?types=kanji", key)) {
            JsonObject data = subject.getAsJsonObject("data");
            String kanji = data == null ? null : string(data.get("characters"));
            if (kanji != null) {
                characters.put(subject.get("id").getAsLong(), kanji);
            }
        }

        Joyo joyo = Joyo.getInstance();
        Map<String, SrsLevel> levels = new LinkedHashMap<>();
        int assignments = 0;
        for (JsonObject assignment : readAll(apiUrl + "/assignments?subject_types=kanji", key)) {
            JsonObject data = assignment.getAsJsonObject("data");
            if (data == null || data.get("subject_id") == null || data.get("srs_stage") == null) {
                continue;
            }
            assignments++;
            String kanji = characters.get(data.get("subject_id").getAsLong());
            if (kanji != null && joyo.isJoyo(kanji)) {
                levels.put(kanji, SrsLevel.ofStage(data.get("srs_stage").getAsInt()));
            }
        }

        Map<String, Glyph> stored = new HashMap<>();
        for (Glyph glyph : glyphService.findByNames(language, GlyphScript.KANJI, levels.keySet())) {
            stored.putIfAbsent(glyph.getName(), glyph);
        }
        List<Glyph> changed = new ArrayList<>();
        for (Map.Entry<String, SrsLevel> entry : levels.entrySet()) {
            Glyph glyph = stored.get(entry.getKey());
            if (glyph == null) {
                if (entry.getValue() == SrsLevel.NONE) {
                    // the default has no level either
                    continue;
                }
                KanjiDef def = joyo.find(entry.getKey()).orElseThrow();
                glyph = KanjiGlyph.of(def);
                glyph.setLanguage(language);
            } else if (glyph.getSrsLevel() == entry.getValue()) {
                continue;
            }
            glyph.setSrsLevel(entry.getValue());
            changed.add(glyph);
        }
        glyphService.saveAll(changed);
        log.info("WaniKani synchronization of the profile {}: {} kanji assignments, {} glyphs changed",
                language.getUuid(), assignments, changed.size());
        return new SyncResult(assignments, changed.size());
    }

    /** The objects of a collection of the API, all of its pages. */
    private List<JsonObject> readAll(String url, String key) throws WaniKaniException {
        List<JsonObject> objects = new ArrayList<>();
        String next = url;
        for (int page = 0; next != null; page++) {
            if (page >= MAX_PAGES) {
                throw new WaniKaniException("WaniKani returned too many pages for " + url, false);
            }
            JsonObject collection = get(next, key);
            JsonElement data = collection.get("data");
            if (data != null && data.isJsonArray()) {
                for (JsonElement object : data.getAsJsonArray()) {
                    if (object.isJsonObject()) {
                        objects.add(object.getAsJsonObject());
                    }
                }
            }
            JsonObject pages = collection.getAsJsonObject("pages");
            next = pages == null ? null : string(pages.get("next_url"));
        }
        return objects;
    }

    private JsonObject get(String url, String key) throws WaniKaniException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(TIMEOUT)
                .header("Authorization", "Bearer " + key)
                .header("Wanikani-Revision", REVISION)
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> response;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new WaniKaniException("WaniKani could not be reached: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new WaniKaniException("The synchronization was interrupted", e);
        }
        if (response.statusCode() == 401 || response.statusCode() == 403) {
            throw new WaniKaniException("WaniKani refused the API key", true);
        }
        if (response.statusCode() != 200) {
            throw new WaniKaniException("WaniKani answered " + response.statusCode(), false);
        }
        try {
            return JsonParser.parseString(response.body()).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new WaniKaniException("WaniKani answered with something else than JSON", e);
        }
    }

    private static String string(JsonElement element) {
        return element == null || element.isJsonNull() ? null : StringUtils.trimToNull(element.getAsString());
    }

    /** The base URL of the API, {@code https://api.wanikani.com/v2} (tests point it to a fake server). */
    public void setApiUrl(String apiUrl) {
        this.apiUrl = StringUtils.removeEnd(apiUrl, "/");
    }

    public String getApiUrl() {
        return apiUrl;
    }
}
