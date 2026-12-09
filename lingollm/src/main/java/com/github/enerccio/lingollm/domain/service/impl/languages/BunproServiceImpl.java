package com.github.enerccio.lingollm.domain.service.impl.languages;

import com.github.enerccio.lingollm.domain.webhook.LingoLLMWebhookEvents;
import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.BunproService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.ReviewRecordService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.dto.OutsideReview;
import com.github.enerccio.lingollm.domain.service.impl.languages.OutsidePractice.Pending;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JapaneseSettings;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JapaneseWord;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JlptLevel;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JlptWords;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.WordDef;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.google.gson.JsonArray;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BunproServiceImpl implements BunproService {

    private static final Logger log = LoggerFactory.getLogger(BunproServiceImpl.class);

    /** The key of the Bunpro id of a grammar point in {@link Grammar#getDetails()}. */
    public static final String BUNPRO_ID = "bunproId";

    /** The stages of Bunpro whose reviews are read (ghosts are extra reviews of these, self study has no level). */
    static final List<String> STAGES = List.of("beginner", "adept", "seasoned", "expert", "master");
    static final String GRAMMAR_TYPE = "GrammarPoint";
    /** Only this name gives vocabulary; {@code Vocabulary} silently answers grammar points. */
    static final String VOCABULARY_TYPE = "Vocab";

    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    /** A misbehaving server must not keep the synchronization going for ever (Bunpro answers 200 items a page). */
    private static final int MAX_PAGES = 200;
    /** How often a request answered 429 (too many requests) is tried again. */
    private static final int MAX_RETRIES = 6;
    /** The longest wait for a 429, whatever {@code Retry-After} says. */
    private static final Duration MAX_RETRY_DELAY = Duration.ofSeconds(60);
    private static final Pattern JLPT_LEVEL = Pattern.compile("(?:JLPT|N)([1-5])");

    @Autowired
    private GrammarService grammarService;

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

    private String apiUrl = "https://api.bunpro.jp/api/frontend";
    /** The first wait after a 429 without {@code Retry-After}; doubled with every try. */
    private Duration retryDelay = Duration.ofSeconds(5);

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    /** One review of Bunpro: its streak and the grammar point or vocabulary it reviews. */
    record Review(int streak, long reviewableId, JsonObject reviewable) {
    }

    @Override
    @NoTx
    public SyncResult synchronize(Language language, String apiKey, SyncProgress progress) throws Exception {
        ReentrantLock lock = OutsidePractice.lock("bunpro", language.getId());
        lock.lockInterruptibly();
        try {
            SyncResult result = synchronizeLocked(language, apiKey, progress);
            webhookEvents.practiceSynced(language, "Bunpro", result.practice(), result.grammarUpdated() + result.wordsUpdated());
            return result;
        } finally {
            lock.unlock();
        }
    }

    private SyncResult synchronizeLocked(Language language, String apiKey, SyncProgress progress) throws Exception {
        if (StringUtils.isBlank(apiKey)) {
            throw new BunproException("No Bunpro API key", true);
        }
        String key = apiKey.trim();
        Language profile = language.getId() == null ? null : languageService.find(language.getId());
        boolean recording = JapaneseSettings.getPracticeSince(profile, JapaneseSettings.BUNPRO_PRACTICE_SINCE)
                .isPresent();
        List<OutsideReview> practice = new ArrayList<>();
        List<Review> grammar = readAll(GRAMMAR_TYPE, key, SyncStep.GRAMMAR_READING, progress);
        int grammarUpdated = storeGrammar(language, grammar, recording, practice, progress);
        List<Review> vocabulary = readAll(VOCABULARY_TYPE, key, SyncStep.VOCABULARY_READING, progress);
        int wordsUpdated = storeVocabulary(language, vocabulary, recording, practice, progress);
        int recorded = reviewRecordService.recordOutside(language, ReviewSource.BUNPRO, practice);
        if (!recording && profile != null) {
            Instant now = statisticsService.getClock().instant();
            Language fresh = languageService.find(profile.getId());
            JapaneseSettings.setPracticeSince(fresh, JapaneseSettings.BUNPRO_PRACTICE_SINCE, now);
            languageService.save(fresh);
            JapaneseSettings.setPracticeSince(language, JapaneseSettings.BUNPRO_PRACTICE_SINCE, now);
        }
        log.info("Bunpro synchronization of the profile {}: {} grammar reviews, {} grammar points changed, {} vocabulary"
                + " reviews, {} words changed, {} answers recorded", language.getUuid(), grammar.size(),
                grammarUpdated, vocabulary.size(), wordsUpdated, recorded);
        return new SyncResult(grammar.size(), grammarUpdated, vocabulary.size(), wordsUpdated, recorded);
    }

    /**
     * Keeps Bunpro's streak of an item: how it moved since the last synchronization is added to {@code pending} as
     * the answers of the item at {@code index} (when recording).
     *
     * @return whether the streak changed (the item has to be stored)
     */
    private static boolean keepStreak(JsonObject details, int streak, boolean recording, int index, SrsLevel before,
                                      SrsLevel after, List<Pending> pending) {
        Integer old = OutsidePractice.bunproStreak(details);
        if (old != null && old == streak) {
            return false;
        }
        if (recording) {
            Pending answers = OutsidePractice.bunproAnswers(index, old, streak, before, after);
            if (answers != null) {
                pending.add(answers);
            }
        }
        OutsidePractice.setBunproStreak(details, streak);
        return true;
    }

    /**
     * The level of a Bunpro streak, stage by stage: beginner (0-3) the apprentice levels, adept (4-6) apprentice 4 and
     * the guru levels, seasoned (7-9) master, expert (10-11) enlightened, master (12) burned.
     */
    public static SrsLevel level(int streak) {
        if (streak <= 1) {
            return SrsLevel.APPRENTICE_1;
        }
        return switch (streak) {
            case 2 -> SrsLevel.APPRENTICE_2;
            case 3 -> SrsLevel.APPRENTICE_3;
            case 4 -> SrsLevel.APPRENTICE_4;
            case 5 -> SrsLevel.GURU_1;
            case 6 -> SrsLevel.GURU_2;
            case 7, 8, 9 -> SrsLevel.MASTER;
            case 10, 11 -> SrsLevel.ENLIGHTENED;
            default -> SrsLevel.BURNED;
        };
    }

    /**
     * The grammar points of the reviews: matched by their Bunpro id, else by the pattern, else new. A match gets the
     * level and what it lacks (reading, meaning, level, the Bunpro id). Of two reviews with one pattern the higher
     * level wins.
     *
     * @return how many grammar points were stored
     */
    private int storeGrammar(Language language, List<Review> reviews, boolean recording, List<OutsideReview> practice,
                             SyncProgress progress) throws Exception {
        Map<String, Review> byName = new LinkedHashMap<>();
        for (Review review : reviews) {
            String name = string(review.reviewable().get("title"));
            if (name == null) {
                continue;
            }
            Review other = byName.get(name);
            if (other == null || other.streak() < review.streak()) {
                byName.put(name, review);
            }
        }

        Map<Long, Grammar> storedById = new HashMap<>();
        Map<String, Grammar> storedByName = new HashMap<>();
        for (Grammar grammar : grammarService.findAllForUser(language)) {
            JsonElement id = grammar.getDetails().get(BUNPRO_ID);
            if (id != null && id.isJsonPrimitive()) {
                storedById.putIfAbsent(id.getAsLong(), grammar);
            }
            if (grammar.getName() != null) {
                storedByName.putIfAbsent(grammar.getName().trim(), grammar);
            }
        }

        List<Grammar> changed = new ArrayList<>();
        List<Pending> pending = new ArrayList<>();
        for (Map.Entry<String, Review> entry : byName.entrySet()) {
            Review review = entry.getValue();
            JsonObject data = review.reviewable();
            Grammar grammar = storedById.get(review.reviewableId());
            if (grammar == null) {
                grammar = storedByName.get(entry.getKey());
            }
            boolean dirty = false;
            if (grammar == null) {
                grammar = new Grammar();
                grammar.setLanguage(language);
                grammar.setName(entry.getKey());
                dirty = true;
            }
            SrsLevel level = level(review.streak());
            SrsLevel before = grammar.getSrsLevel() == null ? SrsLevel.NONE : grammar.getSrsLevel();
            dirty |= keepStreak(grammar.getDetails(), review.streak(), recording, changed.size(), before, level,
                    pending);
            if (grammar.getSrsLevel() != level) {
                grammar.setSrsLevel(level);
                dirty = true;
            }
            if (StringUtils.isBlank(grammar.getReading())) {
                String reading = grammarReading(entry.getKey(), string(data.get("furigana")));
                if (reading != null) {
                    grammar.setReading(reading);
                    dirty = true;
                }
            }
            String meaning = string(data.get("meaning"));
            if (StringUtils.isBlank(grammar.getMeaning()) && meaning != null) {
                grammar.setMeaning(meaning);
                dirty = true;
            }
            Optional<JlptLevel> jlpt = jlpt(string(data.get("level")));
            if (grammar.getLevel() == null && jlpt.isPresent()) {
                grammar.setLevel(jlpt.get().toCefr());
                dirty = true;
            }
            JsonElement id = grammar.getDetails().get(BUNPRO_ID);
            if (id == null || !id.isJsonPrimitive() || id.getAsLong() != review.reviewableId()) {
                grammar.getDetails().addProperty(BUNPRO_ID, review.reviewableId());
                dirty = true;
            }
            if (dirty) {
                changed.add(grammar);
            }
        }
        progress.onProgress(SyncStep.GRAMMAR_SAVING, changed.size());
        List<Grammar> saved = new ArrayList<>(changed.size());
        for (Grammar grammar : changed) {
            saved.add(grammarService.save(grammar));
        }
        practice.addAll(OutsidePractice.reviews(pending, saved));
        return changed.size();
    }

    /**
     * The words of the vocabulary reviews, stored when their level differs (a new word always: a review has a level).
     *
     * @return how many words were stored
     */
    private int storeVocabulary(Language language, List<Review> reviews, boolean recording,
                                List<OutsideReview> practice, SyncProgress progress) throws Exception {
        Map<String, Word> words = new LinkedHashMap<>();
        Map<String, SrsLevel> levels = new HashMap<>();
        Map<String, Integer> streaks = new HashMap<>();
        for (Review review : reviews) {
            Word word = word(review.reviewable());
            if (word == null) {
                continue;
            }
            SrsLevel level = level(review.streak());
            SrsLevel other = levels.get(word.getKey());
            if (other == null || other.getStage() < level.getStage()) {
                words.put(word.getKey(), word);
                levels.put(word.getKey(), level);
                streaks.put(word.getKey(), review.streak());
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
            SrsLevel level = levels.get(candidate.getKey());
            Word word = stored.get(candidate.getKey());
            if (word == null) {
                word = candidate;
                word.setLanguage(language);
            }
            SrsLevel before = word.getSrsLevel() == null ? SrsLevel.NONE : word.getSrsLevel();
            boolean dirty = !word.isStored() || before != level;
            dirty |= keepStreak(word.getDetails(), streaks.get(candidate.getKey()), recording, changed.size(), before,
                    level, pending);
            if (dirty) {
                word.setSrsLevel(level);
                changed.add(word);
            }
        }
        progress.onProgress(SyncStep.VOCABULARY_SAVING, changed.size());
        practice.addAll(OutsidePractice.reviews(pending, wordService.saveAll(changed)));
        return changed.size();
    }

    /**
     * The word of a Bunpro vocabulary item: the word of the JLPT lists written as its title and read as its furigana
     * say, else a word of its own with that reading, the meanings of Bunpro and its JLPT level (when it has one).
     */
    static Word word(JsonObject data) {
        String title = data == null ? null : string(data.get("title"));
        if (title == null) {
            return null;
        }
        String reading = reading(string(data.get("furigana")));
        if (reading == null) {
            reading = title;
        }
        Optional<WordDef> def = JlptWords.getInstance().findExact(title, List.of(reading));
        if (def.isPresent()) {
            return JapaneseWord.of(def.get());
        }
        Word word = new Word();
        word.setName(title);
        word.setReading(reading);
        word.setMeanings(meanings(string(data.get("meaning"))));
        JapaneseWord.setForms(word, List.of());
        JapaneseWord.setReadings(word, List.of());
        Optional<JlptLevel> jlpt = jlpt(string(data.get("level")));
        if (jlpt.isPresent()) {
            word.setLevel(jlpt.get().toCefr());
            JapaneseWord.setJlpt(word, jlpt.get());
        }
        return word;
    }

    /**
     * The reading of a grammar point: only where its furigana read kanji (当（あ）たり → あたり); Bunpro's furigana of
     * grammar is often another way to show the pattern (～ておく), which is no reading.
     */
    static String grammarReading(String name, String furigana) {
        if (furigana == null || furigana.indexOf('（') < 0) {
            return null;
        }
        String reading = reading(furigana);
        return reading == null || reading.equals(name) ? null : reading;
    }

    /**
     * The kana of a text with furigana in full-width brackets after the kanji they read: 七（なな）つ → ななつ,
     * 日（に）本（ほん） → にほん. A text without brackets is itself; {@code null} when a bracket is not closed.
     */
    public static String reading(String furigana) {
        if (furigana == null) {
            return null;
        }
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < furigana.length()) {
            char c = furigana.charAt(i);
            if (c != '（') {
                out.append(c);
                i++;
                continue;
            }
            int close = furigana.indexOf('）', i);
            if (close < 0) {
                return null;
            }
            // the kanji read are the characters before the bracket up to the last kana
            int start = out.length();
            while (start > 0 && !isKana(out.charAt(start - 1)) && !Character.isWhitespace(out.charAt(start - 1))) {
                start--;
            }
            out.setLength(start);
            out.append(furigana, i + 1, close);
            i = close + 1;
        }
        return StringUtils.trimToNull(out.toString());
    }

    private static boolean isKana(char c) {
        Character.UnicodeBlock block = Character.UnicodeBlock.of(c);
        return block == Character.UnicodeBlock.HIRAGANA || block == Character.UnicodeBlock.KATAKANA;
    }

    /** The meanings of a Bunpro list ({@code to enter, to go into}); commas within brackets do not split. */
    static List<String> meanings(String text) {
        List<String> meanings = new ArrayList<>();
        if (text == null) {
            return meanings;
        }
        StringBuilder current = new StringBuilder();
        int depth = 0;
        for (char c : text.toCharArray()) {
            if (c == '(') {
                depth++;
            } else if (c == ')' && depth > 0) {
                depth--;
            }
            if (c == ',' && depth == 0) {
                addMeaning(meanings, current);
            } else {
                current.append(c);
            }
        }
        addMeaning(meanings, current);
        return meanings;
    }

    private static void addMeaning(List<String> meanings, StringBuilder current) {
        String meaning = current.toString().trim();
        if (!meaning.isEmpty() && !meanings.contains(meaning)) {
            meanings.add(meaning);
        }
        current.setLength(0);
    }

    /** The JLPT level of a Bunpro level ({@code JLPT3} of grammar, {@code N3} of vocabulary); others have none. */
    public static Optional<JlptLevel> jlpt(String level) {
        if (level == null) {
            return Optional.empty();
        }
        Matcher matcher = JLPT_LEVEL.matcher(level);
        return matcher.matches() ? JlptLevel.fromNumber(Integer.parseInt(matcher.group(1))) : Optional.empty();
    }

    /**
     * The reviews of a type at every stage, all of their pages; the reviews read so far are reported before the first
     * page and after every page.
     */
    private List<Review> readAll(String type, String key, SyncStep step, SyncProgress progress) throws BunproException {
        List<Review> reviews = new ArrayList<>();
        progress.onProgress(step, 0);
        int requests = 0;
        for (String stage : STAGES) {
            int pages = 1;
            for (int page = 1; page <= pages; page++) {
                if (++requests > MAX_PAGES) {
                    throw new BunproException("Bunpro returned too many pages of " + type, false);
                }
                JsonObject answer = get("/user_stats/srs_level_details?level=" + stage + "&reviewable_type=" + type
                        + "&page=" + page, key);
                reviews.addAll(reviews(answer));
                JsonObject pagy = object(answer.get("pagy"));
                JsonElement count = pagy == null ? null : pagy.get("pages");
                pages = count != null && count.isJsonPrimitive() ? count.getAsInt() : page;
                progress.onProgress(step, reviews.size());
            }
        }
        return reviews;
    }

    /** The reviews of one page with the grammar point or vocabulary each reviews (in {@code included}). */
    static List<Review> reviews(JsonObject answer) {
        JsonObject container = object(answer.get("reviews"));
        if (container == null) {
            return List.of();
        }
        JsonElement included = container.has("included") ? container.get("included") : answer.get("included");
        Map<Long, JsonObject> reviewables = new HashMap<>();
        for (JsonObject object : objects(included)) {
            JsonObject attributes = object(object.get("attributes"));
            if (attributes != null && attributes.get("id") != null && attributes.get("id").isJsonPrimitive()) {
                reviewables.put(attributes.get("id").getAsLong(), attributes);
            }
        }
        List<Review> reviews = new ArrayList<>();
        for (JsonObject object : objects(container.get("data"))) {
            JsonObject attributes = object(object.get("attributes"));
            if (attributes == null) {
                continue;
            }
            JsonElement streak = attributes.get("streak");
            JsonElement id = attributes.get("reviewable_id");
            if (streak == null || !streak.isJsonPrimitive() || id == null || !id.isJsonPrimitive()) {
                continue;
            }
            JsonObject reviewable = reviewables.get(id.getAsLong());
            if (reviewable != null) {
                reviews.add(new Review(streak.getAsInt(), id.getAsLong(), reviewable));
            }
        }
        return reviews;
    }

    private JsonObject get(String path, String key) throws BunproException {
        String url = apiUrl + path + "&dangerously_authenticate_using_api_token=true";
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(TIMEOUT)
                .header("Authorization", "Token token=\"" + key.replace("\"", "") + "\"")
                .header("Accept", "application/json")
                .GET()
                .build();
        for (int attempt = 0; ; attempt++) {
            HttpResponse<String> response;
            try {
                response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new BunproException("Bunpro could not be reached: " + e.getMessage(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new BunproException("The synchronization was interrupted", e);
            }
            int status = response.statusCode();
            if (status == 429 && attempt < MAX_RETRIES) {
                waitBeforeRetry(response, attempt);
                continue;
            }
            if (status == 401 || status == 403) {
                throw new BunproException("Bunpro refused the API key", true);
            }
            if (status != 200) {
                throw new BunproException("Bunpro answered " + status, false);
            }
            try {
                return JsonParser.parseString(response.body()).getAsJsonObject();
            } catch (RuntimeException e) {
                throw new BunproException("Bunpro answered with something else than JSON", e);
            }
        }
    }

    /** Waits as long as {@code Retry-After} says (at most a minute), else the retry delay doubled with every try. */
    private void waitBeforeRetry(HttpResponse<?> response, int attempt) throws BunproException {
        Duration wait = retryDelay.multipliedBy(1L << attempt);
        Optional<String> retryAfter = response.headers().firstValue("Retry-After");
        if (retryAfter.isPresent() && StringUtils.isNumeric(retryAfter.get().trim())) {
            wait = Duration.ofSeconds(Long.parseLong(retryAfter.get().trim()));
        }
        if (wait.compareTo(MAX_RETRY_DELAY) > 0) {
            wait = MAX_RETRY_DELAY;
        }
        log.debug("Bunpro asks to slow down, waiting {}", wait);
        try {
            Thread.sleep(wait);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BunproException("The synchronization was interrupted", e);
        }
    }

    private static JsonObject object(JsonElement element) {
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    private static List<JsonObject> objects(JsonElement element) {
        List<JsonObject> objects = new ArrayList<>();
        if (element != null && element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            for (JsonElement value : array) {
                if (value.isJsonObject()) {
                    objects.add(value.getAsJsonObject());
                }
            }
        }
        return objects;
    }

    private static String string(JsonElement element) {
        return element == null || element.isJsonNull() || !element.isJsonPrimitive() ? null
                : StringUtils.trimToNull(element.getAsString());
    }

    /** The base URL of the API, {@code https://api.bunpro.jp/api/frontend} (tests point it to a fake server). */
    public void setApiUrl(String apiUrl) {
        this.apiUrl = StringUtils.removeEnd(apiUrl, "/");
    }

    public String getApiUrl() {
        return apiUrl;
    }

    /** The first wait after an answer 429 without {@code Retry-After} (tests make it short). */
    public void setRetryDelay(Duration retryDelay) {
        this.retryDelay = Objects.requireNonNull(retryDelay);
    }

    public Duration getRetryDelay() {
        return retryDelay;
    }
}
