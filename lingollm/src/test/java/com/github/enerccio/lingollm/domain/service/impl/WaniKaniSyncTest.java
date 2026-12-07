package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.ui.lang.languages.japanese.JapaneseSettings;
import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.model.impl.ReviewRecord;
import com.github.enerccio.lingollm.LingoLLMConfiguration;
import com.github.enerccio.lingollm.domain.model.impl.DailyStatistic;
import com.github.enerccio.lingollm.domain.service.OutsideSyncService;
import com.github.enerccio.lingollm.domain.service.OutsideSyncService.Round;
import com.github.enerccio.lingollm.domain.service.ReviewRecordService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.dto.ReviewCounts;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.WaniKaniService;
import com.github.enerccio.lingollm.domain.service.WaniKaniService.SyncResult;
import com.github.enerccio.lingollm.domain.service.WaniKaniService.SyncStep;
import com.github.enerccio.lingollm.domain.service.WaniKaniService.WaniKaniException;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.impl.languages.WaniKaniServiceImpl;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JapaneseWord;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JlptWords;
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
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The SRS levels of kanji and vocabulary come over from WaniKani: a fake API answers the subjects and assignments (the
 * kanji in two pages each).
 */
class WaniKaniSyncTest extends LingoLLMTestBase {

    private static final String KEY = "test-key";

    @Autowired
    private WaniKaniService waniKaniService;

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private WordService wordService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private ReviewRecordService reviewRecordService;

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private OutsideSyncService outsideSyncService;

    @Autowired
    private LingoLLMConfiguration configuration;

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
        pages.put(STATISTICS, collection(null, ""));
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

    private static String subject(long id, String characters, int level, int lessonPosition) {
        return "{\"id\":" + id + ",\"object\":\"kanji\",\"data\":{\"characters\":\"" + characters + "\",\"level\":"
                + level + ",\"lesson_position\":" + lessonPosition + "}}";
    }

    private static String assignment(long subject, int stage) {
        return "{\"id\":" + (1000 + subject) + ",\"object\":\"assignment\",\"data\":{\"subject_id\":" + subject
                + ",\"subject_type\":\"kanji\",\"srs_stage\":" + stage + "}}";
    }

    private static final String STATISTICS = "/review_statistics?subject_types=kanji,vocabulary,kana_vocabulary";

    private static String statistic(long subject, int meaningRight, int meaningWrong, int readingRight,
                                    int readingWrong, String updated) {
        return "{\"id\":" + (3000 + subject) + ",\"object\":\"review_statistic\",\"data_updated_at\":\"" + updated
                + "\",\"data\":{\"subject_id\":" + subject + ",\"subject_type\":\"kanji\",\"meaning_correct\":"
                + meaningRight + ",\"meaning_incorrect\":" + meaningWrong + ",\"reading_correct\":" + readingRight
                + ",\"reading_incorrect\":" + readingWrong + "}}";
    }

    private static final String VOCABULARY_ASSIGNMENTS = "/assignments?subject_types=vocabulary,kana_vocabulary";

    private void noVocabulary() {
        pages.put(VOCABULARY_ASSIGNMENTS, collection(null, ""));
    }

    private void noKanji() {
        pages.put("/subjects?types=kanji", collection(null, ""));
        pages.put("/assignments?subject_types=kanji", collection(null, ""));
    }

    private static String vocabulary(long id, String characters, String readings, String meanings) {
        return "{\"id\":" + id + ",\"object\":\"vocabulary\",\"data\":{\"characters\":\"" + characters
                + "\",\"readings\":[" + readings + "],\"meanings\":[" + meanings + "]}}";
    }

    private static String kanaVocabulary(long id, String characters) {
        return "{\"id\":" + id + ",\"object\":\"kana_vocabulary\",\"data\":{\"characters\":\"" + characters
                + "\",\"meanings\":[{\"meaning\":\"ah\",\"primary\":true}]}}";
    }

    private static String value(String field, String value, boolean primary) {
        return "{\"" + field + "\":\"" + value + "\",\"primary\":" + primary + ",\"accepted_answer\":true}";
    }

