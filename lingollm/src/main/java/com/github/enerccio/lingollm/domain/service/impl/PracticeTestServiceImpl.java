package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.DeckCardType;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.LessonItemRef.Role;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.ReviewRecord;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService.TestCallback;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonGenerationService.NothingToLearnException;
import com.github.enerccio.lingollm.domain.service.PracticeTestService;
import com.github.enerccio.lingollm.domain.service.ReviewRecordService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.dto.TestQuestionRequest;
import com.github.enerccio.lingollm.domain.service.impl.LessonGenerationServiceImpl.Exercise;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class PracticeTestServiceImpl implements PracticeTestService {

    /** The section of the questions in the test. */
    public static final String SECTION = "practice";

    @Autowired
    private WordService wordService;

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private ReviewRecordService reviewRecordService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private List<LanguageDefinitionService> definitions;

    // replaced by the tests for a choice they can foresee
    Random random = new Random();

    @Override
    @CommonTxReadOnly
    public List<SrsReview> pick(Language language) throws Exception {
        if (language == null || language.getId() == null) {
            return List.of();
        }
        List<List<SrsReview>> kinds = List.of(practised(grammarService.findAllForUser(language)),
                practised(wordService.findAllForUser(language)), practised(glyphService.findAllForUser(language)));
        Map<String, SrsReview> byKey = new LinkedHashMap<>();
        kinds.forEach(kind -> kind.forEach(review -> byKey.put(key(review), review)));

        List<SrsReview> chosen = new ArrayList<>();
        Set<String> taken = new HashSet<>();
        for (ReviewRecord wrong : reviewRecordService.findWrong(language, MISTAKE_DAYS, QUESTIONS * 10)) {
            if (chosen.size() >= MISTAKES) {
                break;
            }
            String key = key(wrong.getItemType(), wrong.getItemId(), wrong.getDirection());
            SrsReview review = byKey.get(key);
            if (review != null && taken.add(key)) {
                chosen.add(review);
            }
        }

        List<List<SrsReview>> orders = new ArrayList<>();
        for (List<SrsReview> kind : kinds) {
            orders.add(weightedOrder(kind.stream().filter(review -> !taken.contains(key(review))).toList(), random));
        }
        int[] next = new int[orders.size()];
        boolean added = true;
        while (chosen.size() < QUESTIONS && added) {
            added = false;
            for (int i = 0; i < orders.size() && chosen.size() < QUESTIONS; i++) {
                if (next[i] < orders.get(i).size()) {
                    chosen.add(orders.get(i).get(next[i]++));
                    added = true;
                }
            }
        }
        return List.copyOf(chosen);
    }

    /** The items the learner has practised, each direction of a word or glyph on its own. */
    private static List<SrsReview> practised(List<? extends SrsEntity> items) {
        List<SrsReview> practised = new ArrayList<>();
        for (SrsEntity item : items) {
            for (SrsDirection direction : SrsDirection.values()) {
                if ((direction == SrsDirection.FORWARD || item.isReversible())
                        && item.getSrsLevel(direction) != SrsLevel.NONE) {
                    practised.add(new SrsReview(item, direction));
                }
            }
        }
        return practised;
    }

    /**
     * The items in a random order where an item of a lower SRS level tends to come earlier: each one gets a random key
     * {@code u^(1/weight)} (weighted sampling without replacement), the weight falling with the stage of the level.
     */
    static List<SrsReview> weightedOrder(List<SrsReview> items, Random random) {
        List<Map.Entry<Double, SrsReview>> keyed = new ArrayList<>();
        for (SrsReview item : items) {
            double weight = 1.0 / (1 + Math.max(0, item.level().getStage()));
            keyed.add(Map.entry(Math.pow(random.nextDouble(), 1 / weight), item));
        }
        keyed.sort(Collections.reverseOrder(Map.Entry.comparingByKey()));
        return keyed.stream().map(Map.Entry::getValue).toList();
    }

    private static String key(SrsReview review) {
        return key(ReviewRecord.typeOf(review.item()), review.item().getId(), review.direction());
    }

    private static String key(DeckCardType type, Long id, SrsDirection direction) {
        return type + ":" + id + ":" + (direction == null ? SrsDirection.FORWARD : direction);
    }

    @Override
    @NoTx
    public CancellationToken create(Language language, AI ai, String name, TestCallback callback) throws Exception {
        if (language == null || language.getId() == null || ai == null || callback == null) {
            throw new IllegalArgumentException("A stored profile, an AI and a callback are required");
        }
        Language profile = languageService.find(language);
        List<SrsReview> picked = pick(profile);
        if (picked.isEmpty()) {
            throw new NothingToLearnException();
        }
        LanguageDefinitionService definition = definitions.stream()
                .filter(candidate -> candidate.getLanguage() == profile.getLanguage())
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No definition of " + profile.getLanguage()));
        List<LessonItemRef> items = picked.stream()
                .map(review -> LessonItemRef.of(review.item(), Role.REVIEW, review.direction()))
                .toList();
        List<SrsEntity> entities = picked.stream().map(SrsReview::item).toList();
        List<TestQuestionRequest> requests = new ArrayList<>();
        for (Exercise exercise : LessonGenerationServiceImpl.exercises(profile.getLanguage(), profile.getUserGrade(),
                items, entities)) {
            TestQuestionRequest request = new TestQuestionRequest(SECTION, exercise.type(), exercise.notes());
            request.setLevel(exercise.level());
            requests.add(request);
        }
        return definition.createTest(profile, ai, name, TestType.REGULAR, requests,
                instructions(profile, knownWords(profile)), callback);
    }

    /** A sample of the words the learner knows well (guru level or above). */
    private List<String> knownWords(Language profile) throws Exception {
        List<String> known = new ArrayList<>(wordService.findAllForUser(profile).stream()
                .filter(word -> word.getSrsLevel().getStage() >= SrsLevel.GURU_1.getStage())
                .map(Word::getName)
                .distinct()
                .toList());
        Collections.shuffle(known, random);
        return List.copyOf(known.subList(0, Math.min(KNOWN_WORDS, known.size())));
    }

    /** The instructions of the test as a whole: what it checks and which words to build the sentences of. */
    static String instructions(Language profile, List<String> knownWords) {
        CEFR level = profile.getUserGrade() != null ? profile.getUserGrade() : CEFR.A1;
        return "This test checks what the learner has practised so far; their level is " + level.name() + ". The "
                + "notes of every question say which item it checks: the question must check exactly that, and its "
                + "correct answer must need it. Do not teach anything new: use only grammar and words of the learner's "
                + "level or below."
                + (knownWords.isEmpty() ? "" : " Build the sentences from the items of the test and above all from "
                + "these words the learner knows: " + String.join(", ", knownWords) + ".");
    }
}
