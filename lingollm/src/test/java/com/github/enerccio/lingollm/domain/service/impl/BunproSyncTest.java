package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.ReviewSource;
import com.github.enerccio.lingollm.domain.model.impl.ReviewRecord;
import com.github.enerccio.lingollm.domain.service.ReviewRecordService;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JapaneseSettings;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.BunproService;
import com.github.enerccio.lingollm.domain.service.BunproService.BunproException;
import com.github.enerccio.lingollm.domain.service.BunproService.SyncResult;
import com.github.enerccio.lingollm.domain.service.BunproService.SyncStep;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.impl.languages.BunproServiceImpl;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JapaneseWord;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JlptLevel;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Grammar and vocabulary come over from Bunpro: a fake API answers the reviews of every stage as the website's API
 * does ({@code user_stats/srs_level_details}, the reviewed items in {@code included}, pages in {@code pagy}).
 */
class BunproSyncTest extends LingoLLMTestBase {

    private static final String KEY = "test-key";

    @Autowired
    private BunproService bunproService;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private WordService wordService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private ReviewRecordService reviewRecordService;

    private HttpServer server;
    private String originalUrl;
    private Duration originalDelay;
    /** The answers by stage, type and page ({@code master Vocab 2}); a page not given has no reviews. */
    private final Map<String, String> pages = new ConcurrentHashMap<>();
    /** How many of the next requests are answered 429. */
    private final AtomicInteger tooMany = new AtomicInteger();
    private final AtomicInteger requests = new AtomicInteger();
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
        BunproServiceImpl impl = (BunproServiceImpl) bunproService;
        originalUrl = impl.getApiUrl();
        originalDelay = impl.getRetryDelay();
        impl.setApiUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/api/frontend");
        impl.setRetryDelay(Duration.ofMillis(1));
    }

    @AfterEach
    void tearDown() {
        BunproServiceImpl impl = (BunproServiceImpl) bunproService;
        impl.setApiUrl(originalUrl);
        impl.setRetryDelay(originalDelay);
        server.stop(0);
    }

    private void answer(HttpExchange exchange) throws IOException {
        requests.incrementAndGet();
        Map<String, String> query = new HashMap<>();
        for (String pair : exchange.getRequestURI().getQuery().split("&")) {
            String[] parts = pair.split("=", 2);
            query.put(parts[0], parts.length > 1 ? parts[1] : "");
        }
        String body;
        int status = 200;
        if (!("Token token=\"" + KEY + "\"").equals(exchange.getRequestHeaders().getFirst("Authorization"))
                || !"true".equals(query.get("dangerously_authenticate_using_api_token"))) {
            status = 401;
            body = "{\"errors\":[{\"title\":\"Unauthorized\"}]}";
        } else if (tooMany.getAndUpdate(n -> Math.max(0, n - 1)) > 0) {
            status = 429;
            body = "{\"errors\":[{\"title\":\"Too many requests\"}]}";
        } else if (!exchange.getRequestURI().getPath().equals("/api/frontend/user_stats/srs_level_details")) {
            status = 404;
            body = "{}";
        } else {
            body = pages.getOrDefault(query.get("level") + " " + query.get("reviewable_type") + " " + query.get("page"),
                    page(1, ""));
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    /** A page of reviews ({@link #item}s) of a stage that has {@code pageCount} pages. */
    private static String page(int pageCount, String... items) {
        List<String> data = new ArrayList<>();
        List<String> included = new ArrayList<>();
        for (String item : items) {
            if (!item.isEmpty()) {
                String[] parts = item.split("\u0001");
                data.add(parts[0]);
                included.add(parts[1]);
            }
        }
        return "{\"type\":\"regular\",\"reviews\":{\"data\":[" + String.join(",", data) + "],\"included\":["
                + String.join(",", included) + "]},\"pagy\":{\"count\":" + data.size() + ",\"pages\":" + pageCount
                + "}}";
    }

    /** A review of an item with the item: the two parts of {@link #page}. */
    private static String item(long id, int streak, String type, String title, String furigana, String meaning,
                               String level) {
        String review = "{\"id\":\"" + (90000 + id) + "\",\"type\":\"review\",\"attributes\":{\"id\":" + (90000 + id)
                + ",\"streak\":" + streak + ",\"next_review\":\"2026-12-01T00:00:00.000Z\",\"accuracy\":80,"
                + "\"reviewable_id\":" + id + ",\"reviewable_type\":\"" + type + "\"}}";
        String reviewable = "{\"id\":\"" + id + "\",\"type\":\"reviewable_base_attribute_mixed\",\"attributes\":{"
                + "\"id\":" + id + ",\"slug\":\"" + title + "\",\"furigana\":\"" + furigana + "\",\"title\":\"" + title
                + "\",\"meaning\":\"" + meaning + "\",\"level\":\"" + level + "\",\"type_pascal\":\"" + type + "\"}}";
        return review + "\u0001" + reviewable;
    }

    private static String grammar(long id, int streak, String title, String furigana, String meaning, String level) {
        return item(id, streak, "GrammarPoint", title, furigana, meaning, level);
    }

    private static String vocab(long id, int streak, String title, String furigana, String meaning, String level) {
        return item(id, streak, "Vocab", title, furigana, meaning, level);
    }

    private Grammar stored(String name) throws Exception {
        return grammarService.findByName(language, name).orElseThrow();
    }

    @Test
    void thePracticeOnBunproIsRecordedFromTheSecondSynchronization() throws Exception {
        pages.put("beginner GrammarPoint 1", page(1, grammar(461, 2, "当たり", "当（あ）たり", "Per~, Each", "JLPT3")));
        pages.put("adept GrammarPoint 1", page(1, grammar(10, 5, "ておく", "～ておく", "In advance", "JLPT4")));

        // the first synchronization only keeps the streaks
        assertThat(bunproService.synchronize(language, KEY).practice()).isZero();
        assertThat(reviewRecordService.findAllForUser(language)).isEmpty();
        assertThat(JapaneseSettings.getPracticeSince(languageService.find(language.getId()),
                JapaneseSettings.BUNPRO_PRACTICE_SINCE)).isPresent();

        // 当たり two steps up, ておく missed (down), ために started since
        pages.put("beginner GrammarPoint 1", page(1, grammar(461, 4, "当たり", "当（あ）たり", "Per~, Each", "JLPT3"),
                grammar(10, 3, "ておく", "～ておく", "In advance", "JLPT4"),
                grammar(77, 1, "ために", "ために", "For the sake of", "JLPT4")));
        pages.remove("adept GrammarPoint 1");
        SyncResult second = bunproService.synchronize(language, KEY);

        assertThat(second.practice()).isEqualTo(4);
        List<ReviewRecord> per = reviewRecordService.findForItem(language, stored("当たり"));
        assertThat(per).hasSize(2).allSatisfy(record -> {
            assertThat(record.isCorrect()).isTrue();
            assertThat(record.getSource()).isEqualTo(ReviewSource.BUNPRO);
        });
        assertThat(per).extracting(ReviewRecord::getLevelAfter)
                .containsExactlyInAnyOrder(SrsLevel.APPRENTICE_2, SrsLevel.APPRENTICE_4);
        assertThat(reviewRecordService.findForItem(language, stored("ておく"))).singleElement().satisfies(record -> {
            assertThat(record.isCorrect()).isFalse();
            assertThat(record.getLevelBefore()).isEqualTo(SrsLevel.GURU_1);
            assertThat(record.getLevelAfter()).isEqualTo(SrsLevel.APPRENTICE_3);
        });
        assertThat(reviewRecordService.findForItem(language, stored("ために"))).singleElement()
                .satisfies(record -> assertThat(record.getLevelBefore()).isEqualTo(SrsLevel.NONE));

        // nothing moved: nothing recorded again
        assertThat(bunproService.synchronize(language, KEY).practice()).isZero();
    }

    @Test
    void takesTheGrammarOver() throws Exception {
        // made by hand before: keeps its meaning, gets the level, the reading stays empty (～ておく is no reading)
        Grammar inAdvance = new Grammar();
        inAdvance.setLanguage(language);
        inAdvance.setName("ておく");
        inAdvance.setMeaning("My own meaning");
        grammarService.save(inAdvance);

        pages.put("beginner GrammarPoint 1", page(1,
                grammar(461, 2, "当たり", "当（あ）たり", "Per~, Each", "JLPT3"),
                grammar(500, 0, "に (Frequency)", "に (Frequency)", "Per, Every", "JLPT4")));
        pages.put("adept GrammarPoint 1", page(1,
                grammar(10, 5, "ておく", "～ておく", "To do something in advance", "JLPT4")));
        pages.put("master GrammarPoint 1", page(1,
                grammar(1, 12, "だ", "だ", "To be, Is", "JLPT5")));

        SyncResult result = bunproService.synchronize(language, KEY);

        assertThat(result.grammarReviews()).isEqualTo(4);
        assertThat(result.grammarUpdated()).isEqualTo(4);
        Grammar per = stored("当たり");
        assertThat(per.getReading()).isEqualTo("あたり");
        assertThat(per.getMeaning()).isEqualTo("Per~, Each");
        assertThat(per.getLevel()).isEqualTo(CEFR.B1);
        assertThat(per.getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_2);
        assertThat(per.getDetails().get(BunproServiceImpl.BUNPRO_ID).getAsLong()).isEqualTo(461);
        assertThat(stored("に (Frequency)").getReading()).isNull();
        assertThat(stored("に (Frequency)").getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_1);
        assertThat(stored("だ").getSrsLevel()).isEqualTo(SrsLevel.BURNED);
        assertThat(stored("だ").getLevel()).isEqualTo(CEFR.A1);

        Grammar advance = stored("ておく");
        assertThat(advance.getId()).isEqualTo(inAdvance.getId());
        assertThat(advance.getMeaning()).isEqualTo("My own meaning");
        assertThat(advance.getReading()).isNull();
        assertThat(advance.getLevel()).isEqualTo(CEFR.A2);
        assertThat(advance.getSrsLevel()).isEqualTo(SrsLevel.GURU_1);
        assertThat(grammarService.findAllForUser(language)).hasSize(4);

        // nothing changed on Bunpro: nothing is written again
        assertThat(bunproService.synchronize(language, KEY).grammarUpdated()).isZero();

        // renamed by the learner: still the same grammar point (by the Bunpro id), it gets the new level
        advance.setName("〜ておく");
        grammarService.save(advance);
        pages.put("adept GrammarPoint 1", page(1,
                grammar(10, 6, "ておく", "～ておく", "To do something in advance", "JLPT4")));
        assertThat(bunproService.synchronize(language, KEY).grammarUpdated()).isEqualTo(1);
        assertThat(stored("〜ておく").getSrsLevel()).isEqualTo(SrsLevel.GURU_2);
        assertThat(grammarService.findByName(language, "ておく")).isEmpty();
    }

    @Test
    void takesTheVocabularyOver() throws Exception {
        pages.put("master Vocab 1", page(2,
                vocab(8001, 12, "会う", "会（あ）う", "to meet, to see", "N5")));
        pages.put("master Vocab 2", page(2,
                vocab(8002, 12, "ああ", "ああ", "ah, oh", "N5")));
        pages.put("beginner Vocab 1", page(1,
                vocab(8003, 3, "鰐蟹", "鰐（わに）蟹（がに）", "crab, wani (e.g. big, green), x", "A8")));

        SyncResult result = bunproService.synchronize(language, KEY);

        assertThat(result.vocabularyReviews()).isEqualTo(3);
        assertThat(result.wordsUpdated()).isEqualTo(3);
        // in the JLPT lists: the default word with the level
        Word meet = wordService.findByNames(language, List.of("会う")).getFirst();
        assertThat(meet.getReading()).isEqualTo("あう");
        assertThat(meet.getLevel()).isEqualTo(CEFR.A1);
        assertThat(meet.getSrsLevel()).isEqualTo(SrsLevel.BURNED);
        // not in the lists: a word of its own, as Bunpro has it (A8 is no JLPT level)
        Word crab = wordService.findByNames(language, List.of("鰐蟹")).getFirst();
        assertThat(crab.getReading()).isEqualTo("わにがに");
        assertThat(crab.getMeanings()).containsExactly("crab", "wani (e.g. big, green)", "x");
        assertThat(crab.getLevel()).isNull();
        assertThat(JapaneseWord.getJlpt(crab)).isEmpty();
        assertThat(crab.getSrsLevel()).isEqualTo(SrsLevel.APPRENTICE_3);

        // nothing changed on Bunpro: nothing is written again
        assertThat(bunproService.synchronize(language, KEY).wordsUpdated()).isZero();
    }

    @Test
    void everyStepAndPageIsReported() throws Exception {
        pages.put("beginner GrammarPoint 1", page(1, grammar(1, 1, "だ", "だ", "To be", "JLPT5")));
        pages.put("master Vocab 1", page(2, vocab(8001, 12, "会う", "会（あ）う", "to meet", "N5")));
        pages.put("master Vocab 2", page(2, vocab(8002, 12, "ああ", "ああ", "ah", "N5")));

        List<String> reported = new ArrayList<>();
        bunproService.synchronize(language, KEY, (step, items) -> reported.add(step + " " + items));

        // before the first page and after every page of every stage (beginner, adept, seasoned, expert, master)
        assertThat(reported).containsExactly(
                SyncStep.GRAMMAR_READING + " 0", SyncStep.GRAMMAR_READING + " 1", SyncStep.GRAMMAR_READING + " 1",
                SyncStep.GRAMMAR_READING + " 1", SyncStep.GRAMMAR_READING + " 1", SyncStep.GRAMMAR_READING + " 1",
                SyncStep.GRAMMAR_SAVING + " 1",
                SyncStep.VOCABULARY_READING + " 0", SyncStep.VOCABULARY_READING + " 0",
                SyncStep.VOCABULARY_READING + " 0", SyncStep.VOCABULARY_READING + " 0",
                SyncStep.VOCABULARY_READING + " 0", SyncStep.VOCABULARY_READING + " 1",
                SyncStep.VOCABULARY_READING + " 2",
                SyncStep.VOCABULARY_SAVING + " 2");
    }

    @Test
    void tooManyRequestsAreWaitedOut() throws Exception {
        pages.put("beginner GrammarPoint 1", page(1, grammar(1, 1, "だ", "だ", "To be", "JLPT5")));
        tooMany.set(3);

        SyncResult result = bunproService.synchronize(language, KEY);

        assertThat(result.grammarUpdated()).isEqualTo(1);
        // 5 stages of grammar and 5 of vocabulary, the first asked 4 times
        assertThat(requests.get()).isEqualTo(13);
    }

    @Test
    void aBunproThatStaysBusyFails() {
        tooMany.set(100);

        assertThatThrownBy(() -> bunproService.synchronize(language, KEY))
                .isInstanceOfSatisfying(BunproException.class, e -> {
                    assertThat(e.isUnauthorized()).isFalse();
                    assertThat(e.getMessage()).contains("429");
                });
    }

    @Test
    void aRefusedKeyIsSaidSo() {
        assertThatThrownBy(() -> bunproService.synchronize(language, "wrong"))
                .isInstanceOfSatisfying(BunproException.class, e -> assertThat(e.isUnauthorized()).isTrue());
    }

    @Test
    void streaksBecomeLevels() {
        assertThat(List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12).stream().map(BunproServiceImpl::level))
                .containsExactly(SrsLevel.APPRENTICE_1, SrsLevel.APPRENTICE_1, SrsLevel.APPRENTICE_2,
                        SrsLevel.APPRENTICE_3, SrsLevel.APPRENTICE_4, SrsLevel.GURU_1, SrsLevel.GURU_2,
                        SrsLevel.MASTER, SrsLevel.MASTER, SrsLevel.MASTER, SrsLevel.ENLIGHTENED,
                        SrsLevel.ENLIGHTENED, SrsLevel.BURNED);
    }

    @Test
    void furiganaBecomeReadings() {
        assertThat(BunproServiceImpl.reading("七（なな）つ")).isEqualTo("ななつ");
        assertThat(BunproServiceImpl.reading("日（に）本（ほん）")).isEqualTo("にほん");
        assertThat(BunproServiceImpl.reading("お茶（ちゃ）")).isEqualTo("おちゃ");
        assertThat(BunproServiceImpl.reading("じっと")).isEqualTo("じっと");
        assertThat(BunproServiceImpl.reading("壊（こわ")).isNull();
        assertThat(BunproServiceImpl.jlpt("JLPT3")).contains(JlptLevel.N3);
        assertThat(BunproServiceImpl.jlpt("N1")).contains(JlptLevel.N1);
        assertThat(BunproServiceImpl.jlpt("Genki2-extra")).isEmpty();
    }
}