    private static String vocabularyAssignment(long subject, int stage) {
        return "{\"id\":" + (2000 + subject) + ",\"object\":\"assignment\",\"data\":{\"subject_id\":" + subject
                + ",\"subject_type\":\"vocabulary\",\"srs_stage\":" + stage + "}}";
    }

    @Test
    void takesTheLevelsOfTheVocabularyOver() throws Exception {
        noKanji();
        pages.put(VOCABULARY_ASSIGNMENTS, collection(null, String.join(",",
                vocabularyAssignment(101, 9), vocabularyAssignment(102, 5), vocabularyAssignment(103, 1),
                vocabularyAssignment(104, 0))));
        pages.put("/subjects?ids=101,102,103,104", collection(null, String.join(",",
                vocabulary(101, "会う", value("reading", "あう", true), value("meaning", "To Meet", true)),
                kanaVocabulary(102, "ああ"),
                vocabulary(103, "鰐蟹", value("reading", "わにかに", false) + "," + value("reading", "わにがに", true),
                        value("meaning", "Wanikani", false) + "," + value("meaning", "Crab", true)),
                vocabulary(104, "青", value("reading", "あお", true), value("meaning", "Blue", true)))));

        SyncResult result = waniKaniService.synchronize(language, KEY);

        // 青 is not learned yet (as its default): not stored
        assertThat(result.vocabularyAssignments()).isEqualTo(4);
        assertThat(result.wordsUpdated()).isEqualTo(3);
        assertThat(result.assignments()).isZero();

        // in the JLPT lists: the default word with the level
        Word meet = wordService.findByNames(language, List.of("会う")).getFirst();
        assertThat(meet.getSrsLevel()).isEqualTo(SrsLevel.BURNED);
        assertThat(meet.getReading()).isEqualTo("あう");
        assertThat(meet.getLevel()).isEqualTo(CEFR.A1);
        assertThat(meet.getMeanings()).contains("to meet");
        assertThat(JapaneseWord.getWaniKani(meet)).as("its place in WaniKani's order").isPresent();
        assertThat(wordService.findByNames(language, List.of("ああ")).getFirst().getSrsLevel()).isEqualTo(SrsLevel.GURU_1);
        // not in the lists: a word of its own, as WaniKani has it
        Word crab = wordService.findByNames(language, List.of("鰐蟹")).getFirst();
        assertThat(crab.getReading()).isEqualTo("わにがに");
        assertThat(JapaneseWord.getReadings(crab)).containsExactly("わにかに");
        assertThat(crab.getMeanings()).containsExactly("Crab", "Wanikani");
        assertThat(crab.getLevel()).isNull();
        assertThat(crab.getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(wordService.findByNames(language, List.of("青"))).isEmpty();

        // the stored words take the place of their defaults
        Word meetDefault = JapaneseWord.of(JlptWords.getInstance().find("会う", "あう").orElseThrow());
        assertThat(wordService.withStored(language, List.of(meetDefault)).getFirst().getId()).isEqualTo(meet.getId());

        // nothing changed on WaniKani: nothing is written again
        assertThat(waniKaniService.synchronize(language, KEY).wordsUpdated()).isZero();
    }

    @Test
    void takesTheLevelsOfTheJoyoKanjiOver() throws Exception {
        noVocabulary();
        pages.put("/subjects?types=kanji", collection("/subjects?types=kanji&page_after_id=2",
                subject(1, "日", 1, 2) + "," + subject(2, "月", 1, 1)));
        pages.put("/subjects?types=kanji&page_after_id=2", collection(null,
                subject(3, "火", 2, 0) + "," + subject(4, "々", 1, 0) + "," + subject(5, "水")));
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
        // WaniKani's order of all its kanji (level, then lesson position; 水 has none), for the Writing tab
        Map<String, Integer> order = JapaneseSettings.getWaniKaniKanjiOrder(languageService.find(language.getId()));
        assertThat(order).containsExactlyInAnyOrderEntriesOf(Map.of("々", 0, "月", 1, "日", 2, "火", 3, "水", 4));

        // nothing changed on WaniKani: nothing is written again
        assertThat(waniKaniService.synchronize(language, KEY).updated()).isZero();
    }

    @Test
    void thePracticeOnWaniKaniIsRecordedFromTheSecondSynchronization() throws Exception {
        noVocabulary();
        pages.put("/subjects?types=kanji", collection(null, subject(1, "日") + "," + subject(2, "月") + ","
                + subject(3, "火")));
        pages.put("/assignments?subject_types=kanji", collection(null, assignment(1, 5) + "," + assignment(2, 3)
                + "," + assignment(3, 0)));
        pages.put(STATISTICS, collection(null, statistic(1, 10, 2, 9, 3, "2026-11-01T10:00:00.000000Z") + ","
                + statistic(2, 4, 1, 4, 0, "2026-11-01T10:00:00.000000Z")));

        // the first synchronization only keeps the counts: what was answered before is not known by day
        SyncResult first = waniKaniService.synchronize(language, KEY);
        assertThat(first.practice()).isZero();
        assertThat(reviewRecordService.findAllForUser(language)).isEmpty();
        assertThat(JapaneseSettings.getPracticeSince(languageService.find(language.getId()),
                JapaneseSettings.WANIKANI_PRACTICE_SINCE)).isPresent();

        // 日: 2 right and 1 wrong since, up a level; 月: no change; 火: learned since, 2 right answers
        pages.put("/assignments?subject_types=kanji", collection(null, assignment(1, 6) + "," + assignment(2, 3)
                + "," + assignment(3, 1)));
        pages.put(STATISTICS, collection(null, statistic(1, 11, 2, 10, 4, "2026-11-20T08:30:00.000000Z") + ","
                + statistic(2, 4, 1, 4, 0, "2026-11-01T10:00:00.000000Z") + ","
                + statistic(3, 1, 0, 1, 0, "2026-11-21T09:00:00.000000Z")));
        SyncResult second = waniKaniService.synchronize(language, KEY);

        assertThat(second.practice()).isEqualTo(5);
        Glyph sun = glyphService.findByNames(language, GlyphScript.KANJI, List.of("日")).getFirst();
        Glyph fire = glyphService.findByNames(language, GlyphScript.KANJI, List.of("火")).getFirst();
        List<ReviewRecord> sunRecords = reviewRecordService.findForItem(language, sun);
        assertThat(sunRecords).hasSize(3).allSatisfy(record -> {
            assertThat(record.getSource()).isEqualTo(ReviewSource.WANIKANI);
            assertThat(record.getReviewed().toInstant()).isEqualTo(Instant.parse("2026-11-20T08:30:00Z"));
        });
        assertThat(sunRecords).filteredOn(ReviewRecord::isCorrect).hasSize(2);
        // one answer moved the level: a right one, as it went up
        assertThat(sunRecords).filteredOn(record -> record.getLevelAfter() != record.getLevelBefore())
                .singleElement().satisfies(record -> {
                    assertThat(record.isCorrect()).isTrue();
                    assertThat(record.getLevelBefore()).isEqualTo(SrsLevel.GURU_1);
                    assertThat(record.getLevelAfter()).isEqualTo(SrsLevel.GURU_2);
                });
        assertThat(reviewRecordService.findForItem(language, fire)).hasSize(2).allMatch(ReviewRecord::isCorrect);
        // shown apart from the answers given in the app
        LocalDate from = LocalDate.parse("2026-11-01");
        LocalDate to = LocalDate.parse("2026-11-30");
        assertThat(reviewRecordService.count(language, from, to, true)).isEqualTo(new ReviewCounts(4, 1));
        assertThat(reviewRecordService.count(language, from, to)).isEqualTo(ReviewCounts.NONE);

        // the daily statistics count them on their days: they make a streak
        assertThat(statisticsService.findAllForUser(language).stream().mapToInt(DailyStatistic::getOutsideReviews)
                .sum()).isEqualTo(5);

        // nothing new on WaniKani: nothing recorded again
        assertThat(waniKaniService.synchronize(language, KEY).practice()).isZero();
        assertThat(reviewRecordService.findAllForUser(language)).hasSize(5);
    }

    @Test
    void aProfileWithAKeyIsSynchronizedInTheBackgroundAsItsOwner() throws Exception {
        noVocabulary();
        pages.put("/subjects?types=kanji", collection(null, subject(1, "日")));
        pages.put("/assignments?subject_types=kanji", collection(null, assignment(1, 5)));
        Language stored = languageService.find(language.getId());
        JapaneseSettings.setWaniKaniApiKey(stored, KEY, configuration);
        languageService.save(stored);
        Language withoutKey = new Language();
        withoutKey.setLanguage(Languages.JAPANESE);
        withoutKey = languageService.save(withoutKey);

        // the background reads the profiles of every user
        List<Language> profiles = languageService.findAllOfEveryUser(Languages.JAPANESE);
        Language profile = profiles.stream().filter(p -> p.getId().equals(language.getId())).findFirst().orElseThrow();
        assertThat(profiles).extracting(Language::getId).contains(withoutKey.getId());

        // a thread with no request context: the round runs as the owner of the profile
        assertThat(inBackground(profile)).isEqualTo(new Round(1, 0, 0));
        assertThat(glyphService.findByNames(language, GlyphScript.KANJI, List.of("日")).getFirst().getSrsLevel())
                .isEqualTo(SrsLevel.GURU_1);
        Long withoutKeyId = withoutKey.getId();
        assertThat(inBackground(profiles.stream().filter(p -> p.getId().equals(withoutKeyId)).findFirst()
                .orElseThrow())).isEqualTo(new Round(0, 0, 0));

        // a refused key is logged, nothing more
        JapaneseSettings.setWaniKaniApiKey(profile, "wrong-key", configuration);
        assertThat(inBackground(profile)).isEqualTo(new Round(0, 0, 1));
    }

    private Round inBackground(Language profile) throws InterruptedException {
        AtomicReference<Round> round = new AtomicReference<>();
        Thread thread = Thread.ofPlatform().start(() -> round.set(outsideSyncService.synchronize(profile)));
        thread.join();
        return round.get();
    }

    @Test
    void everyStepAndPageIsReported() throws Exception {
        noVocabulary();
        pages.put("/subjects?types=kanji", collection("/subjects?types=kanji&page_after_id=2",
                subject(1, "日") + "," + subject(2, "月")));
        pages.put("/subjects?types=kanji&page_after_id=2", collection(null,
                subject(3, "火") + "," + subject(4, "々") + "," + subject(5, "水")));
        pages.put("/assignments?subject_types=kanji", collection(null,
                assignment(1, 9) + "," + assignment(2, 5) + "," + assignment(5, 3)));

        List<String> reported = new ArrayList<>();
        waniKaniService.synchronize(language, KEY, (step, items) -> reported.add(step + " " + items));

        // before the first page and after every page; the vocabulary has no assignments, so no subjects to read
        assertThat(reported).containsExactly(
                SyncStep.REVIEW_STATISTICS + " 0", SyncStep.REVIEW_STATISTICS + " 0",
                SyncStep.KANJI_SUBJECTS + " 0", SyncStep.KANJI_SUBJECTS + " 2", SyncStep.KANJI_SUBJECTS + " 5",
                SyncStep.KANJI_ASSIGNMENTS + " 0", SyncStep.KANJI_ASSIGNMENTS + " 3",
                SyncStep.KANJI_SAVING + " 3",
                SyncStep.VOCABULARY_ASSIGNMENTS + " 0", SyncStep.VOCABULARY_ASSIGNMENTS + " 0",
                SyncStep.VOCABULARY_SUBJECTS + " 0",
                SyncStep.VOCABULARY_SAVING + " 0");
    }

    @Test
    void aRefusedKeyIsSaidSo() {
        pages.put("/subjects?types=kanji", collection(null, ""));

        assertThatThrownBy(() -> waniKaniService.synchronize(language, "wrong"))
                .isInstanceOfSatisfying(WaniKaniException.class, e -> assertThat(e.isUnauthorized()).isTrue());
    }
}
