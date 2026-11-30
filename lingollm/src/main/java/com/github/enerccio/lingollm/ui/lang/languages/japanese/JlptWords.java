package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.domain.model.impl.Word;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The JLPT word lists (N5 to N1, about 8000 words), loaded once from {@code japanese/jlpt-words.csv} on the classpath
 * when first used. The lists are not official (the JLPT has published none since 2010), see
 * {@code jlpt-words.LICENSE} for where they come from. A word keeps the easiest level whose list has it.
 * <p>
 * {@link #lookup} finds a word by any of its forms or readings, with or without the {@code ～} the lists put before
 * suffixes; {@link #level} gives its JLPT level.
 */
public final class JlptWords {

    private static final String RESOURCE = "/japanese/jlpt-words.csv";

    /** Separates the forms or readings of one word in a column. */
    private static final String VARIANT_SEPARATOR = ";";

    private static final class Holder {
        static final JlptWords INSTANCE = new JlptWords();
    }

    public static JlptWords getInstance() {
        return Holder.INSTANCE;
    }

    /** Easiest level (N5) first, then the order of the file. */
    public static final Comparator<WordDef> BY_JLPT =
            Comparator.comparing(WordDef::jlpt).thenComparingInt(WordDef::index);

    private final List<WordDef> all;
    private final Map<String, List<WordDef>> byText = new HashMap<>();

    private JlptWords() {
        // by the usual form and reading, the key of a stored word: rows with the same one are one word (キロ is
        // in the lists as a kilogram and as a kilometre)
        Map<String, WordDef> defs = new LinkedHashMap<>();
        try (InputStream in = JlptWords.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Missing classpath resource " + RESOURCE);
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line = reader.readLine(); // header: expression,reading,meaning,jlpt
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                List<String> row = Joyo.parseCsvLine(line);
                List<String> forms = variants(row.get(0));
                if (forms.isEmpty()) {
                    continue;
                }
                JlptLevel level = JlptLevel.fromNumber(Integer.parseInt(row.get(3).trim()))
                        .orElseThrow(() -> new IllegalStateException("Bad JLPT level in " + RESOURCE + ": " + row));
                WordDef def = new WordDef(defs.size(), forms, variants(row.get(1)), meanings(row.get(2)), level);
                defs.merge(Word.key(def.expression(), def.reading()), def, JlptWords::merge);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        this.all = List.copyOf(defs.values());
        for (WordDef def : all) {
            Set<String> keys = new LinkedHashSet<>();
            def.forms().forEach(form -> keys.add(normalize(form)));
            def.readings().forEach(reading -> keys.add(normalize(reading)));
            for (String key : keys) {
                byText.computeIfAbsent(key, k -> new ArrayList<>()).add(def);
            }
        }
    }

    /** All words, in the order of the file (N5 first). */
    public List<WordDef> all() {
        return all;
    }

    /** The words of one level. */
    public List<WordDef> byLevel(JlptLevel level) {
        return all.stream().filter(def -> def.jlpt() == level).toList();
    }

    /**
     * The words written or read as the text (a form or a reading, {@code ～} ignored), easiest first; a reading in kana
     * can match several words ({@code はし}: 橋 and 箸).
     */
    public List<WordDef> lookup(String text) {
        if (text == null) {
            return List.of();
        }
        List<WordDef> found = byText.getOrDefault(normalize(text), List.of());
        return found.stream().sorted(BY_JLPT).toList();
    }

    /**
     * The word written as the expression with the reading; with a {@code null} reading the easiest word written so.
     * A reading that does not match falls back to the form alone.
     */
    public Optional<WordDef> find(String expression, String reading) {
        List<WordDef> found = lookup(expression);
        if (reading != null) {
            String key = normalize(reading);
            Optional<WordDef> exact = found.stream()
                    .filter(def -> def.readings().stream().anyMatch(r -> normalize(r).equals(key)))
                    .findFirst();
            if (exact.isPresent()) {
                return exact;
            }
        }
        return found.stream().findFirst();
    }

    /**
     * The word written as the form (one of its forms, not a reading) and read as one of the readings; the easiest when
     * several match. Unlike {@link #find} nothing is guessed: はし with the reading はし is no word (橋 and 箸 are
     * written with kanji).
     */
    public Optional<WordDef> findExact(String form, Collection<String> readings) {
        if (form == null) {
            return Optional.empty();
        }
        String key = normalize(form);
        Set<String> wanted = new HashSet<>();
        readings.forEach(reading -> wanted.add(normalize(reading)));
        return lookup(form).stream()
                .filter(def -> def.forms().stream().anyMatch(f -> normalize(f).equals(key)))
                .filter(def -> def.readings().stream().anyMatch(r -> wanted.contains(normalize(r))))
                .findFirst();
    }

    /** The JLPT level of the word (by a form or a reading); the easiest when several words match. */
    public Optional<JlptLevel> level(String text) {
        return lookup(text).stream().map(WordDef::jlpt).findFirst();
    }

    /** One word of two rows: the place and level of the first (the file has the easier levels first), all the rest. */
    private static WordDef merge(WordDef first, WordDef second) {
        return new WordDef(first.index(), union(first.forms(), second.forms()), union(first.readings(), second.readings()),
                union(first.meanings(), second.meanings()),
                first.jlpt().isEasierOrEqual(second.jlpt()) ? first.jlpt() : second.jlpt());
    }

    private static List<String> union(List<String> a, List<String> b) {
        Set<String> values = new LinkedHashSet<>(a);
        values.addAll(b);
        return List.copyOf(values);
    }

    /** The text without the {@code ～}of a suffix or prefix and the spaces around it. */
    static String normalize(String text) {
        return text.replace("～", "").replace("〜", "").strip();
    }

    /** The values of a column of variants ({@code 足; 脚}). */
    static List<String> variants(String column) {
        return Arrays.stream(column.split(VARIANT_SEPARATOR))
                .map(String::strip)
                .filter(value -> !value.isEmpty())
                .toList();
    }

    /** The meanings of the column, separated by commas outside parentheses ({@code to meet, to see}). */
    static List<String> meanings(String column) {
        List<String> meanings = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int depth = 0;
        for (char c : column.toCharArray()) {
            if (c == '(') {
                depth++;
            } else if (c == ')' && depth > 0) {
                depth--;
            }
            if ((c == ',' || c == ';') && depth == 0) {
                addMeaning(meanings, current);
            } else {
                current.append(c);
            }
        }
        addMeaning(meanings, current);
        return meanings;
    }

    private static void addMeaning(List<String> meanings, StringBuilder current) {
        String meaning = current.toString().strip();
        if (!meaning.isEmpty()) {
            meanings.add(meaning);
        }
        current.setLength(0);
    }
}
