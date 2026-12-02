package com.github.enerccio.lingollm.domain.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.GrammarSentence;
import com.github.enerccio.lingollm.domain.model.GrammarSentence.NearMiss;
import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.GrammarWritingService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class GrammarWritingServiceImpl implements GrammarWritingService {

    private static final Logger log = LoggerFactory.getLogger(GrammarWritingServiceImpl.class);

    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private GrammarService grammarService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private InferenceServices inferenceServices;

    @Autowired
    private TemplateService templateService;

    @Override
    @NoTx
    public CancellationToken write(Grammar grammar, AI ai, boolean explanation, GrammarCallback callback)
            throws Exception {
        if (grammar == null || grammar.getId() == null || ai == null || callback == null) {
            throw new IllegalArgumentException("A stored grammar point, an AI and a callback are required");
        }
        Grammar loaded = grammarService.find(grammar.getId());
        if (loaded == null) {
            throw new IllegalArgumentException("No such grammar point");
        }
        Language profile = languageService.find(loaded.getLanguage());
        Writing writing = new Writing(loaded, profile, ai, explanation, callback);
        writing.send();
        return writing.token;
    }

    /** The schema of the answer: the explanation when asked for, exactly {@code count} sentences. */
    static ObjectNode schema(boolean explanation, int count) {
        ObjectNode sentence = JSON.createObjectNode();
        sentence.put("type", "object");
        ObjectNode sentenceProperties = sentence.putObject("properties");
        sentenceProperties.putObject("sentence").put("type", "string");
        sentenceProperties.putObject("target").put("type", "string");
        sentenceProperties.putObject("hint").put("type", "string");
        sentenceProperties.putObject("reading").put("type", "string");
        sentenceProperties.putObject("cue").put("type", "string");
        sentenceProperties.putObject("alternatives").put("type", "array").putObject("items").put("type", "string");
        ObjectNode nearMiss = JSON.createObjectNode();
        nearMiss.put("type", "object");
        nearMiss.putObject("properties").putObject("answer").put("type", "string");
        ((ObjectNode) nearMiss.get("properties")).putObject("nudge").put("type", "string");
        nearMiss.putArray("required").add("answer").add("nudge");
        nearMiss.put("additionalProperties", false);
        sentenceProperties.putObject("nearMisses").put("type", "array").set("items", nearMiss);
        sentenceProperties.putObject("translation").put("type", "string");
        sentence.putArray("required").add("sentence").add("target").add("hint").add("reading").add("cue")
                .add("alternatives").add("nearMisses").add("translation");
        sentence.put("additionalProperties", false);

        ObjectNode schema = JSON.createObjectNode();
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        if (explanation) {
            properties.putObject("explanation").put("type", "string");
        }
        properties.putObject("clue").put("type", "string");
        ObjectNode list = properties.putObject("sentences");
        list.put("type", "array").put("minItems", count).put("maxItems", count);
        list.set("items", sentence);
        var required = schema.putArray("required");
        if (explanation) {
            required.add("explanation");
        }
        required.add("clue");
        required.add("sentences");
        schema.put("additionalProperties", false);
        return schema;
    }

    private final class Writing {
        final Grammar grammar;
        final Language profile;
        final AI ai;
        final boolean explanation;
        final GrammarCallback callback;
        final RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        final CancellationToken token = new CancellationToken();
        volatile CancellationToken current;
        int attempt;
        List<String> problems = List.of();

        Writing(Grammar grammar, Language profile, AI ai, boolean explanation, GrammarCallback callback) {
            this.grammar = grammar;
            this.profile = profile;
            this.ai = ai;
            this.explanation = explanation;
            this.callback = callback;
            token.onCancel(() -> {
                CancellationToken inner = current;
                if (inner != null) {
                    inner.cancel();
                }
            });
        }

        void send() throws Exception {
            CEFR level = profile.getUserGrade() == null ? CEFR.A1 : profile.getUserGrade();
            Map<String, Object> variables = new LinkedHashMap<>();
            variables.put("language", StringUtils.capitalize(profile.getLanguage().name().toLowerCase()));
            variables.put("level", level.name());
            variables.put("levelDescription", level.getDescription());
            variables.put("name", grammar.getName());
            variables.put("reading", StringUtils.defaultString(grammar.getReading()));
            variables.put("meaning", StringUtils.defaultString(grammar.getMeaning()));
            variables.put("grammarLevel", grammar.getLevel() == null ? "" : grammar.getLevel().name());
            variables.put("withExplanation", explanation);
            variables.put("count", SENTENCES);
            List<String> existing = new ArrayList<>(grammar.getExamples());
            grammar.getSentences().forEach(sentence -> existing.add(sentence.sentence()));
            variables.put("existing", existing);
            variables.put("problems", problems);
            String template = languageService.getWriteGrammarPrompt(profile);
            if (StringUtils.isBlank(template)) {
                throw new IllegalStateException("There is no prompt for the grammar of " + profile.getLanguage());
            }
            String prompt = templateService.processTemplate(template, "writeGrammarPrompt", new PromptData(variables));
            current = inferenceServices.forAI(ai).infer(List.of(LLMChatMessage.of(LLMRole.USER, prompt)), null,
                    schema(explanation, SENTENCES), new InferenceResultCallback() {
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
            String article = null;
            String clue = null;
            List<GrammarSentence> sentences = new ArrayList<>();
            if (errors.isEmpty()) {
                JsonObject answer = JsonParser.parseString(StructuredOutputs.cleanJson(text)).getAsJsonObject();
                if (explanation) {
                    article = StringUtils.trimToNull(answer.get("explanation").getAsString());
                    if (article == null) {
                        errors.add("/explanation: must not be blank");
                    }
                }
                clue = trim(answer.get("clue"));
                if (StringUtils.isBlank(clue)) {
                    errors.add("/clue: must not be blank");
                }
                Set<String> known = new HashSet<>();
                grammar.getSentences().forEach(sentence -> known.add(sentence.sentence()));
                known.addAll(grammar.getExamples());
                JsonArray list = answer.getAsJsonArray("sentences");
                for (int i = 0; i < list.size(); i++) {
                    JsonObject item = list.get(i).getAsJsonObject();
                    GrammarSentence sentence = new GrammarSentence(trim(item.get("sentence")),
                            trim(item.get("target")), trim(item.get("translation")), trim(item.get("hint")),
                            trim(item.get("reading")), trim(item.get("cue")), strings(item.get("alternatives")),
                            nearMisses(item.get("nearMisses")));
                    String problem = problem(sentence, profile.getLanguage());
                    if (problem != null) {
                        errors.add("/sentences/" + i + "/" + problem);
                    } else if (!known.add(sentence.sentence())) {
                        errors.add("/sentences/" + i + "/sentence: the learner has this sentence already");
                    } else {
                        sentences.add(sentence);
                    }
                }
            }
            if (!errors.isEmpty()) {
                log.warn("The grammar point {} was rejected (attempt {} of {}): {}", grammar.getName(), attempt + 1,
                        MAX_ATTEMPTS, errors);
                if (++attempt >= MAX_ATTEMPTS) {
                    throw new IllegalStateException("The model did not write the grammar point: "
                            + String.join("; ", errors));
                }
                problems = errors;
                send();
                return;
            }
            Grammar target = grammarService.find(grammar.getId());
            if (target == null) {
                throw new IllegalStateException("The grammar point was deleted");
            }
            if (article != null) {
                target.setExplanation(article);
            }
            // a clue of the learner's own is kept unless the whole grammar point is written again
            if (clue != null && (explanation || StringUtils.isBlank(target.getClue()))) {
                target.setClue(clue);
            }
            List<GrammarSentence> all = new ArrayList<>(target.getSentences());
            all.addAll(sentences);
            target.setSentences(all);
            Grammar saved = grammarService.save(target);
            callback.onWritten(saved);
        }

        private static String trim(JsonElement element) {
            return element == null || !element.isJsonPrimitive() ? null : element.getAsString().trim();
        }

        void step(Step step) {
            try (InRequestScope _ = new InRequestScope(attributes)) {
                step.run();
            } catch (Throwable e) {
                fail(e);
            }
        }

        void fail(Throwable e) {
            log.warn("The grammar point {} could not be written: {}", grammar.getName(), e.getMessage());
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
    /**
     * What is wrong with a written sentence (a JSON Pointer below the sentence and the problem), null when nothing: the
     * parts of the target must be in the sentence in order, the translation must mark the target in bold, and a
     * Japanese target with kanji needs its reading in kana.
     */
    static String problem(GrammarSentence sentence, Languages language) {
        if (!sentence.isValid()) {
            return "target: every part must be a part of the sentence, copied exactly, in the order of the sentence"
                    + " (parts separated by \" " + GrammarSentence.PART_SEPARATOR + " \")";
        }
        if (sentence.translationPieces().size() < 3) {
            return "translation: put the words that translate the target in **bold**";
        }
        if (language == Languages.JAPANESE && hasKanji(sentence.target())) {
            if (StringUtils.isBlank(sentence.reading())) {
                return "reading: the target has kanji, give its reading in hiragana";
            }
            if (hasKanji(sentence.reading())) {
                return "reading: write the reading in hiragana only";
            }
        }
        return null;
    }

    private static List<NearMiss> nearMisses(JsonElement element) {
        List<NearMiss> values = new ArrayList<>();
        if (element != null && element.isJsonArray()) {
            element.getAsJsonArray().forEach(value -> {
                if (value.isJsonObject()) {
                    JsonObject object = value.getAsJsonObject();
                    values.add(new NearMiss(Writing.trim(object.get("answer")), Writing.trim(object.get("nudge"))));
                }
            });
        }
        return values;
    }

    private static List<String> strings(JsonElement element) {
        List<String> values = new ArrayList<>();
        if (element != null && element.isJsonArray()) {
            element.getAsJsonArray().forEach(value -> {
                if (value.isJsonPrimitive()) {
                    values.add(value.getAsString());
                }
            });
        }
        return values;
    }

    private static boolean hasKanji(String text) {
        return text != null && text.codePoints()
                .anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN);
    }

}
