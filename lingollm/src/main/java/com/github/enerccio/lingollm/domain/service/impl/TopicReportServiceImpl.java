package com.github.enerccio.lingollm.domain.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.model.LessonItemOutcome;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.TranslationSentence;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.service.ComplexTopicService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService.TopicCallback;
import com.github.enerccio.lingollm.domain.service.TopicReportService;
import com.github.enerccio.lingollm.domain.service.TranslationService;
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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class TopicReportServiceImpl implements TopicReportService {

    private static final Logger log = LoggerFactory.getLogger(TopicReportServiceImpl.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private ComplexTopicService topicService;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private TestResultService testResultService;

    @Autowired
    private TranslationService translationService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private TemplateService templateService;

    @Autowired
    private InferenceServices inferenceServices;

    @Override
    @NoTx
    public CancellationToken report(ComplexTopic topic, AI ai, TopicCallback callback) throws Exception {
        if (topic == null || topic.getId() == null || ai == null || callback == null) {
            throw new IllegalArgumentException("A topic, an AI and a callback are required");
        }
        ComplexTopic loaded = topicService.find(topic.getId());
        if (loaded == null || loaded.isDeleted()) {
            throw new IllegalArgumentException("No such topic");
        }
        Language profile = languageService.find(loaded.getLanguage().getId());
        Reporting reporting = new Reporting(loaded, profile, ai, callback);
        reporting.variables = variables(loaded, profile);
        reporting.send();
        return reporting.token;
    }

    /** The variables of the prompt: the topic, and for each written lesson how the learner did. */
    Map<String, Object> variables(ComplexTopic topic, Language profile) throws Exception {
        CEFR level = profile.getUserGrade() == null ? CEFR.A1 : profile.getUserGrade();
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("language", StringUtils.capitalize(profile.getLanguage().name().toLowerCase()));
        variables.put("level", level.name());
        variables.put("levelDescription", level.getDescription());
        variables.put("title", StringUtils.defaultString(topic.getTitle()));
        variables.put("focus", StringUtils.defaultString(topic.getFocus()));
        variables.put("lessons", lessonResults(topic, false));
        variables.put("topics", topicService.findAllForUser(profile).stream()
                .filter(other -> !other.getId().equals(topic.getId()))
                .map(ComplexTopic::getTitle).filter(StringUtils::isNotBlank).toList());
        return variables;
    }

    @Override
    @NoTx
    public List<Map<String, Object>> lessonResults(ComplexTopic topic, boolean finishedOnly) throws Exception {
        List<ComplexTopic.Part> parts = topic.getParts();
        List<Lesson> lessons = topicService.findLessons(topic);
        List<Map<String, Object>> values = new ArrayList<>();
        for (int i = 0; i < lessons.size(); i++) {
            Lesson lesson = lessons.get(i);
            if (lesson == null || (finishedOnly && !lesson.isFinished())) {
                continue;
            }
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("number", i + 1);
            value.put("title", StringUtils.defaultString(lesson.getTitle()));
            value.put("goal", i < parts.size() ? StringUtils.defaultString(parts.get(i).goal()) : "");
            TestResult judged = judged(lesson);
            if (judged != null) {
                value.put("score", judged.getScore());
                value.put("maxScore", judged.getMaxScore());
            }
            List<String> known = new ArrayList<>();
            List<String> mistakes = new ArrayList<>();
            List<LessonItemRef> items = lesson.getItems();
            List<LessonItemOutcome> outcomes = lesson.getOutcomes();
            for (int item = 0; item < items.size() && item < outcomes.size(); item++) {
                LessonItemOutcome outcome = outcomes.get(item);
                if (outcome != null) {
                    (outcome.correct() ? known : mistakes).add(itemText(items.get(item)));
                }
            }
            value.put("known", String.join(", ", known));
            value.put("mistakes", String.join(", ", mistakes));
            Map<String, Object> translation = translation(lesson);
            if (translation != null) {
                value.put("translation", translation);
            }
            values.add(value);
        }
        return values;
    }

    private TestResult judged(Lesson lesson) throws Exception {
        Test test = lessonService.findTest(lesson);
        if (test == null) {
            return null;
        }
        List<TestResult> judged = testResultService.findByTest(test).stream()
                .filter(result -> result.getScore() != null).toList();
        return judged.isEmpty() ? null : judged.getLast();
    }

    private static String itemText(LessonItemRef item) {
        String text = StringUtils.defaultString(item.name());
        if (StringUtils.isNotBlank(item.meaning())) {
            text += " (" + item.meaning() + ")";
        }
        return text;
    }

    /** The graded translation of the lesson, null when it has none. */
    private Map<String, Object> translation(Lesson lesson) throws Exception {
        String uuid = lesson.getTopicTranslation();
        Translation translation = uuid == null ? null : translationService.findForUser(uuid);
        if (translation == null || translation.isDeleted() || !translation.isGraded()) {
            return null;
        }
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("score", translation.getScore());
        value.put("maxScore", translation.getMaxScore());
        value.put("summary", StringUtils.defaultString(translation.getSummary()));
        List<Map<String, Object>> wrong = new ArrayList<>();
        for (TranslationSentence sentence : translation.getSentences()) {
            if (sentence.verdict() != null && sentence.verdict() != TestVerdict.CORRECT) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("sentence", StringUtils.defaultString(sentence.sentence()));
                item.put("answer", StringUtils.defaultString(sentence.answer()));
                item.put("correction", StringUtils.defaultIfBlank(sentence.correction(), sentence.sample()));
                wrong.add(item);
            }
        }
        value.put("wrong", wrong);
        return value;
    }

    /** The schema of the report. */
    static ObjectNode reportSchema() {
        ObjectNode schema = JSON.createObjectNode();
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        properties.putObject("summary").put("type", "string").put("minLength", 1);
        for (String list : List.of("strengths", "weaknesses", "repeat")) {
            ObjectNode array = properties.putObject(list);
            array.put("type", "array").putObject("items").put("type", "string");
        }
        properties.putObject("nextTopic").put("type", "string").put("minLength", 1);
        schema.putArray("required").add("summary").add("strengths").add("weaknesses").add("repeat").add("nextTopic");
        schema.put("additionalProperties", false);
        return schema;
    }

    /**
     * The report in the answer of the model: the problems as JSON Pointers when it can't be kept; the lists without
     * blanks, cut to {@link #MAX_POINTS} / {@link #MAX_REPEAT}.
     */
    static ComplexTopic.Report parse(String text, List<String> errors) {
        JsonObject answer;
        try {
            answer = JsonParser.parseString(StructuredOutputs.cleanJson(text)).getAsJsonObject();
        } catch (RuntimeException e) {
            errors.add("/: not a JSON object");
            return null;
        }
        String summary = StringUtils.trimToNull(string(answer, "summary"));
        String next = StringUtils.trimToNull(string(answer, "nextTopic"));
        if (summary == null) {
            errors.add("/summary: must not be blank");
        }
        if (next == null) {
            errors.add("/nextTopic: must not be blank");
        }
        if (!errors.isEmpty()) {
            return null;
        }
        return new ComplexTopic.Report(summary, list(answer, "strengths", MAX_POINTS),
                list(answer, "weaknesses", MAX_POINTS), list(answer, "repeat", MAX_REPEAT), next);
    }

    private static List<String> list(JsonObject object, String key, int max) {
        List<String> values = new ArrayList<>();
        JsonElement element = object.get(key);
        if (element != null && element.isJsonArray()) {
            for (JsonElement value : element.getAsJsonArray()) {
                String text = value.isJsonPrimitive() ? StringUtils.trimToNull(value.getAsString()) : null;
                if (text != null && !values.contains(text) && values.size() < max) {
                    values.add(text);
                }
            }
        }
        return values;
    }

    private static String string(JsonObject object, String name) {
        JsonElement value = object.get(name);
        return value == null || !value.isJsonPrimitive() ? null : value.getAsString();
    }

    private final class Reporting {
        final ComplexTopic topic;
        final Language profile;
        final AI ai;
        final TopicCallback callback;
        final RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        final CancellationToken token = new CancellationToken();
        volatile CancellationToken current;
        Map<String, Object> variables;
        int attempt;
        List<String> problems = List.of();

        Reporting(ComplexTopic topic, Language profile, AI ai, TopicCallback callback) {
            this.topic = topic;
            this.profile = profile;
            this.ai = ai;
            this.callback = callback;
            token.onCancel(() -> {
                CancellationToken inner = current;
                if (inner != null) {
                    inner.cancel();
                }
            });
        }

        void send() throws Exception {
            String template = languageService.getReportTopicPrompt(profile);
            if (StringUtils.isBlank(template)) {
                throw new IllegalStateException("There is no prompt for reports of topics of " + profile.getLanguage());
            }
            Map<String, Object> values = new LinkedHashMap<>(variables);
            values.put("problems", problems);
            String prompt = templateService.processTemplate(template, "reportTopicPrompt",
                    new PromptData(values));
            log.debug("Asking for the report of the topic {} (attempt {})", topic.getUuid(), attempt + 1);
            current = inferenceServices.forAI(ai).infer(List.of(LLMChatMessage.of(LLMRole.USER, prompt)), null,
                    reportSchema(), new InferenceResultCallback() {
                        @Override
                        public void onResult(String text, SchemaCheck check) {
                            step(() -> {
                                if (token.isCancelled()) {
                                    cancelled();
                                    return;
                                }
                                written(text, check);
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

        void written(String text, SchemaCheck check) throws Exception {
            List<String> errors = new ArrayList<>(check.valid() ? List.of() : check.errors());
            ComplexTopic.Report report = errors.isEmpty() ? parse(text, errors) : null;
            if (report == null) {
                log.warn("The report of the topic {} was rejected (attempt {} of {}): {}", topic.getUuid(),
                        attempt + 1, MAX_ATTEMPTS, errors);
                attempt++;
                if (attempt >= MAX_ATTEMPTS) {
                    throw new IllegalStateException("The model wrote no usable report: " + String.join("; ", errors));
                }
                problems = errors;
                send();
                return;
            }
            ComplexTopic stored = topicService.find(topic.getId());
            stored.setReport(report);
            callback.onTopic(topicService.save(stored));
        }

        void step(Step step) {
            try (InRequestScope _ = new InRequestScope(attributes)) {
                step.run();
            } catch (Throwable e) {
                fail(e);
            }
        }

        void fail(Throwable e) {
            log.warn("The report of the topic {} could not be written: {}", topic.getUuid(), e.getMessage());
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

    private interface Step {
        void run() throws Exception;
    }
}
