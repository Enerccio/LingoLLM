package com.github.enerccio.lingollm.domain.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.factories.TestQuestionFactory;
import com.github.enerccio.lingollm.domain.factories.impl.SingleChoiceFactory;
import com.github.enerccio.lingollm.domain.factories.impl.WritingQuestionFactory;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Story;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService.TestCallback;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.StoryService;
import com.github.enerccio.lingollm.domain.service.StoryWritingService;
import com.github.enerccio.lingollm.domain.service.TestService;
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

public class StoryWritingServiceImpl implements StoryWritingService {

    private static final Logger log = LoggerFactory.getLogger(StoryWritingServiceImpl.class);

    private static final ObjectMapper JSON = new ObjectMapper();

    /** The section of the questions in the test. */
    public static final String SECTION = "story";

    private static final String SINGLE = typeOf(new SingleChoiceFactory());
    private static final String WRITING = typeOf(new WritingQuestionFactory());

    @Autowired
    private StoryService storyService;

    @Autowired
    private TestService testService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private InferenceServices inferenceServices;

    @Autowired
    private TemplateService templateService;

    @Autowired
    private List<LanguageDefinitionService> definitions;

    private static String typeOf(TestQuestionFactory factory) {
        return factory.createHandler(new Test(), new TestQuestion()).getLlmTypeName();
    }

    @Override
    @NoTx
    public CancellationToken write(Language language, AI ai, String plot, CEFR level, StoryCallback callback)
            throws Exception {
        if (language == null || language.getId() == null || ai == null || callback == null
                || StringUtils.isBlank(plot)) {
            throw new IllegalArgumentException("A stored profile, an AI, a plot and a callback are required");
        }
        Language profile = languageService.find(language);
        CEFR storyLevel = level != null ? level : profile.getUserGrade() != null ? profile.getUserGrade() : CEFR.A1;
        Writing writing = new Writing(profile, ai, callback);
        writing.sendStory(plot.trim(), storyLevel);
        return writing.token;
    }

    @Override
    @NoTx
    public CancellationToken writeQuestions(Story story, AI ai, StoryCallback callback) throws Exception {
        if (story == null || story.getId() == null || ai == null || callback == null) {
            throw new IllegalArgumentException("A stored story, an AI and a callback are required");
        }
        Story loaded = storyService.find(story.getId());
        if (loaded == null) {
            throw new IllegalArgumentException("No such story");
        }
        Writing writing = new Writing(languageService.find(loaded.getLanguage()), ai, callback);
        writing.story = loaded;
        writing.sendQuestions();
        return writing.token;
    }

    /** The schema of the story: its title, the text and the translation. */
    static ObjectNode schema() {
        ObjectNode schema = JSON.createObjectNode();
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        properties.putObject("title").put("type", "string");
        properties.putObject("story").put("type", "string");
        properties.putObject("translation").put("type", "string");
        schema.putArray("required").add("title").add("story").add("translation");
        schema.put("additionalProperties", false);
        return schema;
    }

    /** The questions of a story: single choice, the last one written by the learner. */
    static List<TestQuestionRequest> requests(CEFR level) {
        List<TestQuestionRequest> requests = new ArrayList<>();
        for (int i = 0; i < QUESTIONS; i++) {
            boolean written = i == QUESTIONS - 1;
            TestQuestionRequest request = new TestQuestionRequest(SECTION, written ? WRITING : SINGLE, written
                    ? "A short answer the learner writes in the language: about what happens in the story, why, or "
                    + "what a character does or feels; answerable from the story only."
                    : "Reading comprehension of the story: one detail, event or reason of the story, in order of the "
                    + "story; the choices are plausible, exactly one is right by the story.");
            request.setLevel(level);
            requests.add(request);
        }
        return requests;
    }

    /** The instructions of the test: the story, which the learner reads while answering. */
    static String instructions(Story story) {
        return "These questions test whether the learner understood the short story below, which is shown to them "
                + "above the questions. Every question must be about the story and answerable from it alone; do not "
                + "ask about things the story does not say. Ask in the language of the story, with words of the story "
                + "and of its level.\n\nTitle: " + story.getTitle() + "\n\n" + story.getText();
    }

    private final class Writing {
        final Language profile;
        final AI ai;
        final StoryCallback callback;
        final RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        final CancellationToken token = new CancellationToken();
        volatile CancellationToken current;
        Story story;
        int attempt;
        List<String> problems = List.of();
        String plot;
        CEFR level;

