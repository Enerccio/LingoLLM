package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LessonItemService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.dto.LessonItemRequest;
import com.github.enerccio.lingollm.domain.service.dto.LessonItems;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

public class LessonItemServiceImpl implements LessonItemService {

    @Autowired
    private WordService wordService;

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private StatisticsService statisticsService;

    @Override
    @CommonTxReadOnly
    public LessonItems pick(Language language, List<Word> defaultWords, LessonItemRequest request) throws Exception {
        if (language == null || language.getId() == null) {
            return new LessonItems(List.of(), List.of(), List.of(), List.of());
        }
        List<Word> storedWords = wordService.findAllForUser(language);
        List<SrsReview> reviews = reviews(language, request.reviews());
        return new LessonItems(newGrammar(language, request.newGrammar()),
                newWords(language, storedWords, defaultWords, request.newWords()),
                reviews,
                knownWords(language, storedWords, reviews, request.knownWords()));
    }

    private List<Grammar> newGrammar(Language language, int limit) throws Exception {
        if (limit <= 0) {
            return List.of();
        }
        return grammarService.findAllForUser(language).stream()
                .filter(point -> point.getSrsLevel() == SrsLevel.NONE)
                .sorted(Comparator.comparing(Grammar::getLevel, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Grammar::getId))
                .limit(limit)
                .toList();
    }

    private List<Word> newWords(Language language, List<Word> storedWords, List<Word> defaultWords, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        Map<String, Word> words = new LinkedHashMap<>();
        for (Word word : defaultWords) {
            words.putIfAbsent(word.getKey(), word);
        }
        for (Word word : storedWords) {
            words.put(word.getKey(), word);
        }
        long profile = language.getId();
        return words.values().stream()
                .filter(word -> word.getSrsLevel() == SrsLevel.NONE)
                .sorted(Comparator.comparing(Word::getLevel, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparingLong(word -> shuffleKey(profile, word.getKey()))
                        .thenComparing(Word::getKey))
                .limit(limit)
                .toList();
    }

    /** The reviews due by the end of today, both ways, the longest overdue first. */
    private List<SrsReview> reviews(Language language, int limit) throws Exception {
        if (limit <= 0) {
            return List.of();
        }
        LocalDate tomorrow = statisticsService.today().plusDays(1);
        Date by = Date.from(tomorrow.atStartOfDay(statisticsService.getClock().getZone()).toInstant());
        List<SrsReview> due = new ArrayList<>();
        for (SrsDirection direction : SrsDirection.values()) {
            for (SrsEntity item : wordService.findDue(language, by, limit, direction)) {
                due.add(new SrsReview(item, direction));
            }
            for (SrsEntity item : glyphService.findDue(language, by, limit, direction)) {
                due.add(new SrsReview(item, direction));
            }
            for (SrsEntity item : grammarService.findDue(language, by, limit, direction)) {
                due.add(new SrsReview(item, direction));
            }
        }
        due.sort(Comparator.comparing(SrsReview::due));
        return List.copyOf(due.subList(0, Math.min(limit, due.size())));
    }

    private List<Word> knownWords(Language language, List<Word> storedWords, List<SrsReview> reviews, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        Set<SrsEntity> reviewed = new HashSet<>(reviews.stream().map(SrsReview::item).toList());
        List<Word> known = new ArrayList<>(storedWords.stream()
                .filter(word -> word.getSrsLevel().getStage() >= SrsLevel.GURU_1.getStage())
                .filter(word -> !reviewed.contains(word))
                .toList());
        Collections.shuffle(known, new Random(Objects.hash(language.getId(), statisticsService.today().toEpochDay())));
        return List.copyOf(known.subList(0, Math.min(limit, known.size())));
    }

    @Override
    @CommonTxReadOnly
    public List<SrsEntity> resolve(Language language, List<LessonItemRef> refs, List<Word> defaultWords) throws Exception {
        Map<String, Word> defaults = new HashMap<>();
        for (Word word : defaultWords == null ? List.<Word>of() : defaultWords) {
            defaults.putIfAbsent(word.getKey(), word);
        }
        List<SrsEntity> items = new ArrayList<>();
        for (LessonItemRef ref : refs) {
            items.add(resolve(language, ref, defaults));
        }
        return items;
    }

    private SrsEntity resolve(Language language, LessonItemRef ref, Map<String, Word> defaults) throws Exception {
        return switch (ref.type()) {
            case WORD -> {
                String key = Word.key(ref.name(), ref.reading());
                Word word = wordService.findByNames(language, List.of(ref.name())).stream()
                        .filter(stored -> stored.getKey().equals(key)).findFirst()
                        .orElse(defaults.get(key));
                if (word == null) {
                    word = new Word();
                    word.setName(ref.name());
                    word.setReading(ref.reading());
                    if (StringUtils.isNotBlank(ref.meaning())) {
                        word.setMeanings(List.of(ref.meaning().split(",\\s*")));
                    }
                }
                yield word;
            }
            case GLYPH -> {
                List<Glyph> glyphs = ref.script() == null ? List.of()
                        : glyphService.findByNames(language, ref.script(), List.of(ref.name()));
                yield glyphs.isEmpty() ? null : glyphs.getFirst();
            }
            case GRAMMAR -> grammarService.findByName(language, ref.name()).orElse(null);
        };
    }

    /** An order of the words of the same level that is stable for a profile but differs between profiles. */
    private static long shuffleKey(long profile, String key) {
        long z = profile * 0x9E3779B97F4A7C15L + key.hashCode();
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
