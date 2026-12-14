package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.webhook.LingoLLMWebhookEvents;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.GradedBy;
import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.factories.TestQuestionFactory;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionResult;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService;
import com.github.enerccio.lingollm.domain.service.TestQuestionFactoryRegistry;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.TestService;
import com.github.enerccio.lingollm.ui.lang.languages.common.TestQuestionHandler;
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
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.context.request.RequestAttributes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class TestJudgingServiceImpl implements TestJudgingService {

    private static final Logger log = LoggerFactory.getLogger(TestJudgingServiceImpl.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    /** How many times the model is asked for the verdicts before the judging fails. */
    public static final int MAX_ATTEMPTS = 3;
    private static final String VERDICTS = "verdicts";
    private static final String QUESTIONS = "questions";
    private static final String IMPRESSIONS = "impressions";
    private static final String SUMMARY = "summary";

    /** What the model is asked: the written answers, a grade test whole, or every answer at the learner's request. */
    private enum Mode {
        ANSWERS, GRADE_TEST, REVIEW
    }

    @Autowired
    private LanguageService languageService;

    @Autowired
    private TestService testService;

    @Autowired
    private TestResultService resultService;

    @Autowired
    private LingoLLMWebhookEvents webhookEvents;

    @Autowired
    private TestQuestionService questionService;

    @Autowired
    private TestQuestionResultService answerService;

    @Autowired
    private TestQuestionFactoryRegistry questionFactories;

    @Autowired
    private TemplateService templateService;

    @Autowired
    private InferenceServices inferenceServices;

    /** A question of the attempt: its handler, its answer and the verdict of the server (null: the model's). */
    private static final class Item {
        final TestQuestion question;
        final TestQuestionHandler<?> handler;
        final TestQuestionResult answer;
        TestVerdict verdict;
        GradedBy gradedBy = GradedBy.SERVER;
        String feedback;

        Item(TestQuestion question, TestQuestionHandler<?> handler, TestQuestionResult answer) {
            this.question = question;
            this.handler = handler;
            this.answer = answer;
        }

        String answerText() {
            return answer == null || answer.isDontKnow() ? null : StringUtils.trimToNull(answer.getAnswer());
        }
    }

    /** The questions of the attempt in order, each judged by the server when it can. */
    private List<Item> items(TestResult result) throws Exception {
        return items(result, testOf(result));
    }

    private Test testOf(TestResult result) throws Exception {
        return testService.find(resultService.find(result.getId()).getTest().getId());
    }

    private List<Item> items(TestResult result, Test test) throws Exception {
        TestResult loaded = resultService.find(result.getId());
        Map<Long, TestQuestionResult> answers = new HashMap<>();
        for (TestQuestionResult answer : answerService.findByTestResult(loaded)) {
            if (answer.getQuestion() != null) {
                answers.put(answer.getQuestion().getId(), answer);
            }
        }
        List<Item> items = new ArrayList<>();
        for (TestQuestion question : questionService.findByTest(test)) {
            TestQuestionFactory factory = questionFactories.getFactory(question);
            TestQuestionHandler<?> handler = factory == null ? null : factory.createHandler(test, question);
            Item item = new Item(question, handler, answers.get(question.getId()));
            String text = item.answerText();
            if (text == null || handler == null) {
                item.verdict = TestVerdict.WRONG;
            } else {
                item.verdict = handler.judge(text);
            }
            items.add(item);
        }
        return items;
    }

    @Override
    public boolean needsModel(TestResult result) throws Exception {
        Test test = testOf(result);
        List<Item> items = items(result, test);
        // the model explains every question of a grade test
        return test.getType() == TestType.GRADE ? !items.isEmpty() : items.stream().anyMatch(item -> item.verdict == null);
    }

    @Override
    @NoTx
    public CancellationToken judge(Language language, TestResult result, AI ai, JudgeCallback callback) throws Exception {
        Language profile = languageService.find(language);
        Test test = testOf(result);
        List<Item> items = items(result, test);
        // the grade test finds the level out: the answers are judged by the levels of their questions, and the model
        // explains every question and writes the impressions
        boolean grade = test.getType() == TestType.GRADE;
        List<Item> forModel = grade ? items : items.stream().filter(item -> item.verdict == null).toList();
        Judging judging = new Judging(profile, test, result, ai, items, forModel, grade ? Mode.GRADE_TEST : Mode.ANSWERS,
                callback);
        // the first judging of the answers finishes the test for the webhooks; judging them again does not
        judging.announce = true;
        if (forModel.isEmpty()) {
            judging.finish();
        } else {
            if (ai == null) {
                throw new IllegalArgumentException("The answers need the model, but no AI was given");
            }
            judging.send();
        }
        return judging.token;
    }

    @Override
    @NoTx
    public CancellationToken judgeWithModel(Language language, TestResult result, AI ai, JudgeCallback callback)
            throws Exception {
        if (ai == null) {
            throw new IllegalArgumentException("Grading with AI needs an AI");
        }
        Language profile = languageService.find(language);
        Test test = testOf(result);
        List<Item> items = items(result, test);
        Mode mode = test.getType() == TestType.GRADE ? Mode.GRADE_TEST : Mode.REVIEW;
        Judging judging = new Judging(profile, test, result, ai, items, items, mode, callback);
        if (items.isEmpty()) {
            judging.finish();
        } else {
            judging.send();
        }
        return judging.token;
    }

    /** The schema of the verdicts of the model: exactly one per answer. */
    static ObjectNode verdictsSchema(int count) {
        ObjectNode item = JSON.createObjectNode();
        item.put("type", "object");
        ObjectNode properties = item.putObject("properties");
        ArrayNode values = properties.putObject("verdict").put("type", "string").putArray("enum");
        for (TestVerdict verdict : TestVerdict.values()) {
            values.add(verdict.name());
        }
        properties.putObject("feedback").put("type", "string");
        item.putArray("required").add("verdict").add("feedback");
        item.put("additionalProperties", false);

        ObjectNode schema = JSON.createObjectNode();
        schema.put("type", "object");
        ObjectNode list = schema.putObject("properties").putObject(VERDICTS);
        list.put("type", "array").put("minItems", count).put("maxItems", count);
        list.set("items", item);
        schema.putArray("required").add(VERDICTS);
        schema.put("additionalProperties", false);
        return schema;
    }

    /** The schema of the evaluation of a grade test: a verdict and an explanation per question, the impressions. */
    static ObjectNode gradeSchema(int count) {
        return gradeSchema(count, IMPRESSIONS);
    }

    /** As {@link #gradeSchema(int)}, the text about the whole attempt named {@code summary}. */
    static ObjectNode gradeSchema(int count, String summary) {
        ObjectNode item = JSON.createObjectNode();
        item.put("type", "object");
        ObjectNode properties = item.putObject("properties");
        properties.putObject("number").put("type", "integer");
        ArrayNode values = properties.putObject("verdict").put("type", "string").putArray("enum");
        for (TestVerdict verdict : TestVerdict.values()) {
            values.add(verdict.name());
        }
        properties.putObject("explanation").put("type", "string");
        item.putArray("required").add("number").add("verdict").add("explanation");
        item.put("additionalProperties", false);

        ObjectNode schema = JSON.createObjectNode();
        schema.put("type", "object");
        ObjectNode schemaProperties = schema.putObject("properties");
        ObjectNode list = schemaProperties.putObject(QUESTIONS);
        list.put("type", "array").put("minItems", count).put("maxItems", count);
        list.set("items", item);
        schemaProperties.putObject(summary).put("type", "string");
        schema.putArray("required").add(QUESTIONS).add(summary);
        schema.put("additionalProperties", false);
        return schema;
    }

    /** A question of a grade test for the prompt. */
    private static Map<String, Object> gradeQuestion(int number, Item item) {
        TestQuestionHandler<?> handler = item.handler;
        String answer = item.answerText() == null || handler == null ? null : handler.describeAnswer(item.answerText());
        Map<String, Object> question = new LinkedHashMap<>();
        question.put("number", number);
        question.put("level", item.question.getLevel() == null ? "" : item.question.getLevel().name());
        question.put("kind", handler == null ? "" : StringUtils.removeEnd(handler.getLlmTypeName(), "Handler"));
        question.put("instructions", handler == null ? "" : handler.getInstructionsText());
        question.put("context", handler == null ? "" : StringUtils.defaultString(handler.getContextText()));
        question.put("choices", handler == null ? "" : String.join(" / ", handler.getChoiceTexts()));
        question.put("correct", handler == null ? "" : StringUtils.defaultString(handler.getCorrectAnswerText()));
        question.put("answer", StringUtils.defaultString(answer));
        question.put("verdict", item.verdict == null ? "" : item.verdict.name());
        question.put("otherOrders", mayBeAccepted(item) ? "yes" : "");
        return question;
    }

    /** A wrong answer the model may still find right: another word order. */
    private static boolean mayBeAccepted(Item item) {
        return item.verdict == TestVerdict.WRONG && item.answerText() != null && item.handler != null
                && item.handler.hasOtherCorrectAnswers();
    }

    private final class Judging {
        /** Whether the judged answers are told to the webhooks ({@code test.finished}). */
        boolean announce;
        final Language profile;
        /** The judged test, loaded: the result's own link is a proxy whose session is gone when the judging finishes. */
        final Test test;
        final TestResult result;
        final AI ai;
        final List<Item> items;
        final List<Item> forModel;
        final Mode mode;
        final JudgeCallback callback;
        final RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        final CancellationToken token = new CancellationToken();
        volatile CancellationToken current;
        int attempt;
        List<String> problems = List.of();
        String impressions;

        Judging(Language profile, Test test, TestResult result, AI ai, List<Item> items, List<Item> forModel, Mode mode,
                JudgeCallback callback) {
            this.profile = profile;
            this.test = test;
            this.result = result;
            this.ai = ai;
            this.items = items;
            this.forModel = forModel;
            this.mode = mode;
            this.callback = callback;
            token.onCancel(() -> {
                CancellationToken inner = current;
                if (inner != null) {
                    inner.cancel();
                }
            });
        }

        void send() throws Exception {
            if (mode != Mode.ANSWERS) {
                sendGrade();
                return;
            }
            CEFR level = profile.getUserGrade() == null ? CEFR.A1 : profile.getUserGrade();
            List<Map<String, Object>> answers = new ArrayList<>();
            for (Item item : forModel) {
                Map<String, Object> answer = new LinkedHashMap<>();
                answer.put("number", answers.size() + 1);
                answer.put("question", item.handler.getInstructionsText());
                answer.put("level", item.question.getLevel() == null ? "" : item.question.getLevel().name());
                answer.put("answerKey", StringUtils.defaultString(item.handler.getModelAnswerKey()));
                answer.put("answer", item.answerText());
                answers.add(answer);
            }
            Map<String, Object> variables = new LinkedHashMap<>();
            variables.put("language", StringUtils.capitalize(profile.getLanguage().name().toLowerCase()));
            variables.put("level", level.name());
            variables.put("levelDescription", level.getDescription());
            variables.put("answerCount", answers.size());
            variables.put("answers", answers);
            variables.put("problems", problems);
            String template = languageService.getJudgeAnswersPrompt(profile);
            if (StringUtils.isBlank(template)) {
                throw new IllegalStateException("There is no prompt for judging the answers of " + profile.getLanguage());
            }
            String prompt = templateService.processTemplate(template, "judgeAnswersPrompt", new PromptData(variables));
            log.debug("Asking the model to judge {} answers (attempt {})", answers.size(), attempt + 1);
            current = inferenceServices.forAI(ai).infer(List.of(LLMChatMessage.of(LLMRole.USER, prompt)), null,
                    verdictsSchema(answers.size()), new InferenceResultCallback() {
                        @Override
                        public void onResult(String text, SchemaCheck check) {
                            step(() -> verdictsWritten(text, check));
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

        /**
         * Every question goes to the model: it judges the written answers and explains every question, with the
         * impressions of a grade test or the summary of an attempt the learner has graded with AI.
         */
        void sendGrade() throws Exception {
            List<Map<String, Object>> questions = new ArrayList<>();
            for (Item item : items) {
                questions.add(gradeQuestion(questions.size() + 1, item));
            }
            boolean review = mode == Mode.REVIEW;
            CEFR level = profile.getUserGrade() == null ? CEFR.A1 : profile.getUserGrade();
            Map<String, Object> variables = new LinkedHashMap<>();
            variables.put("language", StringUtils.capitalize(profile.getLanguage().name().toLowerCase()));
            variables.put("level", level.name());
            variables.put("levelDescription", level.getDescription());
            variables.put("questionCount", questions.size());
            variables.put("questions", questions);
            variables.put("problems", problems);
            String template = review ? languageService.getReviewAnswersPrompt(profile)
                    : languageService.getEvaluateGradeTestPrompt(profile);
            if (StringUtils.isBlank(template)) {
                throw new IllegalStateException("There is no prompt for " + (review ? "reviewing the answers" : "evaluating the grade test")
                        + " of " + profile.getLanguage());
            }
            String prompt = templateService.processTemplate(template, review ? "reviewAnswersPrompt" : "evaluateGradeTestPrompt",
                    new PromptData(variables));
            log.debug("Asking the model to {} {} questions (attempt {})", review ? "review the answers of" : "evaluate a grade test of",
                    questions.size(), attempt + 1);
            current = inferenceServices.forAI(ai).infer(List.of(LLMChatMessage.of(LLMRole.USER, prompt)), null,
                    gradeSchema(questions.size(), review ? SUMMARY : IMPRESSIONS), new InferenceResultCallback() {
                        @Override
                        public void onResult(String text, SchemaCheck check) {
                            step(() -> verdictsWritten(text, check));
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

        /**
         * The evaluation of a grade test: a server's verdict stands (a wrong word order the model finds right is
         * right), every question gets the explanation as its feedback, the result the impressions.
         */
        void gradeWritten(String text) throws Exception {
            JsonObject answer = JsonParser.parseString(StructuredOutputs.cleanJson(text)).getAsJsonObject();
            JsonArray questions = answer.getAsJsonArray(QUESTIONS);
            for (int i = 0; i < items.size(); i++) {
                JsonObject question = questions.get(i).getAsJsonObject();
                Item item = items.get(i);
                TestVerdict verdict = TestVerdict.valueOf(question.get("verdict").getAsString());
                if (item.verdict == null || (mayBeAccepted(item) && verdict != TestVerdict.WRONG)) {
                    item.verdict = verdict;
                    item.gradedBy = GradedBy.LLM;
                }
                item.feedback = StringUtils.trimToNull(question.get("explanation").getAsString());
            }
            impressions = StringUtils.trimToNull(answer.get(mode == Mode.REVIEW ? SUMMARY : IMPRESSIONS).getAsString());
            finish();
        }

        void verdictsWritten(String text, SchemaCheck check) throws Exception {
            if (token.isCancelled()) {
                cancelled();
                return;
            }
            if (!check.valid()) {
                log.warn("The verdicts of the model were rejected (attempt {} of {}): {}", attempt + 1, MAX_ATTEMPTS,
                        check.errors());
                if (++attempt >= MAX_ATTEMPTS) {
                    throw new IllegalStateException("The model did not judge the answers: "
                            + String.join("; ", check.errors()));
                }
                problems = check.errors();
                send();
                return;
            }
            if (mode != Mode.ANSWERS) {
                gradeWritten(text);
                return;
            }
            JsonArray verdicts = JsonParser.parseString(StructuredOutputs.cleanJson(text)).getAsJsonObject()
                    .getAsJsonArray(VERDICTS);
            for (int i = 0; i < forModel.size(); i++) {
                JsonObject verdict = verdicts.get(i).getAsJsonObject();
                Item item = forModel.get(i);
                item.verdict = TestVerdict.valueOf(verdict.get("verdict").getAsString());
                item.gradedBy = GradedBy.LLM;
                item.feedback = StringUtils.trimToNull(verdict.get("feedback").getAsString());
            }
            finish();
        }

        /** Saves the verdicts and the score, then tells the callback. */
        void finish() throws Exception {
            List<JudgedQuestion> judged = new ArrayList<>();
            int score = 0;
            int correct = 0;
            int partial = 0;
            for (Item item : items) {
                TestQuestionResult answer = item.answer;
                if (answer == null) {
                    answer = new TestQuestionResult();
                    answer.setTestResult(result);
                    answer.setQuestion(item.question);
                    answer.setLanguage(profile);
                }
                answer.setVerdict(item.verdict);
                answer.setGradedBy(item.gradedBy);
                answer.setFeedback(item.feedback);
                answer = answerService.save(answer);
                score += switch (item.verdict) {
                    case CORRECT -> 2;
                    case PARTIAL -> 1;
                    case WRONG -> 0;
                };
                if (item.verdict == TestVerdict.CORRECT) {
                    correct++;
                } else if (item.verdict == TestVerdict.PARTIAL) {
                    partial++;
                }
                judged.add(new JudgedQuestion(item.question, answer, item.verdict));
            }
            TestResult loaded = resultService.find(result.getId());
            loaded.setScore(score);
            loaded.setMaxScore(2 * items.size());
            loaded.setQuestionCount(items.size());
            loaded.setCorrectCount(correct);
            loaded.setPartialCount(partial);
            if (mode == Mode.GRADE_TEST) {
                loaded.setImpressions(impressions);
            } else if (mode == Mode.REVIEW) {
                loaded.setAiSummary(StringUtils.defaultString(impressions));
            } else {
                // judged again without the model: what it said before does not fit the verdicts any more
                loaded.setAiSummary(null);
            }
            TestResult saved = resultService.save(loaded);
            if (announce) {
                webhookEvents.testFinished(profile, test, saved);
            }
            callback.onJudged(judged);
        }

        void step(Step step) {
            try (InRequestScope _ = new InRequestScope(attributes)) {
                step.run();
            } catch (Throwable e) {
                fail(e);
            }
        }

        void fail(Throwable e) {
            log.warn("The answers could not be judged: {}", e.getMessage());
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