        Writing(Language profile, AI ai, StoryCallback callback) {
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

        void sendStory(String plot, CEFR level) throws Exception {
            this.plot = plot;
            this.level = level;
            sendStory();
        }

        void sendStory() throws Exception {
            Map<String, Object> variables = new LinkedHashMap<>();
            variables.put("language", StringUtils.capitalize(profile.getLanguage().name().toLowerCase()));
            variables.put("level", level.name());
            variables.put("levelDescription", level.getDescription());
            variables.put("plot", plot);
            variables.put("words", StoryWritingService.words(level));
            variables.put("problems", problems);
            String template = languageService.getWriteStoryPrompt(profile);
            if (StringUtils.isBlank(template)) {
                throw new IllegalStateException("There is no prompt for the stories of " + profile.getLanguage());
            }
            String prompt = templateService.processTemplate(template, "writeStoryPrompt", new PromptData(variables));
            current = inferenceServices.forAI(ai).infer(List.of(LLMChatMessage.of(LLMRole.USER, prompt)), null,
                    schema(), new InferenceResultCallback() {
                        @Override
                        public void onResult(String text, SchemaCheck check) {
                            step(() -> written(text, check));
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
            if (token.isCancelled()) {
                cancelled();
                return;
            }
            List<String> errors = new ArrayList<>(check.valid() ? List.of() : check.errors());
            String title = null;
            String body = null;
            String translation = null;
            if (errors.isEmpty()) {
                JsonObject answer = JsonParser.parseString(StructuredOutputs.cleanJson(text)).getAsJsonObject();
                title = trim(answer.get("title"));
                body = trim(answer.get("story"));
                translation = trim(answer.get("translation"));
                if (title == null) {
                    errors.add("/title: must not be blank");
                }
                if (body == null) {
                    errors.add("/story: must not be blank");
                }
                if (translation == null) {
                    errors.add("/translation: must not be blank");
                }
            }
            if (!errors.isEmpty()) {
                log.warn("The story was rejected (attempt {} of {}): {}", attempt + 1, MAX_ATTEMPTS, errors);
                if (++attempt >= MAX_ATTEMPTS) {
                    throw new IllegalStateException("The model did not write the story: " + String.join("; ", errors));
                }
                problems = errors;
                sendStory();
                return;
            }
            Story written = new Story();
            written.setLanguage(profile);
            written.setTitle(StringUtils.abbreviate(title, 255));
            written.setLevel(level);
            written.setPlot(plot);
            written.setText(body);
            written.setTranslation(translation);
            story = storyService.save(written);
            callback.onStoryWritten(story);
            if (token.isCancelled()) {
                cancelled();
                return;
            }
            sendQuestions();
        }

        void sendQuestions() throws Exception {
            LanguageDefinitionService definition = definitions.stream()
                    .filter(candidate -> candidate.getLanguage() == profile.getLanguage())
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("No definition of " + profile.getLanguage()));
            CEFR questionLevel = story.getLevel() != null ? story.getLevel() : CEFR.A1;
            current = definition.createTest(profile, ai, story.getTitle(), TestType.STORY, requests(questionLevel),
                    instructions(story), new TestCallback() {
                        @Override
                        public void onTest(Test test) {
                            step(() -> questionsWritten(test));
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

        void questionsWritten(Test test) throws Exception {
            Story target = storyService.find(story.getId());
            if (target == null || token.isCancelled()) {
                // the story was deleted meanwhile, or the writing stopped: the questions are of no use
                testService.delete(test, true);
                if (target == null) {
                    throw new IllegalStateException("The story was deleted");
                }
                cancelled();
                return;
            }
            Test old = target.getTest() == null ? null : testService.find(target.getTest().getId());
            target.setTest(test);
            Story saved = storyService.save(target);
            if (old != null) {
                testService.delete(old, false);
            }
            callback.onStory(saved);
        }

        private static String trim(JsonElement element) {
            return element == null || !element.isJsonPrimitive() ? null : StringUtils.trimToNull(element.getAsString());
        }

        void step(Step step) {
            try (InRequestScope _ = new InRequestScope(attributes)) {
                step.run();
            } catch (Throwable e) {
                fail(e);
            }
        }

        void fail(Throwable e) {
            log.warn("The story could not be written: {}", e.getMessage());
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

    @FunctionalInterface
    private interface Step {
        void run() throws Exception;
    }
}
