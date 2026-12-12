package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.webhook.LingoLLMWebhookEvents;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.model.TranslationHelp;
import com.github.enerccio.lingollm.domain.model.TranslationSentence;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.TranslationExerciseService;
import com.github.enerccio.lingollm.domain.service.TranslationService;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Furigana;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.service.InferenceService.ChunkType;
import com.github.enerccio.llm.commons.domain.service.InferenceService.InferenceAsyncCallback;
import com.github.enerccio.llm.commons.domain.service.InferenceService.InferenceAsyncController;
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

public class TranslationExerciseServiceImpl implements TranslationExerciseService {

    private static final Logger log = LoggerFactory.getLogger(TranslationExerciseServiceImpl.class);

    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private TranslationService translationService;

    @Autowired
    private LingoLLMWebhookEvents webhookEvents;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private InferenceServices inferenceServices;

    @Autowired
    private TemplateService templateService;

    @Override
    @NoTx
    public CancellationToken write(Language language, AI ai, String topic, CEFR level, int count,
                                   TranslationCallback callback) throws Exception {
        return write(language, ai, topic, null, level, count, callback);
    }

    @Override
    @NoTx
    public CancellationToken write(Language language, AI ai, String topic, String practise, CEFR level, int count,
                                   TranslationCallback callback) throws Exception {
        if (language == null || language.getId() == null || ai == null || callback == null
                || StringUtils.isBlank(topic)) {
            throw new IllegalArgumentException("A stored profile, an AI, a topic and a callback are required");
        }
        if (count < MIN_SENTENCES || count > MAX_SENTENCES) {
            throw new IllegalArgumentException("An exercise has " + MIN_SENTENCES + " to " + MAX_SENTENCES
                    + " sentences");
        }
        Language profile = languageService.find(language);
        CEFR sentenceLevel = level != null ? level : profile.getUserGrade() != null ? profile.getUserGrade() : CEFR.A1;
        Writing writing = new Writing(profile, ai, callback, topic.trim(), sentenceLevel, count);
        writing.practise = StringUtils.trimToEmpty(practise);
        writing.send();
        return writing.token;
    }

    @Override
    @NoTx
    public CancellationToken grade(Translation translation, AI ai, TranslationCallback callback) throws Exception {
        if (translation == null || translation.getId() == null || ai == null || callback == null) {
            throw new IllegalArgumentException("A stored exercise, an AI and a callback are required");
        }
        Translation loaded = translationService.find(translation.getId());
        if (loaded == null) {
            throw new IllegalArgumentException("No such translation exercise");
        }
        List<TranslationSentence> sentences = loaded.getSentences();
        if (sentences.isEmpty() || !sentences.stream().allMatch(TranslationSentence::isAnswered)) {
            throw new IllegalStateException("Every sentence must be answered before the grading");
        }
        Grading grading = new Grading(languageService.find(loaded.getLanguage()), ai, callback, loaded);
        grading.send();
        return grading.token;
    }

    @Override
    @NoTx
    public CancellationToken help(Translation translation, int sentence, String part, AI ai,
                                  TranslationCallback callback) throws Exception {
        if (translation == null || translation.getId() == null || ai == null || callback == null
                || StringUtils.isBlank(part)) {
            throw new IllegalArgumentException("A stored exercise, an AI, a part of the sentence and a callback are "
                    + "required");
        }
        String selected = part.strip().replaceAll("\\s+", " ");
        if (selected.length() > MAX_HELP_PART) {
            throw new IllegalArgumentException("A part of a sentence has at most " + MAX_HELP_PART + " characters");
        }
        Translation loaded = translationService.find(translation.getId());
        if (loaded == null) {
            throw new IllegalArgumentException("No such translation exercise");
        }
        if (loaded.isGraded()) {
            throw new IllegalStateException("A graded exercise gives no help");
        }
        List<TranslationSentence> sentences = loaded.getSentences();
        if (sentence < 0 || sentence >= sentences.size()) {
            throw new IllegalArgumentException("No such sentence: " + sentence);
        }
        Helping helping = new Helping(languageService.find(loaded.getLanguage()), ai, callback, loaded, sentence,
                selected);
        helping.send();
        return helping.token;
    }

