package com.github.enerccio.lingollm.domain.service.impl.languages;

import com.github.enerccio.lingollm.domain.webhook.LingoLLMWebhookEvents;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JapaneseSettings;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.service.ReviewRecordService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.dto.OutsideReview;
import com.github.enerccio.lingollm.domain.service.impl.languages.OutsidePractice.Pending;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.WaniKaniService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JapaneseWord;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JlptWords;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.WordDef;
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
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

public class WaniKaniServiceImpl implements WaniKaniService {

    private static final Logger log = LoggerFactory.getLogger(WaniKaniServiceImpl.class);

    /** The revision of the API the requests are written for. */
    private static final String REVISION = "20170710";
    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    /** A misbehaving server must not keep the synchronization going for ever. */
    private static final int MAX_PAGES = 100;
    /** How many subject ids one request asks for (the ids are in the URL). */
    private static final int IDS_PER_REQUEST = 500;

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private WordService wordService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private ReviewRecordService reviewRecordService;

    @Autowired
    private LingoLLMWebhookEvents webhookEvents;

    @Autowired
    private StatisticsService statisticsService;

    /** WaniKani's running counts of the answers to a subject (meaning and reading together) and when they changed. */
    record Statistic(long right, long wrong, Date updated) {
    }

    private String apiUrl = "https://api.wanikani.com/v2";

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @Override
    @NoTx
    public SyncResult synchronize(Language language, String apiKey, SyncProgress progress) throws Exception {
        ReentrantLock lock = OutsidePractice.lock("wanikani", language.getId());
        lock.lockInterruptibly();
        try {
            SyncResult result = synchronizeLocked(language, apiKey, progress);
            webhookEvents.practiceSynced(language, "WaniKani", result.practice(), result.updated() + result.wordsUpdated());
            return result;
        } finally {
            lock.unlock();
        }
    }

    private SyncResult synchronizeLocked(Language language, String apiKey, SyncProgress progress) throws Exception {
        if (StringUtils.isBlank(apiKey)) {
            throw new WaniKaniException("No WaniKani API key", true);
        }
        String key = apiKey.trim();
        Language profile = language.getId() == null ? null : languageService.find(language.getId());
        boolean recording = JapaneseSettings.getPracticeSince(profile, JapaneseSettings.WANIKANI_PRACTICE_SINCE)
                .isPresent();
        Map<Long, Statistic> statistics = readStatistics(key, progress);
        List<OutsideReview> practice = new ArrayList<>();
        int[] kanji = synchronizeKanji(language, key, statistics, recording, practice, progress);
        int[] words = synchronizeVocabulary(language, key, statistics, recording, practice, progress);
        int recorded = reviewRecordService.recordOutside(language, ReviewSource.WANIKANI, practice);
        if (!recording) {
            startRecording(language);
        }
        log.info("WaniKani synchronization of the profile {}: {} kanji assignments, {} glyphs changed, {} vocabulary"
                + " assignments, {} words changed, {} answers recorded", language.getUuid(), kanji[0], kanji[1],
                words[0], words[1], recorded);
        return new SyncResult(kanji[0], kanji[1], words[0], words[1], recorded);
    }

    /** Marks the profile: from now on the answers given on WaniKani are recorded (this time they were only kept). */
    private void startRecording(Language language) throws Exception {
        Language profile = language.getId() == null ? null : languageService.find(language.getId());
        if (profile == null) {
            return;
        }
        Instant now = statisticsService.getClock().instant();
        JapaneseSettings.setPracticeSince(profile, JapaneseSettings.WANIKANI_PRACTICE_SINCE, now);
        languageService.save(profile);
        JapaneseSettings.setPracticeSince(language, JapaneseSettings.WANIKANI_PRACTICE_SINCE, now);
    }

    /** The review statistics of the kanji and vocabulary of the account, by the id of their subject. */
    private Map<Long, Statistic> readStatistics(String key, SyncProgress progress) throws WaniKaniException {
        Map<Long, Statistic> statistics = new HashMap<>();
        for (JsonObject statistic : readAll(apiUrl + "/review_statistics?subject_types=kanji,vocabulary,kana_vocabulary",
                key, SyncStep.REVIEW_STATISTICS, 0, progress)) {
            JsonObject data = statistic.getAsJsonObject("data");
            if (data == null || data.get("subject_id") == null) {
                continue;
            }
            long right = count(data, "meaning_correct") + count(data, "reading_correct");
            long wrong = count(data, "meaning_incorrect") + count(data, "reading_incorrect");
            statistics.put(data.get("subject_id").getAsLong(), new Statistic(right, wrong,
                    date(statistic.get("data_updated_at"))));
        }
        return statistics;
    }

