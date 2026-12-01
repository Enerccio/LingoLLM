package com.github.enerccio.lingollm.domain.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.collections.NoteCategory;
import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.factories.TestQuestionFactory;
import com.github.enerccio.lingollm.domain.factories.impl.KanjiReadingFactory;
import com.github.enerccio.lingollm.domain.factories.impl.SingleChoiceFactory;
import com.github.enerccio.lingollm.domain.factories.impl.WordOrderQuestionFactory;
import com.github.enerccio.lingollm.domain.factories.impl.WritingQuestionFactory;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.LessonItemRef.Role;
import com.github.enerccio.lingollm.domain.model.SrsEntity;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.UserNote;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService.TestCallback;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.UserNoteService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.domain.service.LessonGenerationService;
import com.github.enerccio.lingollm.domain.service.LessonItemService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.TestService;
import com.github.enerccio.lingollm.domain.service.dto.LessonItemRequest;
import com.github.enerccio.lingollm.domain.service.dto.LessonItems;
import com.github.enerccio.lingollm.domain.service.dto.TestQuestionRequest;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.service.InferenceService.InferenceResultCallback;
import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.github.enerccio.llm.commons.domain.service.TemplateService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.domain.service.structured.SchemaCheck;
import com.github.enerccio.llm.commons.domain.service.structured.StructuredOutputs;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.context.request.RequestAttributes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class LessonGenerationServiceImpl implements LessonGenerationService {

    private static final Logger log = LoggerFactory.getLogger(LessonGenerationServiceImpl.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    /** How many times the model is asked for the explanation before the lesson fails. */
    public static final int MAX_ATTEMPTS = 3;
    /** The section of the exercises in the requests of the test. */
    public static final String SECTION = "lesson";

    /**
     * How many of the new grammar points and words of a lesson the model always chooses itself (the vetted ones, from
     * the Grammar tab and the word lists of the language, fill the rest of {@link LessonItemRequest#DAILY}).
     */
    public static final int SUGGESTED_GRAMMAR = 1;
    public static final int SUGGESTED_WORDS = 2;
    /** How many of the words the learner knows the prompt names as words not to choose. */
    static final int AVOIDED_WORDS = 300;
    /** The longest name of a word (its column). */
    static final int MAX_WORD_NAME = 64;

    private static final String SINGLE = typeOf(new SingleChoiceFactory());
    private static final String WORD_ORDER = typeOf(new WordOrderQuestionFactory());
    private static final String WRITING = typeOf(new WritingQuestionFactory());
    private static final String KANJI_READING = typeOf(new KanjiReadingFactory());

    @Autowired
    private LessonItemService lessonItemService;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private WordService wordService;

    @Autowired
    private TestService testService;

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private TemplateService templateService;

    @Autowired
    private InferenceServices inferenceServices;

    @Autowired
    private List<LanguageDefinitionService> definitions;

    @Autowired
    private UserNoteService noteService;

    @Override
    @NoTx
    public CancellationToken createLesson(Language language, AI ai, LessonKind kind, String focus,
                                          List<Word> defaultWords, LessonCallback callback) throws Exception {
        Language profile = profileOf(language, ai, callback);
        LessonItemRequest daily = LessonItemRequest.DAILY;
        // the vetted items leave room for what the model chooses itself
        LessonItemRequest vetted = new LessonItemRequest(Math.max(0, daily.newGrammar() - SUGGESTED_GRAMMAR),
                Math.max(0, daily.newWords() - SUGGESTED_WORDS), daily.reviews(), daily.knownWords());
        LessonItems picked = lessonItemService.pick(profile, defaults(defaultWords), vetted);
        Generation generation = new Generation(profile, ai, kind == null ? LessonKind.DAILY : kind, callback);
        picked.newGrammar().forEach(item -> generation.add(item, Role.NEW));
        picked.newWords().forEach(item -> generation.add(item, Role.NEW));
        picked.reviews().forEach(review -> generation.add(review.item(), Role.REVIEW, review.direction()));
        generation.knownWords = picked.knownWords().stream().map(Word::getName).toList();
        generation.focus = StringUtils.trimToEmpty(focus);
        generation.notes = plannerNotes(profile);
        generation.suggestGrammar = daily.newGrammar() - picked.newGrammar().size();
        generation.suggestWords = daily.newWords() - picked.newWords().size();
        generation.defaultWords = defaults(defaultWords);
        generation.knownGrammar = grammarService.findAllForUser(profile).stream().map(Grammar::getName).toList();
        generation.avoidedWords = wordService.findAllForUser(profile).stream()
                .filter(word -> word.getSrsLevel() != SrsLevel.NONE)
                .map(Word::getName).distinct().limit(AVOIDED_WORDS).toList();
        generation.sendExplanation();
        return generation.token;
    }

    /** The notes of the profile marked for the lesson planner: category, title and text (on one line). */
    private List<Map<String, Object>> plannerNotes(Language profile) throws Exception {
        List<Map<String, Object>> notes = new ArrayList<>();
        for (UserNote note : noteService.findForLessonPlanner(profile)) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("category", (note.getCategory() == null ? NoteCategory.OTHER : note.getCategory()).getPromptName());
            map.put("title", StringUtils.normalizeSpace(StringUtils.defaultString(note.getTitle())));
            map.put("text", StringUtils.normalizeSpace(StringUtils.defaultString(note.getText())));
            notes.add(map);
        }
        return notes;
    }

    @Override
    @NoTx
    public CancellationToken createPractice(Lesson source, AI ai, List<Word> defaultWords, LessonCallback callback)
            throws Exception {
        Lesson lesson = source == null || source.getId() == null ? null : lessonService.find(source.getId());
        if (lesson == null) {
            throw new IllegalArgumentException("No such lesson");
        }
        Language profile = profileOf(lesson.getLanguage(), ai, callback);
        Generation generation = new Generation(profile, ai, LessonKind.PRACTICE, callback);
        addResolved(generation, profile, lesson.getItems(), defaultWords);
        generation.knownWords = knownWords(profile, defaultWords);
        generation.title = lesson.getTitle();
        generation.explanation = lesson.getExplanation();
        generation.sendExercises();
        return generation.token;
    }

    @Override
    @NoTx
    public CancellationToken createMistakesLesson(Language language, AI ai, List<Word> defaultWords,
                                                  LessonCallback callback) throws Exception {
        Language profile = profileOf(language, ai, callback);
        Generation generation = new Generation(profile, ai, LessonKind.MISTAKES, callback);
        addResolved(generation, profile, lessonService.findMistakes(profile, LessonItemRequest.DAILY.reviews()),
                defaultWords);
        generation.knownWords = knownWords(profile, defaultWords);
        generation.sendExplanation();
        return generation.token;
    }

    /** The profile, loaded; fails when something is missing. */
    private Language profileOf(Language language, AI ai, LessonCallback callback) throws Exception {
        if (language == null || ai == null || callback == null) {
            throw new IllegalArgumentException("A language, an AI and a callback are required");
        }
        Language profile = languageService.find(language);
        if (profile == null) {
            throw new IllegalArgumentException("No such profile");
        }
        return profile;
    }

    private static List<Word> defaults(List<Word> defaultWords) {
        return defaultWords == null ? List.of() : defaultWords;
    }

    /** Adds the items the references stand for, without those that can't be found any more. */
    private void addResolved(Generation generation, Language profile, List<LessonItemRef> refs, List<Word> defaultWords)
            throws Exception {
        List<SrsEntity> entities = lessonItemService.resolve(profile, refs, defaults(defaultWords));
        for (int i = 0; i < refs.size(); i++) {
            if (entities.get(i) != null) {
                generation.add(entities.get(i), refs.get(i));
            }
        }
        if (generation.items.isEmpty()) {
            throw new NothingToLearnException();
        }
    }

    private List<String> knownWords(Language profile, List<Word> defaultWords) throws Exception {
        LessonItemRequest request = new LessonItemRequest(0, 0, 0, LessonItemRequest.DAILY.knownWords());
        return lessonItemService.pick(profile, defaults(defaultWords), request).knownWords().stream()
                .map(Word::getName).toList();
    }

    /** The name the model writes as the type of a question of the factory. */
    private static String typeOf(TestQuestionFactory factory) {
        return factory.createHandler(new Test(), new TestQuestion()).getLlmTypeName();
    }

    /** The schema of the explanation: a title and the text. */
    static ObjectNode explanationSchema() {
        return explanationSchema(false);
    }

    /**
     * The schema of the explanation, with the new grammar points ({@value #NEW_GRAMMAR}) and words ({@value #NEW_WORDS})
     * the model chose itself when {@code suggestions}. Every property is required (strict structured outputs).
     */
    static ObjectNode explanationSchema(boolean suggestions) {
        ObjectNode schema = JSON.createObjectNode();
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        properties.putObject("title").put("type", "string").put("minLength", 1);
        properties.putObject("explanation").put("type", "string").put("minLength", 1);
        ArrayNode required = schema.putArray("required").add("title").add("explanation");
        if (suggestions) {
            ObjectNode grammar = item(properties.putObject(NEW_GRAMMAR), "The new grammar points you chose");
            ObjectNode grammarProperties = grammar.putObject("properties");
            grammarProperties.putObject("name").put("type", "string").put("minLength", 1);
            grammarProperties.putObject("reading").put("type", "string");
            grammarProperties.putObject("meaning").put("type", "string");
            levelProperty(grammarProperties);
            grammarProperties.putObject("explanation").put("type", "string");
            grammarProperties.putObject("examples").put("type", "array").putObject("items").put("type", "string");
            grammar.putArray("required").add("name").add("reading").add("meaning").add("level").add("explanation")
                    .add("examples");
            ObjectNode word = item(properties.putObject(NEW_WORDS), "The new words you chose");
            ObjectNode wordProperties = word.putObject("properties");
            wordProperties.putObject("name").put("type", "string").put("minLength", 1).put("maxLength", MAX_WORD_NAME);
            wordProperties.putObject("reading").put("type", "string");
            wordProperties.putObject("meanings").put("type", "array").putObject("items").put("type", "string");
            levelProperty(wordProperties);
            word.putArray("required").add("name").add("reading").add("meanings").add("level");
            required.add(NEW_GRAMMAR).add(NEW_WORDS);
        }
        schema.put("additionalProperties", false);
        return schema;
    }

    static final String NEW_GRAMMAR = "newGrammar";
    static final String NEW_WORDS = "newWords";

    /** Makes the property an array of objects and returns the schema of its items. */
    private static ObjectNode item(ObjectNode property, String description) {
        property.put("type", "array").put("description", description);
        ObjectNode items = property.putObject("items");
        items.put("type", "object");
        items.put("additionalProperties", false);
        return items;
    }

    private static void levelProperty(ObjectNode properties) {
        ArrayNode levels = properties.putObject("level").put("type", "string").putArray("enum");
        for (CEFR level : CEFR.values()) {
            levels.add(level.name());
        }
    }

    /**
     * The exercises: two for a new grammar point (word order, then a choice), one for a new word (a choice) and one for
     * a review (a choice, a word order or a writing in turn; for a kanji of Japanese the reading of the kanji).
     */
    static List<Exercise> exercises(Languages language, CEFR learner, List<LessonItemRef> items, List<SrsEntity> entities) {
        List<Exercise> exercises = new ArrayList<>();
        int review = 0;
        for (int i = 0; i < items.size(); i++) {
            LessonItemRef item = items.get(i);
            CEFR level = levelOf(entities.get(i), learner);
            String what = item.describe();
            if (item.role() == Role.NEW) {
                switch (item.type()) {
                    case GRAMMAR -> {
                        exercises.add(new Exercise(i, WORD_ORDER, level, "Practises " + what
                                + ", new to the learner. The sentence uses the grammar point."));
                        exercises.add(new Exercise(i, SINGLE, level, "Practises " + what
                                + ", new to the learner. The correct choice is the one that uses the grammar point right."));
                    }
                    case WORD, GLYPH -> exercises.add(new Exercise(i, SINGLE, level, "Practises " + what
                            + ", new to the learner. Answering needs knowing what it means."));
                }
                continue;
            }
            if (item.isReverse()) {
                // the writing is the answer: a glyph is picked among others, a word written
                exercises.add(new Exercise(i, item.type() == LessonItemRef.Type.GLYPH ? SINGLE : WRITING, level,
                        "Reviews " + what + ". The question gives the reading and the meaning, never the writing;"
                                + " the answer is how it is written."));
                continue;
            }
            String type;
            if (item.type() == LessonItemRef.Type.GLYPH) {
                type = language == Languages.JAPANESE && item.script() == GlyphScript.KANJI ? KANJI_READING : SINGLE;
            } else {
                type = switch (review % 3) {
                    case 0 -> SINGLE;
                    case 1 -> WORD_ORDER;
                    default -> WRITING;
                };
                review++;
            }
            exercises.add(new Exercise(i, type, level, "Reviews " + what + ". Answering needs knowing it."));
        }
        return exercises;
    }

    private static CEFR levelOf(SrsEntity entity, CEFR learner) {
        CEFR level = switch (entity) {
            case Word word -> word.getLevel();
            case Grammar grammar -> grammar.getLevel();
            default -> null;
        };
        if (level != null) {
            return level;
        }
        return learner == null ? CEFR.A1 : learner;
    }

    /** One question of the exercises: the index of the item it practises, its kind, its level and its notes. */
    record Exercise(int item, String type, CEFR level, String notes) {
    }

    /** The writing of one lesson: the explanation, then the exercises. */
    private final class Generation {
        final Language profile;
        final AI ai;
        final LessonKind kind;
        final LanguageDefinitionService definition;
        final List<LessonItemRef> items = new ArrayList<>();
        final List<SrsEntity> entities = new ArrayList<>();
        List<String> knownWords = List.of();
        // what the model chooses itself (only a lesson of new items): how many, what it must not choose
        int suggestGrammar;
        int suggestWords;
        List<Word> defaultWords = List.of();
        List<String> knownGrammar = List.of();
        List<String> avoidedWords = List.of();
        // what the learner wants the lesson to focus on, empty for nothing
        String focus = "";
        // the notes of the learner marked for the lesson planner, as prompt variables
        List<Map<String, Object>> notes = List.of();
        // the items it chose that are not stored yet, stored with the lesson
        final List<Grammar> newGrammar = new ArrayList<>();
        final List<Word> newWords = new ArrayList<>();
        final LessonCallback callback;
        final RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        final CancellationToken token = new CancellationToken();
        volatile CancellationToken current;

        int attempt;
        List<String> problems = List.of();
        String title;
        String explanation;

        Generation(Language profile, AI ai, LessonKind kind, LessonCallback callback) {
            this.profile = profile;
            this.ai = ai;
            this.kind = kind;
            this.definition = definitions.stream()
                    .filter(candidate -> candidate.getLanguage() == profile.getLanguage())
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("No definition of " + profile.getLanguage()));
            this.callback = callback;
            token.onCancel(() -> {
                CancellationToken inner = current;
                if (inner != null) {
                    inner.cancel();
                }
            });
        }

        void add(SrsEntity entity, Role role) {
            add(entity, role, SrsDirection.FORWARD);
        }

        void add(SrsEntity entity, Role role, SrsDirection direction) {
            entities.add(entity);
            items.add(LessonItemRef.of(entity, role, direction));
        }

        /** Adds an item of an earlier lesson as it was described there. */
        void add(SrsEntity entity, LessonItemRef ref) {
            entities.add(entity);
            items.add(ref);
        }

        List<String> described(Role role, boolean grammar) {
            List<String> described = new ArrayList<>();
            for (LessonItemRef item : items) {
                if (item.role() == role && (role == Role.REVIEW || grammar == (item.type() == LessonItemRef.Type.GRAMMAR))) {
                    described.add(item.describe());
                }
            }
            return described;
        }

        void sendExplanation() throws Exception {
            CEFR level = profile.getUserGrade() == null ? CEFR.A1 : profile.getUserGrade();
            Map<String, Object> variables = new LinkedHashMap<>();
            variables.put("language", StringUtils.capitalize(profile.getLanguage().name().toLowerCase()));
            variables.put("level", level.name());
            variables.put("levelDescription", level.getDescription());
            variables.put("newGrammar", described(Role.NEW, true));
            variables.put("newWords", described(Role.NEW, false));
            // a lesson of mistakes explains its items again instead of listing them as reviews
            boolean mistakes = kind == LessonKind.MISTAKES;
            variables.put("reviews", mistakes ? List.of() : described(Role.REVIEW, false));
            variables.put("mistakes", mistakes ? described(Role.REVIEW, false) : List.of());
            variables.put("knownWords", String.join(", ", knownWords));
            variables.put("suggest", isSuggesting());
            variables.put("suggestGrammar", suggestGrammar);
            variables.put("suggestWords", suggestWords);
            variables.put("knownGrammar", String.join(", ", knownGrammar));
            variables.put("avoidedWords", String.join(", ", avoidedWords));
            variables.put("focus", focus);
            variables.put("notes", notes);
            variables.put("problems", problems);
            String template = languageService.getCreateLessonPrompt(profile);
            if (StringUtils.isBlank(template)) {
                throw new IllegalStateException("There is no prompt for the lessons of " + profile.getLanguage());
            }
            String prompt = templateService.processTemplate(template, "createLessonPrompt", new PromptData(variables));
            log.debug("Asking for the explanation of a lesson of {} (attempt {})", profile.getLanguage(), attempt + 1);
            current = inferenceServices.forAI(ai).infer(List.of(LLMChatMessage.of(LLMRole.USER, prompt)), null,
                    explanationSchema(isSuggesting()), new InferenceResultCallback() {
                        @Override
                        public void onResult(String text, SchemaCheck check) {
                            step(() -> explanationWritten(text, check));
                        }

                        @Override
                        public void onCancel() {
                            cancelled();
                        }

                        @Override
                        public void onError(Throwable exception) {
                            fail(exception);
                        }
                    });
            if (token.isCancelled()) {
                current.cancel();
            }
        }

        void explanationWritten(String text, SchemaCheck check) throws Exception {
            if (token.isCancelled()) {
                cancelled();
                return;
            }
            List<String> errors = new ArrayList<>(check.valid() ? List.of() : check.errors());
            Suggestions suggestions = null;
            if (errors.isEmpty()) {
                JsonObject answer = JsonParser.parseString(StructuredOutputs.cleanJson(text)).getAsJsonObject();
                title = StringUtils.trimToNull(answer.get("title").getAsString());
                explanation = StringUtils.trimToNull(answer.get("explanation").getAsString());
                if (title == null) {
                    errors.add("/title: must not be blank");
                }
                if (explanation == null) {
                    errors.add("/explanation: must not be blank");
                }
                if (isSuggesting() && errors.isEmpty()) {
                    suggestions = suggestions(answer, errors);
                }
            }
            if (!errors.isEmpty()) {
                log.warn("The explanation of a lesson of {} was rejected (attempt {} of {}): {}", profile.getLanguage(),
                        attempt + 1, MAX_ATTEMPTS, errors);
                if (++attempt >= MAX_ATTEMPTS) {
                    throw new IllegalStateException("The model did not write the lesson: " + String.join("; ", errors));
                }
                problems = errors;
                sendExplanation();
                return;
            }
            if (suggestions != null) {
                accept(suggestions);
            }
            sendExercises();
        }

        boolean isSuggesting() {
            return suggestGrammar > 0 || suggestWords > 0;
        }

        /**
         * Reads what the model chose: at most as many as asked for, without what the lesson has and what the learner
         * knows. One the profile has but has not learned yet (stored, or a default word) is taught as it is; a new one
         * is stored with the lesson; one without a name (or a word name too long to store) is left out. A lesson that
         * ends up with nothing at all is a problem.
         */
        Suggestions suggestions(JsonObject answer, List<String> errors) throws Exception {
            Set<String> taken = new HashSet<>();
            for (LessonItemRef item : items) {
                taken.add(item.type() + ":" + normalized(item.name()) + ":" + normalized(
                        item.type() == LessonItemRef.Type.WORD ? item.reading() : ""));
            }
            Suggestions chosen = new Suggestions();
            JsonArray grammar = answer.has(NEW_GRAMMAR) ? answer.getAsJsonArray(NEW_GRAMMAR) : new JsonArray();
            for (int i = 0; i < grammar.size() && chosen.grammar.size() < suggestGrammar; i++) {
                JsonObject point = grammar.get(i).getAsJsonObject();
                String name = StringUtils.trimToNull(string(point, "name"));
                if (name == null) {
                    continue;
                }
                if (!taken.add(LessonItemRef.Type.GRAMMAR + ":" + normalized(name) + ":")) {
                    continue;
                }
                // the pattern as the profile has it, whatever the case the model wrote it in
                String storedName = knownGrammar.stream().filter(known -> known.equalsIgnoreCase(name)).findFirst()
                        .orElse(name);
                Grammar stored = grammarService.findByName(profile, storedName).orElse(null);
                if (stored != null) {
                    if (stored.getSrsLevel() == SrsLevel.NONE) {
                        chosen.grammar.add(stored);
                    }
                    continue;
                }
                Grammar created = new Grammar();
                created.setName(name);
                created.setReading(StringUtils.trimToNull(string(point, "reading")));
                created.setMeaning(StringUtils.trimToNull(string(point, "meaning")));
                created.setLevel(level(point));
                created.setExplanation(StringUtils.trimToNull(string(point, "explanation")));
                List<String> examples = new ArrayList<>();
                if (point.has("examples") && point.get("examples").isJsonArray()) {
                    point.getAsJsonArray("examples").forEach(example -> {
                        String value = StringUtils.trimToNull(example.isJsonPrimitive() ? example.getAsString() : null);
                        if (value != null) {
                            examples.add(value);
                        }
                    });
                }
                created.setExamples(examples);
                chosen.grammar.add(created);
                chosen.newGrammar.add(created);
            }
            JsonArray words = answer.has(NEW_WORDS) ? answer.getAsJsonArray(NEW_WORDS) : new JsonArray();
            for (int i = 0; i < words.size() && chosen.words.size() < suggestWords; i++) {
                JsonObject suggested = words.get(i).getAsJsonObject();
                String name = StringUtils.trimToNull(string(suggested, "name"));
                if (name == null || name.length() > MAX_WORD_NAME) {
                    continue;
                }
                String reading = StringUtils.trimToEmpty(string(suggested, "reading"));
                if (reading.length() > MAX_WORD_NAME) {
                    continue;
                }
                if (!taken.add(LessonItemRef.Type.WORD + ":" + normalized(name) + ":" + normalized(reading))) {
                    continue;
                }
                // the same word: the same writing, read the same (no reading, or the writing itself, reads as written)
                Word stored = wordService.findByNames(profile, List.of(name)).stream()
                        .filter(word -> sameReading(word, reading))
                        .findFirst().orElse(null);
                Word known = stored != null ? stored : defaultWords.stream()
                        .filter(word -> word.getName().equals(name) && sameReading(word, reading))
                        .findFirst().orElse(null);
                if (known != null) {
                    if (known.getSrsLevel() == SrsLevel.NONE) {
                        chosen.words.add(known);
                    }
                    continue;
                }
                Word created = new Word();
                created.setName(name);
                created.setReading(reading);
                List<String> meanings = new ArrayList<>();
                if (suggested.has("meanings") && suggested.get("meanings").isJsonArray()) {
                    suggested.getAsJsonArray("meanings").forEach(meaning -> {
                        String value = StringUtils.trimToNull(meaning.isJsonPrimitive() ? meaning.getAsString() : null);
                        if (value != null) {
                            meanings.add(value);
                        }
                    });
                }
                created.setMeanings(meanings);
                created.setLevel(level(suggested));
                chosen.words.add(created);
                chosen.newWords.add(created);
            }
            if (errors.isEmpty() && items.isEmpty() && chosen.grammar.isEmpty() && chosen.words.isEmpty()) {
                errors.add("/" + NEW_GRAMMAR + ", /" + NEW_WORDS + ": choose at least one new grammar point or word the"
                        + " learner does not know yet");
            }
            return chosen;
        }

        /** Puts what the model chose among the new items of the lesson: grammar first, then words, then reviews. */
        void accept(Suggestions chosen) {
            chosen.grammar.forEach(point -> add(point, Role.NEW));
            chosen.words.forEach(word -> add(word, Role.NEW));
            newGrammar.addAll(chosen.newGrammar);
            newWords.addAll(chosen.newWords);
            List<Integer> order = new ArrayList<>();
            for (int i = 0; i < items.size(); i++) {
                order.add(i);
            }
            order.sort(Comparator.comparingInt(i -> rank(items.get(i))));
            List<LessonItemRef> sortedItems = order.stream().map(items::get).toList();
            List<SrsEntity> sortedEntities = order.stream().map(entities::get).toList();
            items.clear();
            items.addAll(sortedItems);
            entities.clear();
            entities.addAll(sortedEntities);
        }

        void sendExercises() throws Exception {
            List<Exercise> exercises = exercises(profile.getLanguage(), profile.getUserGrade(), items, entities);
            List<TestQuestionRequest> requests = new ArrayList<>();
            for (Exercise exercise : exercises) {
                TestQuestionRequest request = new TestQuestionRequest(SECTION, exercise.type(), exercise.notes());
                request.setLevel(exercise.level());
                requests.add(request);
            }
            String instructions = "These questions are the exercises of a lesson titled \"" + title + "\". The notes "
                    + "of every question say what it practises: the question must practise exactly that, and its "
                    + "correct answer must need it."
                    + (knownWords.isEmpty() ? "" : " Build the sentences from the items of the lesson, from words well "
                    + "below the level of the question, and above all from these words the learner knows: "
                    + String.join(", ", knownWords) + ".");
            current = definition.createTest(profile, ai, title, TestType.LESSON, requests, instructions,
                    new TestCallback() {
                        @Override
                        public void onTest(Test test) {
                            step(() -> exercisesWritten(test, exercises));
                        }

                        @Override
                        public void onError(Throwable error) {
                            fail(error);
                        }

                        @Override
                        public void onCancel() {
                            cancelled();
                        }

                        @Override
                        public void onProgress(int done, int total) throws Exception {
                            callback.onProgress(done, total);
                        }
                    });
            if (token.isCancelled()) {
                current.cancel();
            }
        }

        void exercisesWritten(Test test, List<Exercise> exercises) throws Exception {
            if (token.isCancelled()) {
                testService.delete(test, true);
                cancelled();
                return;
            }
            try {
                storeSuggestions();
            } catch (Throwable e) {
                testService.delete(test, true);
                throw e;
            }
            Lesson lesson = new Lesson();
            lesson.setLanguage(profile);
            lesson.setDay(statisticsService.today());
            lesson.setKind(kind);
            lesson.setTitle(title);
            lesson.setExplanation(explanation);
            lesson.setTest(test);
            lesson.setItems(items);
            lesson.setQuestionItems(exercises.stream().map(Exercise::item).collect(Collectors.toList()));
            try {
                lesson = lessonService.save(lesson);
            } catch (Throwable e) {
                testService.delete(test, true);
                throw e;
            }
            callback.onLesson(lesson);
        }

        /** Stores the grammar points and words the model chose that the profile did not have (one already stored meanwhile is kept). */
        void storeSuggestions() throws Exception {
            for (Grammar point : newGrammar) {
                if (grammarService.findByName(profile, point.getName()).isEmpty()) {
                    point.setLanguage(profile);
                    grammarService.save(point);
                }
            }
            List<Word> words = new ArrayList<>();
            for (Word word : newWords) {
                boolean stored = wordService.findByNames(profile, List.of(word.getName())).stream()
                        .anyMatch(existing -> existing.getKey().equals(word.getKey()));
                if (!stored) {
                    word.setLanguage(profile);
                    words.add(word);
                }
            }
            if (!words.isEmpty()) {
                wordService.saveAll(words);
            }
        }

        /** Runs in the request scope of the user; anything that goes wrong ends the generation. */
        void step(Step step) {
            try (InRequestScope _ = new InRequestScope(attributes)) {
                step.run();
            } catch (Throwable e) {
                fail(e);
            }
        }

        void fail(Throwable e) {
            log.warn("The lesson of {} could not be made: {}", profile.getLanguage(), e.getMessage());
            try {
                callback.onError(e);
            } catch (Exception ex) {
                log.error("Error during callback.onError", ex);
            }
        }

        void cancelled() {
            try {
                callback.onCancel();
            } catch (Exception e) {
                log.error("Error during callback.onCancel", e);
            }
        }
    }

    /** What the model chose: the items it teaches, among them those not stored yet. */
    private static final class Suggestions {
        final List<Grammar> grammar = new ArrayList<>();
        final List<Word> words = new ArrayList<>();
        final List<Grammar> newGrammar = new ArrayList<>();
        final List<Word> newWords = new ArrayList<>();
    }

    private static int rank(LessonItemRef item) {
        if (item.role() == Role.REVIEW) {
            return 2;
        }
        return item.type() == LessonItemRef.Type.GRAMMAR ? 0 : 1;
    }

    /** Whether the word is read as the reading, a missing reading or one that is the writing itself read as written. */
    private static boolean sameReading(Word word, String reading) {
        String own = StringUtils.trimToEmpty(word.getReading());
        String other = StringUtils.trimToEmpty(reading);
        if (own.equals(word.getName())) {
            own = "";
        }
        if (other.equals(word.getName())) {
            other = "";
        }
        return own.equals(other);
    }

    private static String normalized(String value) {
        return StringUtils.trimToEmpty(value).toLowerCase(Locale.ROOT);
    }

    private static String string(JsonObject object, String name) {
        JsonElement value = object.get(name);
        return value == null || !value.isJsonPrimitive() ? null : value.getAsString();
    }

    private static CEFR level(JsonObject object) {
        String value = string(object, "level");
        try {
            return value == null ? null : CEFR.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private interface Step {
        void run() throws Exception;
    }
}