    @Override
    @NoTx
    public CancellationToken ask(Translation translation, int sentence, List<Turn> history, String question, AI ai,
                                 AskCallback callback) throws Exception {
        if (translation == null || translation.getId() == null || ai == null || callback == null
                || StringUtils.isBlank(question)) {
            throw new IllegalArgumentException("A stored exercise, an AI, a question and a callback are required");
        }
        Translation loaded = translationService.find(translation.getId());
        if (loaded == null) {
            throw new IllegalArgumentException("No such translation exercise");
        }
        List<TranslationSentence> sentences = loaded.getSentences();
        if (sentence < 0 || sentence >= sentences.size()) {
            throw new IllegalArgumentException("No such sentence: " + sentence);
        }
        Language profile = languageService.find(loaded.getLanguage());
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, askPrompt(profile, loaded, sentences.get(sentence))));
        for (Turn turn : history == null ? List.<Turn>of() : history) {
            payload.add(LLMChatMessage.of(turn.role() == LLMRole.ASSISTANT ? LLMRole.ASSISTANT : LLMRole.USER,
                    turn.text()));
        }
        payload.add(LLMChatMessage.of(LLMRole.USER, question.strip()));

        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        StringBuilder answer = new StringBuilder();
        return inferenceServices.forAI(ai).stream(payload, new InferenceAsyncCallback() {
            @Override
            public void onChunk(InferenceAsyncController controller, ChunkType chunkType, String chunk)
                    throws Exception {
                if (chunkType == ChunkType.RESPONSE) {
                    answer.append(chunk);
                    callback.onChunk(chunk);
                }
                // the stream is pulled: the next chunk (or the completion) comes when asked for
                controller.continueInference();
            }

            @Override
            public void onCompletion() throws Exception {
                try (InRequestScope _ = new InRequestScope(attributes)) {
                    String reply = answer.toString().strip();
                    if (reply.isEmpty()) {
                        callback.onError(new IllegalStateException("The model answered nothing"));
                    } else {
                        callback.onReply(reply);
                    }
                }
            }

            @Override
            public void onCancel() throws Exception {
                callback.onCancel();
            }

            @Override
            public void onError(Throwable exception) throws Exception {
                log.warn("The model could not answer a question about a translation: {}", exception.getMessage());
                callback.onError(exception);
            }

            @Override
            public boolean isDead() {
                return false;
            }
        });
    }

    /** What the model knows about the sentence when it answers: the system prompt of the temporary chat. */
    private String askPrompt(Language profile, Translation translation, TranslationSentence sentence)
            throws Exception {
        CEFR level = translation.getLevel() != null ? translation.getLevel() : CEFR.A1;
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("language", languageName(profile));
        variables.put("level", level.name());
        variables.put("levelDescription", level.getDescription());
        variables.put("topic", StringUtils.defaultString(translation.getTopic()));
        variables.put("sentence", sentence.sentence());
        variables.put("sample", plain(profile, sentence.sample()));
        variables.put("answer", StringUtils.defaultString(sentence.answer(), "(none written)"));
        if (sentence.verdict() != null) {
            variables.put("verdict", sentence.verdict().name());
            variables.put("correction", plain(profile, sentence.correction()));
            variables.put("explanation", plain(profile, sentence.explanation()));
        }
        List<Map<String, Object>> helps = new ArrayList<>();
        for (TranslationHelp help : sentence.helps()) {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("part", help.part());
            value.put("translation", plain(profile, help.translation()));
            helps.add(value);
        }
        variables.put("helps", helps);
        String template = languageService.getAskTranslationPrompt(profile);
        if (StringUtils.isBlank(template)) {
            throw new IllegalStateException("There is no prompt for the questions about the translations of "
                    + profile.getLanguage());
        }
        return templateService.processTemplate(template, "askTranslationPrompt", new PromptData(variables));
    }

    /** The schema of a help: the part in the language, a note for the learner. */
    static ObjectNode helpSchema() {
        ObjectNode schema = JSON.createObjectNode();
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        properties.putObject("translation").put("type", "string");
        properties.putObject("note").put("type", "string");
        schema.putArray("required").add("translation").add("note");
        schema.put("additionalProperties", false);
        return schema;
    }

    /** The schema of the sentences: an English sentence and a good translation of each. */
    static ObjectNode writeSchema() {
        ObjectNode schema = JSON.createObjectNode();
        schema.put("type", "object");
        ObjectNode sentence = schema.putObject("properties").putObject("sentences")
                .put("type", "array").putObject("items");
        sentence.put("type", "object");
        ObjectNode properties = sentence.putObject("properties");
        properties.putObject("sentence").put("type", "string");
        properties.putObject("translation").put("type", "string");
        sentence.putArray("required").add("sentence").add("translation");
        sentence.put("additionalProperties", false);
        schema.putArray("required").add("sentences");
        schema.put("additionalProperties", false);
        return schema;
    }

    /** The schema of the grading: a verdict, a correction and an explanation for every sentence, and a summary. */
    static ObjectNode gradeSchema() {
        ObjectNode schema = JSON.createObjectNode();
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        ObjectNode verdict = properties.putObject("verdicts").put("type", "array").putObject("items");
        verdict.put("type", "object");
        ObjectNode verdictProperties = verdict.putObject("properties");
        verdictProperties.putObject("verdict").put("type", "string").putArray("enum")
                .add(TestVerdict.CORRECT.name()).add(TestVerdict.PARTIAL.name()).add(TestVerdict.WRONG.name());
        verdictProperties.putObject("correction").put("type", "string");
        verdictProperties.putObject("explanation").put("type", "string");
        verdict.putArray("required").add("verdict").add("correction").add("explanation");
        verdict.put("additionalProperties", false);
        properties.putObject("summary").put("type", "string");
        schema.putArray("required").add("verdicts").add("summary");
        schema.put("additionalProperties", false);
        return schema;
    }

    private static String languageName(Language profile) {
        return StringUtils.capitalize(profile.getLanguage().name().toLowerCase());
    }

    /**
     * What the model is shown of a text it wrote itself: Japanese is written with the readings in brackets (the screen
     * draws them as furigana), the model reads it without them.
     */
    private static String plain(Language profile, String text) {
        return profile.getLanguage() == Languages.JAPANESE ? Furigana.withoutReadings(text) : text;
    }

    private static String trim(JsonElement element) {
        return element == null || !element.isJsonPrimitive() ? null : StringUtils.trimToNull(element.getAsString());
    }

    /** Writes a new exercise. */
    private final class Writing extends Request {
        final String topic;
        final CEFR level;
        final int count;
        String practise = "";

        Writing(Language profile, AI ai, TranslationCallback callback, String topic, CEFR level, int count) {
            super(profile, ai, callback);
            this.topic = topic;
            this.level = level;
            this.count = count;
        }

        @Override
        String prompt() throws Exception {
            Map<String, Object> variables = new LinkedHashMap<>();
            variables.put("language", languageName(profile));
            variables.put("level", level.name());
            variables.put("levelDescription", level.getDescription());
            variables.put("topic", topic);
            variables.put("practise", practise);
            variables.put("count", count);
            variables.put("problems", problems);
            String template = languageService.getWriteTranslationsPrompt(profile);
            if (StringUtils.isBlank(template)) {
                throw new IllegalStateException("There is no prompt for the translations of " + profile.getLanguage());
            }
            return templateService.processTemplate(template, "writeTranslationsPrompt", new PromptData(variables));
        }

        @Override
        ObjectNode schema() {
            return writeSchema();
        }

        @Override
        List<String> accept(JsonObject answer) throws Exception {
            List<String> errors = new ArrayList<>();
            List<TranslationSentence> sentences = new ArrayList<>();
            JsonElement array = answer.get("sentences");
            if (array == null || !array.isJsonArray()) {
                return List.of("/sentences: must be an array");
            }
            JsonArray items = array.getAsJsonArray();
            for (int i = 0; i < items.size() && sentences.size() < count; i++) {
                JsonElement item = items.get(i);
                if (!item.isJsonObject()) {
                    errors.add("/sentences/" + i + ": must be an object");
                    continue;
                }
                String sentence = trim(item.getAsJsonObject().get("sentence"));
                String translation = trim(item.getAsJsonObject().get("translation"));
                if (sentence == null) {
                    errors.add("/sentences/" + i + "/sentence: must not be blank");
                } else if (translation == null) {
                    errors.add("/sentences/" + i + "/translation: must not be blank");
                } else {
                    sentences.add(TranslationSentence.of(sentence, translation));
                }
            }
            if (errors.isEmpty() && sentences.size() < count) {
                errors.add("/sentences: must have exactly " + count + " items, not " + items.size());
            }
            if (!errors.isEmpty()) {
                return errors;
            }
            Translation translation = new Translation();
            translation.setLanguage(profile);
            translation.setTopic(StringUtils.abbreviate(topic, 255));
            translation.setLevel(level);
            translation.setSentences(sentences);
            callback.onDone(translationService.save(translation));
            return List.of();
        }
    }

    /** Says how a part of a sentence is translated, and keeps it with the sentence. */
    private final class Helping extends Request {
        final Translation translation;
        final int index;
        final String part;

        Helping(Language profile, AI ai, TranslationCallback callback, Translation translation, int index,
                String part) {
            super(profile, ai, callback);
            this.translation = translation;
            this.index = index;
            this.part = part;
        }

        @Override
        String prompt() throws Exception {
            CEFR level = translation.getLevel() != null ? translation.getLevel() : CEFR.A1;
            TranslationSentence sentence = translation.getSentences().get(index);
            Map<String, Object> variables = new LinkedHashMap<>();
            variables.put("language", languageName(profile));
            variables.put("level", level.name());
            variables.put("levelDescription", level.getDescription());
            variables.put("topic", StringUtils.defaultString(translation.getTopic()));
            variables.put("sentence", sentence.sentence());
            variables.put("sample", plain(profile, sentence.sample()));
            variables.put("part", part);
            variables.put("problems", problems);
            String template = languageService.getHelpTranslationPrompt(profile);
            if (StringUtils.isBlank(template)) {
                throw new IllegalStateException("There is no prompt for the help with the translations of "
                        + profile.getLanguage());
            }
            return templateService.processTemplate(template, "helpTranslationPrompt", new PromptData(variables));
        }

        @Override
        ObjectNode schema() {
            return helpSchema();
        }

        @Override
        List<String> accept(JsonObject answer) throws Exception {
            String translated = trim(answer.get("translation"));
            if (translated == null) {
                return List.of("/translation: must not be blank");
            }
            Translation target = translationService.find(translation.getId());
            if (target == null) {
                throw new IllegalStateException("The translation exercise was deleted");
            }
            if (target.isGraded()) {
                throw new IllegalStateException("The translation exercise was graded during the help");
            }
            List<TranslationSentence> sentences = target.getSentences();
            if (index >= sentences.size() || !StringUtils.equals(sentences.get(index).sentence(),
                    translation.getSentences().get(index).sentence())) {
                throw new IllegalStateException("The sentence was changed during the help");
            }
            sentences.set(index, sentences.get(index).withHelp(new TranslationHelp(part, translated,
                    trim(answer.get("note")))));
            target.setSentences(sentences);
            callback.onDone(translationService.save(target));
            return List.of();
        }
    }

    /** Grades the translations of an exercise. */
    private final class Grading extends Request {
        final Translation translation;
        final List<TranslationSentence> sentences;

        Grading(Language profile, AI ai, TranslationCallback callback, Translation translation) {
            super(profile, ai, callback);
            this.translation = translation;
            this.sentences = translation.getSentences();
        }

        @Override
        String prompt() throws Exception {
            CEFR level = translation.getLevel() != null ? translation.getLevel() : CEFR.A1;
            List<Map<String, Object>> items = new ArrayList<>();
            for (int i = 0; i < sentences.size(); i++) {
                TranslationSentence sentence = sentences.get(i);
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("number", i + 1);
                item.put("sentence", sentence.sentence());
                item.put("sample", plain(profile, sentence.sample()));
                item.put("answer", sentence.answer());
                List<Map<String, Object>> helps = new ArrayList<>();
                for (TranslationHelp help : sentence.helps()) {
                    Map<String, Object> value = new LinkedHashMap<>();
                    value.put("part", help.part());
                    value.put("translation", plain(profile, help.translation()));
                    helps.add(value);
                }
                item.put("helps", helps);
                items.add(item);
            }
            Map<String, Object> variables = new LinkedHashMap<>();
            variables.put("language", languageName(profile));
            variables.put("level", level.name());
            variables.put("levelDescription", level.getDescription());
            variables.put("topic", StringUtils.defaultString(translation.getTopic()));
            variables.put("sentenceCount", sentences.size());
            variables.put("sentences", items);
            variables.put("problems", problems);
            String template = languageService.getGradeTranslationsPrompt(profile);
            if (StringUtils.isBlank(template)) {
                throw new IllegalStateException("There is no prompt for grading the translations of "
                        + profile.getLanguage());
            }
            return templateService.processTemplate(template, "gradeTranslationsPrompt", new PromptData(variables));
        }

        @Override
        ObjectNode schema() {
            return gradeSchema();
        }

        @Override
        List<String> accept(JsonObject answer) throws Exception {
            JsonElement array = answer.get("verdicts");
            if (array == null || !array.isJsonArray()) {
                return List.of("/verdicts: must be an array");
            }
            JsonArray verdicts = array.getAsJsonArray();
            if (verdicts.size() != sentences.size()) {
                return List.of("/verdicts: must have exactly " + sentences.size() + " items, not " + verdicts.size());
            }
            List<String> errors = new ArrayList<>();
            List<TranslationSentence> graded = new ArrayList<>();
            for (int i = 0; i < verdicts.size(); i++) {
                JsonElement item = verdicts.get(i);
                TestVerdict verdict = item.isJsonObject() ? verdictOf(trim(item.getAsJsonObject().get("verdict")))
                        : null;
                if (verdict == null) {
                    errors.add("/verdicts/" + i + "/verdict: must be CORRECT, PARTIAL or WRONG");
                    continue;
                }
                JsonObject object = item.getAsJsonObject();
                String correction = verdict == TestVerdict.CORRECT ? null : trim(object.get("correction"));
                graded.add(sentences.get(i).graded(verdict, correction, trim(object.get("explanation"))));
            }
            if (!errors.isEmpty()) {
                return errors;
            }
            Translation target = translationService.find(translation.getId());
            if (target == null) {
                throw new IllegalStateException("The translation exercise was deleted");
            }
            if (!sameAnswers(target.getSentences(), sentences)) {
                throw new IllegalStateException("The answers were changed during the grading");
            }
            target.setSentences(graded);
            target.setSummary(trim(answer.get("summary")));
            Translation saved = translationService.save(target);
            webhookEvents.translationGraded(saved);
            callback.onDone(saved);
            return List.of();
        }

        private static boolean sameAnswers(List<TranslationSentence> now, List<TranslationSentence> graded) {
            if (now.size() != graded.size()) {
                return false;
            }
            for (int i = 0; i < now.size(); i++) {
                if (!StringUtils.equals(now.get(i).answer(), graded.get(i).answer())) {
                    return false;
                }
            }
            return true;
        }

        private static TestVerdict verdictOf(String name) {
            for (TestVerdict verdict : TestVerdict.values()) {
                if (verdict.name().equalsIgnoreCase(StringUtils.defaultString(name))) {
                    return verdict;
                }
            }
            return null;
        }
    }

    /**
     * One request to the model with a schema, asked again (with what was wrong) up to {@link #MAX_ATTEMPTS} times.
     */
    private abstract class Request {
        final Language profile;
        final AI ai;
        final TranslationCallback callback;
        final RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        final CancellationToken token = new CancellationToken();
        volatile CancellationToken current;
        int attempt;
        List<String> problems = List.of();

        Request(Language profile, AI ai, TranslationCallback callback) {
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

        abstract String prompt() throws Exception;

        abstract ObjectNode schema();

        /** Saves what the model answered and tells the callback; returns what is wrong in the answer instead. */
        abstract List<String> accept(JsonObject answer) throws Exception;

        void send() throws Exception {
            current = inferenceServices.forAI(ai).infer(List.of(LLMChatMessage.of(LLMRole.USER, prompt())), null,
                    schema(), new InferenceResultCallback() {
                        @Override
                        public void onResult(String text, SchemaCheck check) {
                            step(() -> answered(text, check));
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

        void answered(String text, SchemaCheck check) throws Exception {
            if (token.isCancelled()) {
                cancelled();
                return;
            }
            List<String> errors = check.valid() ? parsed(text, this::accept) : check.errors();
            if (errors.isEmpty()) {
                return;
            }
            log.warn("The answer of the model was rejected (attempt {} of {}): {}", attempt + 1, MAX_ATTEMPTS, errors);
            if (++attempt >= MAX_ATTEMPTS) {
                throw new IllegalStateException("The model did not answer as asked: " + String.join("; ", errors));
            }
            problems = errors;
            send();
        }

        private List<String> parsed(String text, Accept accept) throws Exception {
            JsonElement element;
            try {
                element = JsonParser.parseString(StructuredOutputs.cleanJson(text));
            } catch (RuntimeException e) {
                return List.of("the answer must be JSON: " + e.getMessage());
            }
            if (!element.isJsonObject()) {
                return List.of("the answer must be a JSON object");
            }
            return accept.apply(element.getAsJsonObject());
        }

        void step(Step step) {
            try (InRequestScope _ = new InRequestScope(attributes)) {
                step.run();
            } catch (Throwable e) {
                fail(e);
            }
        }

        void fail(Throwable e) {
            log.warn("The translation exercise failed: {}", e.getMessage());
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
    private interface Accept {
        List<String> apply(JsonObject answer) throws Exception;
    }

    @FunctionalInterface
    private interface Step {
        void run() throws Exception;
    }
}
