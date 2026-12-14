package com.github.enerccio.lingollm.domain.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.collections.NoteCategory;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.LessonSection;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.model.impl.UserNote;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.ComplexTopicService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonGenerationService;
import com.github.enerccio.lingollm.domain.service.LessonGenerationService.LessonCallback;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService;
import com.github.enerccio.lingollm.domain.service.TopicReportService;
import com.github.enerccio.lingollm.domain.service.TranslationExerciseService;
import com.github.enerccio.lingollm.domain.service.TranslationExerciseService.TranslationCallback;
import com.github.enerccio.lingollm.domain.service.TranslationService;
import com.github.enerccio.lingollm.domain.service.UserNoteService;
import com.github.enerccio.lingollm.domain.webhook.LingoLLMWebhookEvents;
import com.github.enerccio.lingollm.ui.workspace.LanguageUIBase;
import com.github.enerccio.lingollm.ui.workspace.ModelChooser;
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
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.context.request.RequestAttributes;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class TopicGenerationServiceImpl implements TopicGenerationService {

    private static final Logger log = LoggerFactory.getLogger(TopicGenerationServiceImpl.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    /** How many hours after the profile's hour the overnight preparation still writes (it runs every hour). */
    static final int PREPARE_WINDOW_HOURS = 4;
    /** The longest error kept on a topic. */
    private static final int MAX_ERROR = 500;
    /** The longest topic of a translation exercise (its column). */
    private static final int MAX_TRANSLATION_TOPIC = 255;
    /** How many titles of the lessons before it the focus of a lesson names (the last ones). */
    static final int FOCUS_EARLIER_LESSONS = 10;
    /** How many titles of the lessons after the revised ones the revision names. */
    static final int REVISE_LATER_LESSONS = 10;

    @Autowired
    private ComplexTopicService topicService;

    @Autowired
    private LessonGenerationService lessonGenerationService;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private UserNoteService noteService;

    @Autowired
    private TemplateService templateService;

    @Autowired
    private InferenceServices inferenceServices;

    @Autowired
    private LingoLLMWebhookEvents webhookEvents;

    @Autowired
    private TranslationExerciseService translationExerciseService;

    @Autowired
    private TranslationService translationService;

    @Autowired
    private TopicReportService topicReportService;

    @Override
    @NoTx
    public CancellationToken create(Language language, AI ai, String focus, int lessons, List<Word> defaultWords,
                                    TopicCallback callback) throws Exception {
        if (language == null || ai == null || callback == null || StringUtils.isBlank(focus)) {
            throw new IllegalArgumentException("A language, an AI, a focus and a callback are required");
        }
        Language profile = languageService.find(language.getId());
        if (profile == null) {
            throw new IllegalArgumentException("No such profile");
        }
        Writing writing = new Writing(profile, ai, defaultWords, callback);
        writing.focus = StringUtils.normalizeSpace(focus);
        writing.total = Math.max(1, Math.min(ComplexTopicService.MAX_LESSONS, lessons));
        writing.sendPlan();
        return writing.token;
    }

    @Override
    @NoTx
    public CancellationToken writeNext(ComplexTopic topic, AI ai, List<Word> defaultWords, TopicCallback callback)
            throws Exception {
        if (topic == null || topic.getId() == null || ai == null || callback == null) {
            throw new IllegalArgumentException("A topic, an AI and a callback are required");
        }
        ComplexTopic loaded = topicService.find(topic.getId());
        if (loaded == null) {
            throw new IllegalArgumentException("No such topic");
        }
        int part = loaded.getParts().size();
        List<Lesson> lessons = topicService.findLessons(loaded);
        for (int i = 0; i < lessons.size(); i++) {
            if (lessons.get(i) == null) {
                part = i;
                break;
            }
        }
        if (part >= loaded.getParts().size()) {
            throw new IllegalStateException("Every lesson of the topic is written");
        }
        Language profile = languageService.find(loaded.getLanguage().getId());
        Writing writing = new Writing(profile, ai, defaultWords, callback);
        writing.topic = loaded;
        writing.reviseThenWrite(part);
        return writing.token;
    }

    @Override
    @NoTx
    public Round prepareAll(LocalDateTime now) {
        List<ComplexTopic> topics;
        try {
            topics = topicService.findUnfinishedOfEveryUser();
        } catch (Exception e) {
            log.error("The topics to prepare could not be read", e);
            return new Round(0, 1);
        }
        int written = 0;
        int failed = 0;
        for (ComplexTopic topic : topics) {
            Boolean result = prepare(topic, now);
            if (result == null) {
                continue;
            }
            if (result) {
                written++;
            } else {
                failed++;
            }
        }
        if (written + failed > 0) {
            log.info("Overnight preparation of topics: {} lessons written, {} failed", written, failed);
        }
        return new Round(written, failed);
    }

    @Override
    @NoTx
    public Boolean prepare(ComplexTopic topic, LocalDateTime now) {
        String today = now.toLocalDate().toString();
        Language profile;
        try {
            profile = topic.getLanguage() == null ? null : languageService.find(topic.getLanguage().getId());
        } catch (Exception e) {
            log.warn("The profile of the topic {} could not be read", topic.getUuid(), e);
            return false;
        }
        if (profile == null || profile.isDeleted() || topic.getOwner() == null || !isTime(profile, now)
                || today.equals(topic.getPrepared())) {
            return null;
        }
        try (ProfileRequestAttributes attributes = new ProfileRequestAttributes("topics", topic.getOwner(), profile);
             InRequestScope _ = new InRequestScope(attributes)) {
            if (!TopicGenerationService.needsLesson(topic, topicService.findLessons(topic))) {
                return null;
            }
            ComplexTopic marked = topicService.find(topic.getId());
            marked.setPrepared(today);
            marked = topicService.save(marked);
            AI ai = new ModelChooser().choose(ModelTask.LESSONS);
            if (ai == null) {
                keepError(marked, "No model is set for writing lessons");
                return false;
            }
            CompletableFuture<ComplexTopic> done = new CompletableFuture<>();
            CancellationToken token = writeNext(marked, ai, LanguageUIBase.defaultWordsOf(profile), new TopicCallback() {
                @Override
                public void onTopic(ComplexTopic written) {
                    done.complete(written);
                }

                @Override
                public void onError(Throwable error) {
                    done.completeExceptionally(error);
                }

                @Override
                public void onCancel() {
                    done.cancel(false);
                }
            });
            ComplexTopic written;
            try {
                written = done.get(PREPARE_TIMEOUT_MINUTES, TimeUnit.MINUTES);
            } catch (TimeoutException e) {
                token.cancel();
                keepError(marked, "Writing the lesson took too long");
                return false;
            }
            List<Lesson> lessons = topicService.findLessons(written);
            lessons.stream().filter(lesson -> lesson != null && !lesson.isFinished()).findFirst()
                    .ifPresent(lesson -> webhookEvents.topicReady(written, lesson));
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            // the writing keeps its own failure on the topic
            log.warn("The next lesson of the topic {} could not be written: {}", topic.getUuid(), e.getMessage());
            return false;
        }
    }

    /** Whether the profile writes the next lessons overnight and it is its time: its hour or a few hours after. */
    static boolean isTime(Language profile, LocalDateTime now) {
        if (Boolean.FALSE.equals(profile.getTopicsOvernight())) {
            return false;
        }
        int hour = profile.getTopicHour() == null ? DEFAULT_HOUR : Math.floorMod(profile.getTopicHour(), 24);
        return Math.floorMod(now.getHour() - hour, 24) < PREPARE_WINDOW_HOURS;
    }

    private void keepError(ComplexTopic topic, String error) {
        try {
            ComplexTopic loaded = topicService.find(topic.getId());
            if (loaded != null) {
                loaded.setError(StringUtils.abbreviate(error, MAX_ERROR));
                topicService.save(loaded);
            }
        } catch (Exception e) {
            log.warn("The failure of the topic {} could not be kept", topic.getUuid(), e);
        }
    }

    /** How many due cards a lesson of the profile's topics reviews after its exercises. */
    static int reviewsOf(Language profile) {
        Integer own = profile.getTopicReviewCards();
        return own == null ? DEFAULT_REVIEW_CARDS : Math.max(0, Math.min(MAX_REVIEW_CARDS, own));
    }

    /** How many sentences a lesson of the profile's topics has the learner translate. */
    static int sentencesOf(Language profile) {
        Integer own = profile.getTopicSentences();
        return own == null ? DEFAULT_SENTENCES : Math.max(0, Math.min(MAX_SENTENCES, own));
    }

    /**
     * The schema of a batch of the plan or of the revised lessons: exactly {@code count} lessons, with the title of the
     * topic when {@code withTitle} (the first batch of the plan).
     */
    static ObjectNode planSchema(int count, boolean withTitle) {
        ObjectNode schema = JSON.createObjectNode();
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        if (withTitle) {
            properties.putObject("title").put("type", "string").put("minLength", 1);
        }
        ObjectNode lessons = properties.putObject("lessons");
        lessons.put("type", "array").put("minItems", count).put("maxItems", count);
        ObjectNode lesson = lessons.putObject("items");
        lesson.put("type", "object");
        ObjectNode lessonProperties = lesson.putObject("properties");
        lessonProperties.putObject("title").put("type", "string").put("minLength", 1);
        lessonProperties.putObject("goal").put("type", "string").put("minLength", 1);
        lesson.putArray("required").add("title").add("goal");
        lesson.put("additionalProperties", false);
        ArrayNode required = schema.putArray("required");
        if (withTitle) {
            required.add("title");
        }
        required.add("lessons");
        schema.put("additionalProperties", false);
        return schema;
    }

    /**
     * The lessons of a batch of the plan or of a revision: exactly {@code count}, each with a title and a goal. Problems
     * (as JSON Pointers) go to {@code errors}.
     */
    static List<ComplexTopic.Part> lessons(JsonObject answer, int count, List<String> errors) {
        List<ComplexTopic.Part> parts = new ArrayList<>();
        JsonArray lessons = answer.has("lessons") && answer.get("lessons").isJsonArray()
                ? answer.getAsJsonArray("lessons") : new JsonArray();
        if (lessons.size() != count) {
            errors.add("/lessons: write exactly " + count + " lessons");
        }
        for (int i = 0; i < lessons.size() && i < count; i++) {
            JsonObject lesson = lessons.get(i).isJsonObject() ? lessons.get(i).getAsJsonObject() : new JsonObject();
            String title = StringUtils.trimToNull(string(lesson, "title"));
            String goal = StringUtils.trimToNull(string(lesson, "goal"));
            if (title == null) {
                errors.add("/lessons/" + i + "/title: must not be blank");
            }
            if (goal == null) {
                errors.add("/lessons/" + i + "/goal: must not be blank");
            }
            parts.add(new ComplexTopic.Part(title, goal));
        }
        return parts;
    }

    /** The lessons of the plan as the prompts get them: {@code number} (from 1), {@code title} and {@code goal}. */
    static List<Map<String, Object>> partValues(List<ComplexTopic.Part> parts, int from, int to, boolean goals) {
        List<Map<String, Object>> values = new ArrayList<>();
        for (int i = Math.max(0, from); i < Math.min(parts.size(), to); i++) {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("number", i + 1);
            value.put("title", StringUtils.defaultString(parts.get(i).title()));
            if (goals) {
                value.put("goal", StringUtils.defaultString(parts.get(i).goal()));
            }
            values.add(value);
        }
        return values;
    }

    /** The schema of the split: the sections with their first block and their items. */
    static ObjectNode splitSchema() {
        ObjectNode schema = JSON.createObjectNode();
        schema.put("type", "object");
        ObjectNode sections = schema.putObject("properties").putObject("sections");
        sections.put("type", "array").put("minItems", MIN_SECTIONS).put("maxItems", MAX_SECTIONS);
        ObjectNode section = sections.putObject("items");
        section.put("type", "object");
        ObjectNode properties = section.putObject("properties");
        properties.putObject("title").put("type", "string").put("minLength", 1);
        properties.putObject("start").put("type", "integer").put("minimum", 0);
        properties.putObject("items").put("type", "array").putObject("items").put("type", "integer");
        section.putArray("required").add("title").add("start").add("items");
        section.put("additionalProperties", false);
        ArrayNode required = schema.putArray("required");
        required.add("sections");
        schema.put("additionalProperties", false);
        return schema;
    }

    /**
     * The blocks of a Markdown text: paragraphs (separated by blank lines), a heading always starting a new one, a
     * fenced code block never split.
     */
    static List<String> blocks(String text) {
        List<String> blocks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean fence = false;
        for (String line : StringUtils.defaultString(text).split("\\R", -1)) {
            String trimmed = line.strip();
            if (trimmed.startsWith("```")) {
                fence = !fence;
            }
            boolean blank = !fence && trimmed.isEmpty();
            boolean heading = !fence && trimmed.startsWith("#");
            if (blank || heading) {
                if (!current.isEmpty() && !current.toString().isBlank()) {
                    blocks.add(current.toString().strip());
                }
                current.setLength(0);
                if (blank) {
                    continue;
                }
            }
            if (!current.isEmpty()) {
                current.append('\n');
            }
            current.append(line);
        }
        if (!current.toString().isBlank()) {
            blocks.add(current.toString().strip());
        }
        return blocks;
    }

    /**
     * Reads the sections of the split: their titles, the text from their first block to the next section's and their
     * items. Problems (as JSON Pointers) go to {@code errors}; an item no section names goes to the last one.
     */
    static List<LessonSection> sections(JsonObject answer, List<String> blocks, int itemCount, List<String> errors) {
        List<LessonSection> sections = new ArrayList<>();
        JsonElement array = answer.get("sections");
        if (array == null || !array.isJsonArray()) {
            errors.add("/sections: required");
            return sections;
        }
        JsonArray values = array.getAsJsonArray();
        if (values.size() < MIN_SECTIONS || values.size() > MAX_SECTIONS) {
            errors.add("/sections: write " + MIN_SECTIONS + " to " + MAX_SECTIONS + " sections");
            return sections;
        }
        List<Integer> starts = new ArrayList<>();
        List<String> titles = new ArrayList<>();
        List<List<Integer>> items = new ArrayList<>();
        Set<Integer> taken = new HashSet<>();
        for (int i = 0; i < values.size(); i++) {
            JsonObject section = values.get(i).isJsonObject() ? values.get(i).getAsJsonObject() : new JsonObject();
            String title = section.has("title") && section.get("title").isJsonPrimitive()
                    ? StringUtils.trimToNull(section.get("title").getAsString()) : null;
            if (title == null) {
                errors.add("/sections/" + i + "/title: must not be blank");
            }
            int start = section.has("start") && section.get("start").isJsonPrimitive()
                    ? section.get("start").getAsInt() : -1;
            int previous = starts.isEmpty() ? -1 : starts.getLast();
            if (i == 0 && start != 0) {
                errors.add("/sections/0/start: the first section starts with block 0");
            } else if (i > 0 && (start <= previous || start >= blocks.size())) {
                errors.add("/sections/" + i + "/start: must be after " + previous + " and below " + blocks.size());
            }
            List<Integer> own = new ArrayList<>();
            JsonElement indexes = section.get("items");
            if (indexes != null && indexes.isJsonArray()) {
                for (JsonElement index : indexes.getAsJsonArray()) {
                    int item = index.isJsonPrimitive() ? index.getAsInt() : -1;
                    if (item < 0 || item >= itemCount) {
                        errors.add("/sections/" + i + "/items: there is no item " + item);
                    } else if (!taken.add(item)) {
                        errors.add("/sections/" + i + "/items: item " + item + " is in two sections");
                    } else {
                        own.add(item);
                    }
                }
            }
            starts.add(start);
            titles.add(title);
            items.add(own);
        }
        if (!errors.isEmpty()) {
            return sections;
        }
        for (int item = 0; item < itemCount; item++) {
            if (!taken.contains(item)) {
                items.getLast().add(item);
            }
        }
        for (int i = 0; i < starts.size(); i++) {
            int end = i + 1 < starts.size() ? starts.get(i + 1) : blocks.size();
            String text = String.join("\n\n", blocks.subList(starts.get(i), end));
            sections.add(new LessonSection(titles.get(i), text, items.get(i).stream().sorted().toList()));
        }
        return sections;
    }

    /** The lesson as one section: all of its explanation and all of its items. */
    static List<LessonSection> whole(Lesson lesson) {
        List<Integer> items = new ArrayList<>();
        for (int i = 0; i < lesson.getItems().size(); i++) {
            items.add(i);
        }
        return List.of(new LessonSection(lesson.getTitle(), lesson.getExplanation(), items));
    }

    /** What the lesson of the part should focus on: its goal within the topic. */
    static String lessonFocus(ComplexTopic topic, int part) {
        List<ComplexTopic.Part> parts = topic.getParts();
        ComplexTopic.Part own = parts.get(part);
        StringBuilder focus = new StringBuilder();
        focus.append("This is lesson ").append(part + 1).append(" of ").append(parts.size())
                .append(" of the course \"").append(topic.getTitle()).append("\" (the learner asked for: ")
                .append(topic.getFocus()).append("). This lesson, \"").append(own.title()).append("\": ")
                .append(own.goal());
        if (part > 0) {
            int first = Math.max(0, part - FOCUS_EARLIER_LESSONS);
            focus.append(first == 0 ? " The lessons before it taught: "
                    : " The last " + (part - first) + " lessons before it taught: ");
            for (int i = first; i < part; i++) {
                if (i > first) {
                    focus.append("; ");
                }
                focus.append(parts.get(i).title());
            }
            focus.append(".");
        }
        return focus.toString();
    }

    /**
     * The writing of a topic: the plan in batches (for a new topic) or the revision of the next lessons (for a later
     * lesson), then one lesson and its split.
     */
    private final class Writing {
        final Language profile;
        final AI ai;
        final List<Word> defaultWords;
        final TopicCallback callback;
        final RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        final CancellationToken token = new CancellationToken();
        volatile CancellationToken current;

        String focus;
        /** How many lessons the new topic has. */
        int total;
        /** How many lessons the batch of the plan or the revision asks for. */
        int count;
        /** The title of the new topic, from the first batch of the plan. */
        String title;
        /** The lessons of the new topic planned by the batches so far. */
        final List<ComplexTopic.Part> planned = new ArrayList<>();
        /** How the learner did in the last finished lessons, for the revision. */
        List<Map<String, Object>> results = List.of();
        ComplexTopic topic;
        int part;
        Lesson lesson;
        List<String> blocks = List.of();
        int attempt;
        List<String> problems = List.of();

        Writing(Language profile, AI ai, List<Word> defaultWords, TopicCallback callback) {
            this.profile = profile;
            this.ai = ai;
            this.defaultWords = defaultWords == null ? List.of() : defaultWords;
            this.callback = callback;
            token.onCancel(() -> {
                CancellationToken inner = current;
                if (inner != null) {
                    inner.cancel();
                }
            });
        }

        void sendPlan() throws Exception {
            CEFR level = profile.getUserGrade() == null ? CEFR.A1 : profile.getUserGrade();
            Map<String, Object> variables = new LinkedHashMap<>();
            variables.put("language", StringUtils.capitalize(profile.getLanguage().name().toLowerCase()));
            variables.put("level", level.name());
            variables.put("levelDescription", level.getDescription());
            variables.put("focus", focus);
            int from = planned.size();
            count = Math.min(PLAN_BATCH, total - from);
            variables.put("total", total);
            variables.put("count", count);
            variables.put("from", from + 1);
            variables.put("to", from + count);
            variables.put("batch", total > PLAN_BATCH);
            variables.put("more", from + count < total);
            variables.put("planned", partValues(planned, 0, from, true));
            variables.put("courseTitle", StringUtils.defaultString(title));
            variables.put("knownGrammar", String.join(", ",
                    grammarService.findAllForUser(profile).stream().map(Grammar::getName).toList()));
            variables.put("topics", topicService.findAllForUser(profile).stream()
                    .map(ComplexTopic::getTitle).filter(StringUtils::isNotBlank).toList());
            variables.put("notes", plannerNotes());
            variables.put("problems", problems);
            String template = languageService.getPlanTopicPrompt(profile);
            if (StringUtils.isBlank(template)) {
                throw new IllegalStateException("There is no prompt for planning topics of " + profile.getLanguage());
            }
            String prompt = templateService.processTemplate(template, "planTopicPrompt", new PromptData(variables));
            log.debug("Asking for lessons {} to {} of {} of the plan of a topic of {} (attempt {})", from + 1,
                    from + count, total, profile.getLanguage(), attempt + 1);
            send(prompt, planSchema(count, title == null), this::planWritten);
        }

        private List<Map<String, Object>> plannerNotes() throws Exception {
            List<Map<String, Object>> notes = new ArrayList<>();
            for (UserNote note : noteService.findForLessonPlanner(profile)) {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("category", (note.getCategory() == null ? NoteCategory.OTHER : note.getCategory())
                        .getPromptName());
                map.put("title", StringUtils.normalizeSpace(StringUtils.defaultString(note.getTitle())));
                map.put("text", StringUtils.normalizeSpace(StringUtils.defaultString(note.getText())));
                notes.add(map);
            }
            return notes;
        }

        void planWritten(String text, SchemaCheck check) throws Exception {
            List<String> errors = new ArrayList<>(check.valid() ? List.of() : check.errors());
            String batchTitle = null;
            List<ComplexTopic.Part> parts = List.of();
            if (errors.isEmpty()) {
                JsonObject answer = JsonParser.parseString(StructuredOutputs.cleanJson(text)).getAsJsonObject();
                if (title == null) {
                    batchTitle = StringUtils.trimToNull(string(answer, "title"));
                    if (batchTitle == null) {
                        errors.add("/title: must not be blank");
                    }
                }
                parts = lessons(answer, count, errors);
            }
            if (!errors.isEmpty()) {
                log.warn("The plan of a topic of {} was rejected (attempt {} of {}): {}", profile.getLanguage(),
                        attempt + 1, MAX_ATTEMPTS, errors);
                if (++attempt >= MAX_ATTEMPTS) {
                    throw new IllegalStateException("The model did not plan the topic: " + String.join("; ", errors));
                }
                problems = errors;
                sendPlan();
                return;
            }
            if (title == null) {
                title = batchTitle;
            }
            planned.addAll(parts);
            if (planned.size() < total) {
                attempt = 0;
                problems = List.of();
                callback.onPlanProgress(planned.size(), total);
                sendPlan();
                return;
            }
            ComplexTopic created = new ComplexTopic();
            created.setLanguage(profile);
            created.setTitle(title);
            created.setFocus(focus);
            created.setParts(new ArrayList<>(planned));
            topic = topicService.save(created);
            callback.onPlanned(topic);
            writeLesson(0);
        }

        /**
         * Revises the next lessons of the plan from the results of the last finished lessons, then writes the lesson of
         * the part; without finished lessons (or a revision prompt) it writes it at once.
         */
        void reviseThenWrite(int part) throws Exception {
            this.part = part;
            List<Map<String, Object>> finished = part == 0 ? List.of() : topicReportService.lessonResults(topic, true);
            if (finished.isEmpty() || StringUtils.isBlank(languageService.getReviseTopicPrompt(profile))) {
                writeLesson(part);
                return;
            }
            results = finished.subList(Math.max(0, finished.size() - REVISE_RESULTS), finished.size());
            attempt = 0;
            problems = List.of();
            sendRevision();
        }

        void sendRevision() throws Exception {
            List<ComplexTopic.Part> parts = topic.getParts();
            int end = Math.min(parts.size(), part + REVISE_AHEAD);
            count = end - part;
            CEFR level = profile.getUserGrade() == null ? CEFR.A1 : profile.getUserGrade();
            Map<String, Object> variables = new LinkedHashMap<>();
            variables.put("language", StringUtils.capitalize(profile.getLanguage().name().toLowerCase()));
            variables.put("level", level.name());
            variables.put("levelDescription", level.getDescription());
            variables.put("courseTitle", StringUtils.defaultString(topic.getTitle()));
            variables.put("focus", StringUtils.defaultString(topic.getFocus()));
            variables.put("total", parts.size());
            variables.put("lessons", results);
            variables.put("upcoming", partValues(parts, part, end, true));
            variables.put("count", count);
            variables.put("later", partValues(parts, end, end + REVISE_LATER_LESSONS, false));
            variables.put("problems", problems);
            String prompt = templateService.processTemplate(languageService.getReviseTopicPrompt(profile),
                    "reviseTopicPrompt", new PromptData(variables));
            log.debug("Asking for the revision of lessons {} to {} of the topic {} (attempt {})", part + 1, end,
                    topic.getUuid(), attempt + 1);
            current = inferenceServices.forAI(ai).infer(List.of(LLMChatMessage.of(LLMRole.USER, prompt)), null,
                    planSchema(count, false), new InferenceResultCallback() {
                        @Override
                        public void onResult(String text, SchemaCheck check) {
                            step(() -> revisionWritten(text, check));
                        }

                        @Override
                        public void onCancel() {
                            cancelled();
                        }

                        @Override
                        public void onError(Throwable exception) {
                            // the lesson is written as it was planned
                            log.warn("The next lessons of the topic {} could not be revised: {}", topic.getUuid(),
                                    exception.getMessage());
                            step(() -> writeLesson(part));
                        }
                    });
            if (token.isCancelled()) {
                current.cancel();
            }
        }

        void revisionWritten(String text, SchemaCheck check) throws Exception {
            if (token.isCancelled()) {
                cancelled();
                return;
            }
            List<String> errors = new ArrayList<>(check.valid() ? List.of() : check.errors());
            List<ComplexTopic.Part> revised = List.of();
            if (errors.isEmpty()) {
                JsonObject answer = JsonParser.parseString(StructuredOutputs.cleanJson(text)).getAsJsonObject();
                revised = lessons(answer, count, errors);
            }
            if (!errors.isEmpty()) {
                log.warn("The revision of the topic {} was rejected (attempt {} of {}): {}", topic.getUuid(),
                        attempt + 1, MAX_ATTEMPTS, errors);
                if (++attempt >= MAX_ATTEMPTS) {
                    writeLesson(part);
                    return;
                }
                problems = errors;
                sendRevision();
                return;
            }
            ComplexTopic stored = topicService.find(topic.getId());
            List<ComplexTopic.Part> parts = new ArrayList<>(stored.getParts());
            for (int i = 0; i < revised.size() && part + i < parts.size(); i++) {
                parts.set(part + i, revised.get(i));
            }
            stored.setParts(parts);
            topic = topicService.save(stored);
            writeLesson(part);
        }

        void writeLesson(int part) throws Exception {
            this.part = part;
            attempt = 0;
            problems = List.of();
            log.debug("Writing lesson {} of the topic {}", part + 1, topic.getUuid());
            try {
                current = lessonGenerationService.createLesson(profile, ai, LessonKind.TOPIC,
                        lessonFocus(topic, part), defaultWords, new LessonCallback() {
                            @Override
                            public void onLesson(Lesson written) {
                                step(() -> lessonWritten(written));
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
            } catch (Exception e) {
                keepError(topic, messageOf(e));
                throw e;
            }
            if (token.isCancelled()) {
                current.cancel();
            }
        }

        void lessonWritten(Lesson written) throws Exception {
            if (token.isCancelled()) {
                lessonService.delete(written, true);
                cancelled();
                return;
            }
            lesson = written;
            blocks = blocks(written.getExplanation());
            if (blocks.size() < MIN_SECTIONS * 2) {
                store(whole(written));
                return;
            }
            sendSplit();
        }

        void sendSplit() throws Exception {
            List<Map<String, Object>> paragraphs = new ArrayList<>();
            for (int i = 0; i < blocks.size(); i++) {
                paragraphs.add(Map.of("index", i, "text", blocks.get(i)));
            }
            List<Map<String, Object>> items = new ArrayList<>();
            List<LessonItemRef> refs = lesson.getItems();
            for (int i = 0; i < refs.size(); i++) {
                items.add(Map.of("index", i, "text", refs.get(i).describe()));
            }
            Map<String, Object> variables = new LinkedHashMap<>();
            variables.put("language", StringUtils.capitalize(profile.getLanguage().name().toLowerCase()));
            variables.put("title", StringUtils.defaultString(lesson.getTitle()));
            variables.put("paragraphs", paragraphs);
            variables.put("items", items);
            variables.put("minSections", MIN_SECTIONS);
            variables.put("maxSections", MAX_SECTIONS);
            variables.put("problems", problems);
            String template = languageService.getSplitLessonPrompt(profile);
            if (StringUtils.isBlank(template)) {
                store(whole(lesson));
                return;
            }
            String prompt = templateService.processTemplate(template, "splitLessonPrompt", new PromptData(variables));
            log.debug("Asking for the sections of a lesson of {} (attempt {})", profile.getLanguage(), attempt + 1);
            current = inferenceServices.forAI(ai).infer(List.of(LLMChatMessage.of(LLMRole.USER, prompt)), null,
                    splitSchema(), new InferenceResultCallback() {
                        @Override
                        public void onResult(String text, SchemaCheck check) {
                            step(() -> splitWritten(text, check));
                        }

                        @Override
                        public void onCancel() {
                            step(() -> {
                                lessonService.delete(lesson, true);
                                cancelled();
                            });
                        }

                        @Override
                        public void onError(Throwable exception) {
                            // the lesson is fine without sections
                            log.warn("The lesson {} could not be split: {}", lesson.getUuid(), exception.getMessage());
                            step(() -> store(whole(lesson)));
                        }
                    });
            if (token.isCancelled()) {
                current.cancel();
            }
        }

        void splitWritten(String text, SchemaCheck check) throws Exception {
            if (token.isCancelled()) {
                lessonService.delete(lesson, true);
                cancelled();
                return;
            }
            List<String> errors = new ArrayList<>(check.valid() ? List.of() : check.errors());
            List<LessonSection> sections = List.of();
            if (errors.isEmpty()) {
                JsonObject answer = JsonParser.parseString(StructuredOutputs.cleanJson(text)).getAsJsonObject();
                sections = sections(answer, blocks, lesson.getItems().size(), errors);
            }
            if (!errors.isEmpty()) {
                log.warn("The sections of the lesson {} were rejected (attempt {} of {}): {}", lesson.getUuid(),
                        attempt + 1, MAX_ATTEMPTS, errors);
                if (++attempt >= MAX_ATTEMPTS) {
                    store(whole(lesson));
                    return;
                }
                problems = errors;
                sendSplit();
                return;
            }
            store(sections);
        }

        /**
         * The sections are known: the sentences to translate at the end of the lesson are written (when the profile
         * wants any; the lesson goes on without them when they fail), then the lesson is saved.
         */
        void store(List<LessonSection> sections) throws Exception {
            int sentences = sentencesOf(profile);
            if (sentences <= 0) {
                save(sections, null);
                return;
            }
            TranslationCallback written = new TranslationCallback() {
                @Override
                public void onDone(Translation translation) {
                    step(() -> {
                        if (token.isCancelled()) {
                            translationService.delete(translation, true);
                            lessonService.delete(lesson, true);
                            cancelled();
                            return;
                        }
                        save(sections, translation.getUuid());
                    });
                }

                @Override
                public void onError(Throwable error) {
                    log.warn("The sentences of the lesson {} could not be written: {}", lesson.getUuid(),
                            error.getMessage());
                    step(() -> save(sections, null));
                }

                @Override
                public void onCancel() {
                    step(() -> {
                        lessonService.delete(lesson, true);
                        cancelled();
                    });
                }
            };
            try {
                current = translationExerciseService.write(profile, ai, translationTopic(), taught(), null,
                        sentences, written);
            } catch (Exception e) {
                log.warn("The sentences of the lesson {} could not be written: {}", lesson.getUuid(), e.getMessage());
                save(sections, null);
                return;
            }
            if (token.isCancelled()) {
                current.cancel();
            }
        }

        /** What the sentences to translate are about: the topic and the lesson (the exercise's title). */
        String translationTopic() {
            return StringUtils.abbreviate(topic.getTitle() + ": " + lesson.getTitle(), MAX_TRANSLATION_TOPIC);
        }

        /** What the sentences should use: the new grammar points and words of the lesson. */
        String taught() {
            return String.join(", ", lesson.getItems().stream()
                    .filter(item -> item.role() == LessonItemRef.Role.NEW).map(LessonItemRef::name).toList());
        }

        void save(List<LessonSection> sections, String translation) throws Exception {
            Lesson loaded = lessonService.find(lesson.getId());
            loaded.setTopic(topicService.find(topic.getId()));
            loaded.setTopicPart(part);
            loaded.setSections(sections);
            loaded.setTopicReviews(reviewsOf(profile));
            loaded.setTopicTranslation(translation);
            lessonService.save(loaded);
            ComplexTopic stored = topicService.find(topic.getId());
            stored.setError(null);
            topic = topicService.save(stored);
            callback.onTopic(topic);
        }

        interface Answer {
            void accept(String text, SchemaCheck check) throws Exception;
        }

        void send(String prompt, ObjectNode schema, Answer answer) throws Exception {
            current = inferenceServices.forAI(ai).infer(List.of(LLMChatMessage.of(LLMRole.USER, prompt)), null,
                    schema, new InferenceResultCallback() {
                        @Override
                        public void onResult(String text, SchemaCheck check) {
                            step(() -> {
                                if (token.isCancelled()) {
                                    cancelled();
                                    return;
                                }
                                answer.accept(text, check);
                            });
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

        /** Runs in the request scope of the user; anything that goes wrong ends the writing. */
        void step(Step step) {
            try (InRequestScope _ = new InRequestScope(attributes)) {
                step.run();
            } catch (Throwable e) {
                fail(e);
            }
        }

        void fail(Throwable e) {
            log.warn("The topic of {} could not be written: {}", profile.getLanguage(), e.getMessage());
            if (topic != null) {
                try (InRequestScope _ = new InRequestScope(attributes)) {
                    keepError(topic, messageOf(e));
                }
            }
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

    private static String messageOf(Throwable e) {
        return StringUtils.defaultIfBlank(e.getMessage(), e.getClass().getSimpleName());
    }

    private static String string(JsonObject object, String name) {
        JsonElement value = object.get(name);
        return value == null || !value.isJsonPrimitive() ? null : value.getAsString();
    }

    private interface Step {
        void run() throws Exception;
    }
}
