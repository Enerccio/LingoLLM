package com.github.enerccio.lingollm.domain.service.impl.languages;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.factories.TestQuestionFactory;
import com.github.enerccio.lingollm.domain.factories.impl.KanjiReadingFactory;
import com.github.enerccio.lingollm.domain.service.dto.TestQuestionRequest;
import com.github.enerccio.lingollm.domain.service.impl.BaseLanguageDefinitionService;
import com.github.enerccio.lingollm.ui.lang.languages.common.LanguageString;
import com.github.enerccio.lingollm.ui.lang.languages.common.LanguageStringBuilder;
import com.github.enerccio.lingollm.ui.lang.languages.common.LanguageStrings;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Furigana;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JlptLevel;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.KanaAlignment;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Japanese: the application shows furigana over every kanji. The model writes the questions as plain text and a pass of
 * its own, after the questions are written, adds the furigana to the texts that have kanji. The
 * level test ends with {@value #KANJI_QUESTIONS} questions about the reading of a kanji in a sentence.
 */
public class JapaneseLanguageDefinitionServiceImpl extends BaseLanguageDefinitionService {

    private static final String TARGET_KANJI = "targetKanji";
    private static final String READING = "reading";

    public static final String SECTION_KANJI = "kanji";
    public static final int KANJI_QUESTIONS = 10;

    public JapaneseLanguageDefinitionServiceImpl() {
        super(Languages.JAPANESE);
    }

    /**
     * The questions are written as plain text: the readings are a pass of their own after the questions, see
     * {@link #annotatedTextSchema()}.
     */
    @Override
    protected void customizeLanguageStringSchema(ObjectNode schema) {
        schema.removeAll();
        schema.put("type", "object");
        schema.put("description", "A text, written as a Japanese writes it, without furigana");
        schema.putObject("properties").putObject(LanguageStrings.RAW_STRING).put("type", "string").put("minLength", 1)
                .put("description", "The text itself, plain, without furigana, readings or any markup");
        schema.putArray("required").add(LanguageStrings.RAW_STRING);
        schema.put("additionalProperties", false);
    }

    @Override
    public String getLanguageStringInstructions() {
        return """
                Every text is an object {"rawString": "..."}: the text as a Japanese writes it (kanji and kana), never romaji. Do
                not write readings or furigana, they are added later.""";
    }

    // --- the furigana pass ---

    @Override
    protected boolean needsAnnotation(String text) {
        return hasKanji(text);
    }

    /**
     * The model writes every text again in kana (the kanji replaced by their reading, everything else as it is), which
     * is a task it knows well; {@link #readAnnotatedText} lines it up with the text ({@link KanaAlignment}).
     */
    @Override
    protected ObjectNode annotatedTextSchema() {
        ObjectNode schema = JsonNodeFactory.instance.objectNode();
        schema.put("type", "object");
        schema.put("description", "The reading of a text");
        schema.putObject("properties").putObject(READING).put("type", "string").put("minLength", 1)
                .put("description", "The text again, character for character, with every kanji replaced by its reading in hiragana");
        schema.putArray("required").add(READING);
        schema.put("additionalProperties", false);
        return schema;
    }

    /** The words a question asks the reading of: their furigana must not be split, or the question would give it away. */
    @Override
    protected Set<String> wholeWords(JsonArray questions) {
        Set<String> words = new LinkedHashSet<>();
        for (JsonElement question : questions) {
            if (question.isJsonObject() && question.getAsJsonObject().has(TARGET_KANJI)
                    && question.getAsJsonObject().get(TARGET_KANJI).isJsonPrimitive()) {
                String word = question.getAsJsonObject().get(TARGET_KANJI).getAsString();
                if (hasKanji(word)) {
                    words.add(word);
                }
            }
        }
        return words;
    }

    /**
     * Makes the furigana of the text from its reading: the text is lined up with it ({@link KanaAlignment}), every run of
     * kanji gets the kana between the characters around it. The words a question asks the reading of are one run each,
     * kana inside them too, so their furigana is never split.
     */
    @Override
    protected LanguageString readAnnotatedText(JsonElement answer, String expected, Set<String> wholeWords, List<String> problems) {
        JsonElement reading = answer != null && answer.isJsonObject() ? answer.getAsJsonObject().get(READING) : null;
        if (reading == null || !reading.isJsonPrimitive() || reading.getAsString().isBlank()) {
            problems.add("no reading");
            return null;
        }
        List<KanaAlignment.Reading> readings;
        try {
            readings = KanaAlignment.align(expected, reading.getAsString(), wholeWords);
        } catch (KanaAlignment.MismatchException e) {
            problems.add(e.getMessage());
            return null;
        }
        LanguageStringBuilder builder = LanguageString.builder().append(expected);
        for (KanaAlignment.Reading furigana : readings) {
            Furigana.annotate(builder, furigana.start(), furigana.end(), furigana.kana());
        }
        return builder.build();
    }

    private static boolean hasKanji(String text) {
        return text.codePoints().anyMatch(codePoint -> Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.HAN);
    }



    @Override
    protected Map<String, TestQuestionFactory> questionKinds() {
        Map<String, TestQuestionFactory> kinds = super.questionKinds();
        KanjiReadingFactory factory = new KanjiReadingFactory();
        kinds.put(handlerName(factory), factory);
        return kinds;
    }

    /**
     * The kanji questions grow harder with their levels, spread over A1-C2: the target is a kanji of the JLPT level that
     * is about the CEFR level of the question.
     */
    @Override
    protected List<TestQuestionRequest> questionsAtEnd() {
        String type = handlerName(new KanjiReadingFactory());
        List<CEFR> levels = spreadLevels(KANJI_QUESTIONS);
        List<TestQuestionRequest> requests = new ArrayList<>();
        for (CEFR level : levels) {
            TestQuestionRequest request = new TestQuestionRequest(SECTION_KANJI, type,
                    "the target is a kanji (or a word of kanji) of the JLPT level " + jlptOf(level));
            request.setLevel(level);
            requests.add(request);
        }
        return requests;
    }

    /** The JLPT level that is about the CEFR one. */
    static JlptLevel jlptOf(CEFR level) {
        return switch (level) {
            case A1 -> JlptLevel.N5;
            case A2 -> JlptLevel.N4;
            case B1 -> JlptLevel.N3;
            case B2 -> JlptLevel.N2;
            case C1, C2 -> JlptLevel.N1;
        };
    }

}