    private static long count(JsonObject data, String field) {
        JsonElement value = data.get(field);
        return value == null || !value.isJsonPrimitive() ? 0 : Math.max(0, value.getAsLong());
    }

    private static Date date(JsonElement value) {
        String text = string(value);
        if (text == null) {
            return null;
        }
        try {
            return Date.from(Instant.parse(text));
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /**
     * Keeps WaniKani's counts of an item that has a review statistic: the answers since the last synchronization are
     * added to {@code pending} as those of the item at {@code index} (when recording).
     *
     * @return whether the counts changed (the item has to be stored)
     */
    private static boolean keepCounts(JsonObject details, Statistic statistic, boolean recording, int index,
                                      SrsLevel before, SrsLevel after, List<Pending> pending) {
        if (statistic == null) {
            return false;
        }
        long[] old = OutsidePractice.waniKaniCounts(details);
        if (old != null && old[0] == statistic.right() && old[1] == statistic.wrong()) {
            return false;
        }
        if (recording) {
            Pending answers = OutsidePractice.waniKaniAnswers(index, old, statistic.right(), statistic.wrong(), before,
                    after, statistic.updated());
            if (answers != null) {
                pending.add(answers);
            }
        }
        OutsidePractice.setWaniKaniCounts(details, statistic.right(), statistic.wrong());
        return true;
    }

    /** The levels of the Jōyō kanji: how many kanji assignments there are and how many glyphs changed. */
    private int[] synchronizeKanji(Language language, String key, Map<Long, Statistic> statistics, boolean recording,
                                   List<OutsideReview> practice, SyncProgress progress) throws Exception {
        // the characters of the kanji subjects by their id (radicals and vocabulary are not asked for)
        Map<Long, String> characters = new HashMap<>();
        // WaniKani's order of the kanji, for sorting the Writing tab
        Map<String, Integer> order = new HashMap<>();
        for (JsonObject subject : readAll(apiUrl + "/subjects?types=kanji", key, SyncStep.KANJI_SUBJECTS, 0,
                progress)) {
            JsonObject data = subject.getAsJsonObject("data");
            String kanji = data == null ? null : string(data.get("characters"));
            if (kanji != null) {
                characters.put(subject.get("id").getAsLong(), kanji);
                order.putIfAbsent(kanji, orderOf(data));
            }
        }
        saveKanjiOrder(language, order);

        Joyo joyo = Joyo.getInstance();
        Map<String, SrsLevel> levels = new LinkedHashMap<>();
        Map<String, Long> subjects = new HashMap<>();
        int assignments = 0;
        for (JsonObject assignment : readAll(apiUrl + "/assignments?subject_types=kanji", key,
                SyncStep.KANJI_ASSIGNMENTS, 0, progress)) {
            JsonObject data = assignment.getAsJsonObject("data");
            if (data == null || data.get("subject_id") == null || data.get("srs_stage") == null) {
                continue;
            }
            assignments++;
            String kanji = characters.get(data.get("subject_id").getAsLong());
            if (kanji != null && joyo.isJoyo(kanji)) {
                levels.put(kanji, SrsLevel.ofStage(data.get("srs_stage").getAsInt()));
                subjects.put(kanji, data.get("subject_id").getAsLong());
            }
        }

        Map<String, Glyph> stored = new HashMap<>();
        for (Glyph glyph : glyphService.findByNames(language, GlyphScript.KANJI, levels.keySet())) {
            stored.putIfAbsent(glyph.getName(), glyph);
        }
        List<Glyph> changed = new ArrayList<>();
        List<Pending> pending = new ArrayList<>();
        for (Map.Entry<String, SrsLevel> entry : levels.entrySet()) {
            SrsLevel level = entry.getValue();
            Statistic statistic = statistics.get(subjects.get(entry.getKey()));
            Glyph glyph = stored.get(entry.getKey());
            if (glyph == null) {
                if (level == SrsLevel.NONE && (statistic == null || statistic.right() + statistic.wrong() == 0)) {
                    // the default has no level either
                    continue;
                }
                KanjiDef def = joyo.find(entry.getKey()).orElseThrow();
                glyph = KanjiGlyph.of(def);
                glyph.setLanguage(language);
            }
            SrsLevel before = glyph.getSrsLevel() == null ? SrsLevel.NONE : glyph.getSrsLevel();
            boolean dirty = !glyph.isStored() || before != level;
            dirty |= keepCounts(glyph.getDetails(), statistic, recording, changed.size(), before, level, pending);
            if (dirty) {
                glyph.setSrsLevel(level);
                changed.add(glyph);
            }
        }
        progress.onProgress(SyncStep.KANJI_SAVING, changed.size());
        practice.addAll(OutsidePractice.reviews(pending, glyphService.saveAll(changed)));
        return new int[]{assignments, changed.size()};
    }

    /** The place of a subject in WaniKani's order, {@code JapaneseWord.wanikaniOrder}. */
    private static int orderOf(JsonObject data) {
        JsonElement level = data.get("level");
        JsonElement position = data.get("lesson_position");
        return JapaneseWord.wanikaniOrder(level == null || !level.isJsonPrimitive() ? 99 : level.getAsInt(),
                position == null || !position.isJsonPrimitive() ? 0 : position.getAsInt());
    }

    /** Keeps WaniKani's order of the kanji in the profile, when it changed. */
    private void saveKanjiOrder(Language language, Map<String, Integer> order) throws Exception {
        if (order.isEmpty() || language == null || language.getId() == null) {
            return;
        }
        List<String> kanji = order.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().thenComparing(Map.Entry.comparingByKey()))
                .map(Map.Entry::getKey).toList();
        Language profile = languageService.find(language.getId());
        if (profile == null) {
            return;
        }
        JsonElement stored = profile.getLanguageSpecificData().get(JapaneseSettings.WANIKANI_KANJI_ORDER);
        if (stored != null && stored.isJsonPrimitive() && stored.getAsString().equals(String.join("", kanji))) {
            return;
        }
        JapaneseSettings.setWaniKaniKanjiOrder(profile, kanji);
        languageService.save(profile);
        JapaneseSettings.setWaniKaniKanjiOrder(language, kanji);
    }

    /**
     * The levels of the vocabulary (also the kana-only one): how many vocabulary assignments there are and how many words
     * changed. Only the subjects with an assignment are read, by their ids.
     */
    private int[] synchronizeVocabulary(Language language, String key, Map<Long, Statistic> statistics,
                                        boolean recording, List<OutsideReview> practice, SyncProgress progress)
            throws Exception {
        Map<Long, SrsLevel> levels = new LinkedHashMap<>();
        for (JsonObject assignment : readAll(apiUrl + "/assignments?subject_types=vocabulary,kana_vocabulary", key,
                SyncStep.VOCABULARY_ASSIGNMENTS, 0, progress)) {
            JsonObject data = assignment.getAsJsonObject("data");
            if (data == null || data.get("subject_id") == null || data.get("srs_stage") == null) {
                continue;
            }
            levels.put(data.get("subject_id").getAsLong(), SrsLevel.ofStage(data.get("srs_stage").getAsInt()));
        }

        // the word of every subject (from the JLPT lists, else made from the subject) with its level, by the key
        Map<String, Word> words = new LinkedHashMap<>();
        Map<String, SrsLevel> wordLevels = new HashMap<>();
        Map<String, Statistic> wordStatistics = new HashMap<>();
        List<Long> ids = new ArrayList<>(levels.keySet());
        progress.onProgress(SyncStep.VOCABULARY_SUBJECTS, 0);
        for (int from = 0; from < ids.size(); from += IDS_PER_REQUEST) {
            String chunk = ids.subList(from, Math.min(ids.size(), from + IDS_PER_REQUEST)).stream()
                    .map(String::valueOf).collect(Collectors.joining(","));
            for (JsonObject subject : readAll(apiUrl + "/subjects?ids=" + chunk, key, SyncStep.VOCABULARY_SUBJECTS,
                    from, progress)) {
                SrsLevel level = levels.get(subject.get("id").getAsLong());
                Word word = level == null ? null : word(subject.getAsJsonObject("data"));
                if (word != null) {
                    JapaneseWord.setWaniKani(word, orderOf(subject.getAsJsonObject("data")));
                    words.put(word.getKey(), word);
                    wordLevels.put(word.getKey(), level);
                    Statistic statistic = statistics.get(subject.get("id").getAsLong());
                    if (statistic != null) {
                        wordStatistics.put(word.getKey(), statistic);
                    }
                }
            }
        }

        Map<String, Word> stored = new HashMap<>();
        Set<String> names = new LinkedHashSet<>();
        words.values().forEach(word -> names.add(word.getName()));
        for (Word word : wordService.findByNames(language, names)) {
            stored.putIfAbsent(word.getKey(), word);
        }
        List<Word> changed = new ArrayList<>();
        List<Pending> pending = new ArrayList<>();
        for (Word candidate : words.values()) {
            SrsLevel level = wordLevels.get(candidate.getKey());
            Statistic statistic = wordStatistics.get(candidate.getKey());
            Word word = stored.get(candidate.getKey());
            if (word == null) {
                if (level == SrsLevel.NONE && (statistic == null || statistic.right() + statistic.wrong() == 0)) {
                    // not learned yet: as the default, or nothing to keep for a word the lists do not have
                    continue;
                }
                word = candidate;
                word.setLanguage(language);
            }
            SrsLevel before = word.getSrsLevel() == null ? SrsLevel.NONE : word.getSrsLevel();
            boolean dirty = !word.isStored() || before != level
                    || !JapaneseWord.getWaniKani(word).equals(JapaneseWord.getWaniKani(candidate));
            dirty |= keepCounts(word.getDetails(), statistic, recording, changed.size(), before, level, pending);
            if (dirty) {
                word.setSrsLevel(level);
                JapaneseWord.setWaniKani(word, JapaneseWord.getWaniKani(candidate).orElse(null));
                changed.add(word);
            }
        }
        progress.onProgress(SyncStep.VOCABULARY_SAVING, changed.size());
        practice.addAll(OutsidePractice.reviews(pending, wordService.saveAll(changed)));
        return new int[]{levels.size(), changed.size()};
    }

    /**
     * The word of a vocabulary subject: the word of the JLPT lists written as its characters and read as one of its
     * readings, else a word of its own with the readings and meanings of WaniKani (no CEFR level). A kana-only subject
     * has no readings, it is read as written.
     */
    static Word word(JsonObject data) {
        String characters = data == null ? null : string(data.get("characters"));
        if (characters == null) {
            return null;
        }
        List<String> readings = primaryFirst(data.get("readings"), "reading");
        if (readings.isEmpty()) {
            readings = List.of(characters);
        }
        Optional<WordDef> def = JlptWords.getInstance().findExact(characters, readings);
        if (def.isPresent()) {
            return JapaneseWord.of(def.get());
        }
        Word word = new Word();
        word.setName(characters);
        word.setReading(readings.getFirst());
        word.setMeanings(primaryFirst(data.get("meanings"), "meaning"));
        JapaneseWord.setForms(word, List.of());
        JapaneseWord.setReadings(word, readings.subList(1, readings.size()));
        return word;
    }

    /** The values of a list of WaniKani objects ({@code readings}, {@code meanings}), the primary one first. */
    private static List<String> primaryFirst(JsonElement list, String field) {
        List<String> primary = new ArrayList<>();
        List<String> others = new ArrayList<>();
        if (list != null && list.isJsonArray()) {
            for (JsonElement element : list.getAsJsonArray()) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject object = element.getAsJsonObject();
                String value = string(object.get(field));
                if (value == null) {
                    continue;
                }
                JsonElement isPrimary = object.get("primary");
                (isPrimary != null && isPrimary.isJsonPrimitive() && isPrimary.getAsBoolean() ? primary : others).add(value);
            }
        }
        Set<String> values = new LinkedHashSet<>(primary);
        values.addAll(others);
        return List.copyOf(values);
    }

    /**
     * The objects of a collection of the API, all of its pages; the objects read so far (after {@code before} of the step)
     * are reported before the first page and after every page.
     */
    private List<JsonObject> readAll(String url, String key, SyncStep step, int before, SyncProgress progress)
            throws WaniKaniException {
        List<JsonObject> objects = new ArrayList<>();
        String next = url;
        progress.onProgress(step, before);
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
            progress.onProgress(step, before + objects.size());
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
