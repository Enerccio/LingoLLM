package com.github.enerccio.lingollm.api;

import com.github.enerccio.lingollm.domain.collections.LessonKind;
import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.factories.TestQuestionFactory;
import com.github.enerccio.lingollm.domain.model.LessonItemOutcome;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionGroup;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionResult;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.LessonGenerationService;
import com.github.enerccio.lingollm.domain.service.LessonGenerationService.LessonCallback;
import com.github.enerccio.lingollm.domain.service.LessonGenerationService.NothingToLearnException;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgeCallback;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgedQuestion;
import com.github.enerccio.lingollm.domain.service.TestQuestionFactoryRegistry;
import com.github.enerccio.lingollm.domain.service.TestQuestionGroupService;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.ui.lang.languages.common.TestQuestionHandler;
import com.github.enerccio.lingollm.ui.lang.languages.common.impl.MultipleChoiceHandler;
import com.github.enerccio.lingollm.ui.lang.languages.common.impl.SingleChoiceHandler;
import com.github.enerccio.lingollm.ui.lang.languages.common.impl.WordOrderQuestionHandler;
import com.github.enerccio.lingollm.ui.lang.languages.common.impl.WritingQuestionHandler;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Furigana;
import com.github.enerccio.lingollm.ui.workspace.LanguageUIBase;
import com.github.enerccio.lingollm.ui.workspace.ModelChooser;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.loc.Localization;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.context.request.RequestAttributes;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Lessons tab over the HTTP API ({@link LessonsApiRoute}): the lessons of a profile, one lesson with its explanation
 * and exercises, writing a new lesson, the answers of the exercises and finishing them (judging, which reviews the
 * items of the lesson). Writing a lesson and judging written answers take the model a while, so they are <i>jobs</i>:
 * the call answers at once with the job, which the phone asks about until it is {@code done} or {@code failed}. Jobs
 * live in memory and are forgotten an hour after they end.
 * <p>
 * An exercise is a JSON object without its correct answers: {@code kind} {@code SINGLE} (answer: the index of the
 * choice), {@code MULTIPLE} (a JSON list of the indexes, ascending), {@code ORDER} (a JSON list of the indexes of the
 * segments in the order put together) or {@code WRITING} (the text); {@code UNSUPPORTED} for a kind the phone can't
 * show. Texts are {@code {"text": ..., "annotations": [{"type": "furigana", "start", "end", "value"}]}}, the positions
 * in UTF-16 code units.
 */
public class LessonsApi {

    private static final Logger log = LoggerFactory.getLogger(LessonsApi.class);

    private static final String TEST_DATA = "$testData";
    private static final String GROUP_DATA = "$groupData";
    private static final Duration KEEP_JOBS = Duration.ofHours(1);

    /** What a job does. */
    enum JobType {
        /** A lesson being written. */
        WRITE,
        /** The answers of a lesson being judged. */
        JUDGE,
        /** A topic planned with its first lesson, or its next lesson written ({@link TopicsApi}). */
        TOPIC,
        /** The report of a topic written. */
        REPORT,
        /** The answers of a translation graded ({@link TranslationsApi}). */
        GRADE
    }

    /** A lesson being written or exercises being judged. */
    static final class Job {
        final String id = UUID.randomUUID().toString();
        final Long user;
        final JobType type;
        volatile String state = "working";
        volatile int done;
        volatile int total;
        volatile String lesson;
        /** The topic or translation the job is about (TOPIC, REPORT, GRADE). */
        volatile String subject;
        volatile String error;
        volatile CancellationToken token;
        volatile Instant ended;

        Job(Long user, JobType type) {
            this.user = user;
            this.type = type;
        }

        synchronized void end(String state, String lesson, String error) {
            if (ended != null) {
                return;
            }
            this.state = state;
            this.lesson = lesson;
            this.error = error;
            ended = Instant.now();
        }

        JsonObject toJson() {
            JsonObject json = new JsonObject();
            json.addProperty("id", id);
            json.addProperty("type", type.name());
            json.addProperty("state", state);
            json.addProperty("done", done);
            json.addProperty("total", total);
            json.addProperty("lesson", lesson);
            json.addProperty("subject", subject);
            json.addProperty("error", error);
            return json;
        }
    }

    private final Map<String, Job> jobs = new ConcurrentHashMap<>();

    @Autowired
    private StudyApi studyApi;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private LessonGenerationService generationService;

    @Autowired
    private TestJudgingService judgingService;

    @Autowired
    private TestResultService resultService;

    @Autowired
    private TestQuestionResultService questionResultService;

    @Autowired
    private TestQuestionService questionService;

    @Autowired
    private TestQuestionGroupService groupService;

    @Autowired
    private TestQuestionFactoryRegistry questionFactories;

    @Autowired
    private AIService aiService;

    @Autowired
    private Localization loc;

    @Autowired
    private User currentUser;

    /** The lessons of the profile, newest first, with today's and the kind of the next one. */
    public JsonObject list(String profileUuid) throws Exception {
        Language profile = studyApi.profile(profileUuid);
        Lesson today = lessonService.findToday(profile);
        JsonArray lessons = new JsonArray();
        for (Lesson lesson : lessonService.findNewestFirst(profile)) {
            lessons.add(summary(lesson));
        }
        JsonObject json = new JsonObject();
        json.addProperty("today", today == null ? null : today.getUuid());
        json.addProperty("nextKind", lessonService.nextKind(profile).name());
        json.addProperty("mistakes", lessonService.findMistakes(profile, Integer.MAX_VALUE).size());
        json.add("lessons", lessons);
        return json;
    }

    /** One lesson: its explanation, items (with what the exercises did to them), exercises and the latest attempt. */
    public JsonObject get(String profileUuid, String lessonUuid) throws Exception {
        Language profile = studyApi.profile(profileUuid);
        return detail(lesson(profile, lessonUuid));
    }

    /**
     * Starts writing a lesson: {@code {"kind": "NEXT" | "MISTAKES" | "PRACTICE", "source": <lesson uuid>, "focus": ...,
     * "model": <AI uuid>}}, all optional ({@code NEXT}: today's lesson, else an extra one). Answers the job.
     */
    public JsonObject write(String profileUuid, byte[] body) throws Exception {
        Language profile = studyApi.profile(profileUuid);
        JsonObject json = body == null || body.length == 0 ? new JsonObject() : LanguageProfilesApi.parse(body);
        String kind = StringUtils.defaultIfBlank(LanguageProfilesApi.string(json.get("kind"), "kind"), "NEXT");
        String focus = StringUtils.trimToNull(LanguageProfilesApi.string(json.get("focus"), "focus"));
        String source = LanguageProfilesApi.string(json.get("source"), "source");
        AI ai = model(ModelTask.LESSONS, LanguageProfilesApi.string(json.get("model"), "model"));
        List<Word> defaultWords = defaultWords(profile);
        Job job = newJob(JobType.WRITE);
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        LessonCallback callback = new LessonCallback() {
            @Override
            public void onLesson(Lesson lesson) {
                job.end("done", lesson.getUuid(), null);
            }

            @Override
            public void onError(Throwable error) {
                try (InRequestScope _ = new InRequestScope(attributes)) {
                    job.end("failed", null, InferenceErrors.messageOf(loc, error));
                }
            }

            @Override
            public void onCancel() {
                job.end("cancelled", null, null);
            }

            @Override
            public void onProgress(int done, int total) {
                job.done = done;
                job.total = total;
            }
        };
        try {
            job.token = switch (kind) {
                case "NEXT" -> generationService.createLesson(profile, ai, lessonService.nextKind(profile), focus,
                        defaultWords, callback);
                case "MISTAKES" -> generationService.createMistakesLesson(profile, ai, defaultWords, callback);
                case "PRACTICE" -> generationService.createPractice(lesson(profile, source), ai, defaultWords, callback);
                default -> throw new IllegalArgumentException("No such kind: " + kind);
            };
        } catch (NothingToLearnException e) {
            jobs.remove(job.id);
            throw new ApiException(409, "MISTAKES".equals(kind) ? "There are no mistakes to practise"
                    : "There is nothing to learn or review");
        } catch (Exception e) {
            jobs.remove(job.id);
            throw e;
        }
        return job.toJson();
    }

    /**
     * Records answers of the exercises: {@code {"answers": [{"question": <uuid>, "answer": ..., "dontKnow": false}]}},
     * in the attempt that is not finished (a new one when the last is finished: the learner tries again). Answers the
     * lesson.
     */
    public JsonObject answer(String profileUuid, String lessonUuid, byte[] body) throws Exception {
        Language profile = studyApi.profile(profileUuid);
        Lesson lesson = lesson(profile, lessonUuid);
        Test test = lessonService.findTest(lesson);
        if (test == null) {
            throw new ApiException(409, "The lesson has no exercises");
        }
        JsonObject json = LanguageProfilesApi.parse(body);
        JsonElement answers = json.get("answers");
        if (answers == null || !answers.isJsonArray()) {
            throw new IllegalArgumentException("answers must be a list");
        }
        Map<String, TestQuestion> questions = new HashMap<>();
        for (TestQuestion question : questionService.findByTest(test)) {
            questions.put(question.getUuid(), question);
        }
        record Answer(TestQuestion question, String answer, boolean dontKnow) {
        }
        List<Answer> parsed = new ArrayList<>();
        for (JsonElement element : answers.getAsJsonArray()) {
            if (!element.isJsonObject()) {
                throw new IllegalArgumentException("An answer must be an object");
            }
            JsonObject answer = element.getAsJsonObject();
            TestQuestion question = questions.get(LanguageProfilesApi.string(answer.get("question"), "question"));
            if (question == null) {
                throw new IllegalArgumentException("No such question in the lesson");
            }
            boolean dontKnow = Boolean.TRUE.equals(LanguageProfilesApi.bool(answer.get("dontKnow"), "dontKnow"));
            parsed.add(new Answer(question, LanguageProfilesApi.string(answer.get("answer"), "answer"), dontKnow));
        }
        TestResult result = attempt(test, true);
        for (Answer answer : parsed) {
            questionResultService.record(result, answer.question(), answer.dontKnow() ? null : answer.answer(),
                    answer.dontKnow());
        }
        return detail(lessonService.find(lesson.getId()));
    }

    /**
     * Finishes the attempt and has it judged; the lesson is finished with it (its items reviewed) unless it was before.
     * {@code {"model": <AI uuid>}} is optional. Answers the job: {@code done} at once when no answer needed the model.
     */
    public JsonObject finish(String profileUuid, String lessonUuid, byte[] body) throws Exception {
        Language profile = studyApi.profile(profileUuid);
        Lesson lesson = lesson(profile, lessonUuid);
        Test test = lessonService.findTest(lesson);
        if (test == null) {
            throw new ApiException(409, "The lesson has no exercises");
        }
        TestResult result = attempt(test, false);
        if (result == null || result.isFinished() && result.getScore() != null) {
            throw new ApiException(409, "There is no attempt to finish");
        }
        JsonObject json = body == null || body.length == 0 ? new JsonObject() : LanguageProfilesApi.parse(body);
        AI ai = judgingService.needsModel(result)
                ? model(ModelTask.GRADING, LanguageProfilesApi.string(json.get("model"), "model")) : null;
        result.setFinished(true);
        result = resultService.save(result);
        List<Word> defaultWords = defaultWords(profile);
        Job job = newJob(JobType.JUDGE);
        job.lesson = lesson.getUuid();
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        Long lessonId = lesson.getId();
        JudgeCallback callback = new JudgeCallback() {
            @Override
            public void onJudged(List<JudgedQuestion> judged) {
                try (InRequestScope _ = new InRequestScope(attributes)) {
                    Lesson loaded = lessonService.find(lessonId);
                    if (loaded != null && !loaded.isFinished()) {
                        lessonService.complete(loaded, judged, defaultWords);
                    }
                    job.end("done", lessonUuid, null);
                } catch (Exception e) {
                    log.warn("The lesson {} could not be completed", lessonUuid, e);
                    job.end("failed", lessonUuid, e.getMessage());
                }
            }

            @Override
            public void onError(Throwable error) {
                try (InRequestScope _ = new InRequestScope(attributes)) {
                    job.end("failed", lessonUuid, InferenceErrors.messageOf(loc, error));
                }
            }

            @Override
            public void onCancel() {
                job.end("cancelled", lessonUuid, null);
            }
        };
        job.token = judgingService.judge(profile, result, ai, callback);
        return job.toJson();
    }

    /**
     * Records one answer and says at once what the server can judge of it: {@code {"question": <uuid>, "answer": ...,
     * "dontKnow": false}} into the open attempt. Answers {@code question}, {@code verdict} (CORRECT, PARTIAL, WRONG;
     * null for an answer the model judges when the exercises are finished), {@code correct} (the correct answer as
     * text), {@code yours} and {@code otherOrders} (a wrong word order may still be right: the model decides). The
     * guided view of a topic checks each answer this way.
     */
    public JsonObject check(String profileUuid, String lessonUuid, byte[] body) throws Exception {
        Language profile = studyApi.profile(profileUuid);
        Lesson lesson = lesson(profile, lessonUuid);
        Test test = lessonService.findTest(lesson);
        if (test == null) {
            throw new ApiException(409, "The lesson has no exercises");
        }
        JsonObject json = LanguageProfilesApi.parse(body);
        String uuid = LanguageProfilesApi.string(json.get("question"), "question");
        TestQuestion question = questionService.findByTest(test).stream()
                .filter(each -> Objects.equals(each.getUuid(), uuid)).findFirst().orElse(null);
        if (question == null) {
            throw new IllegalArgumentException("No such question in the lesson");
        }
        boolean dontKnow = Boolean.TRUE.equals(LanguageProfilesApi.bool(json.get("dontKnow"), "dontKnow"));
        String answer = dontKnow ? null : LanguageProfilesApi.string(json.get("answer"), "answer");
        if (!dontKnow && StringUtils.isBlank(answer)) {
            throw new IllegalArgumentException("answer is required unless dontKnow");
        }
        questionResultService.record(attempt(test, true), question, answer, dontKnow);
        TestQuestionHandler<?> handler = handler(test, question);
        TestVerdict verdict = dontKnow || handler == null ? TestVerdict.WRONG : handler.judge(answer);
        JsonObject reply = new JsonObject();
        reply.addProperty("question", question.getUuid());
        reply.addProperty("verdict", verdict == null ? null : verdict.name());
        reply.addProperty("correct", handler == null ? null : handler.getCorrectAnswerText());
        reply.addProperty("yours", handler == null || answer == null ? null : handler.describeAnswer(answer));
        reply.addProperty("otherOrders", verdict == TestVerdict.WRONG && !dontKnow && handler != null
                && handler.hasOtherCorrectAnswers());
        return reply;
    }

    /** The job of the user, a 404 for an unknown or another user's. */
    public JsonObject job(String profileUuid, String jobId) throws Exception {
        studyApi.profile(profileUuid);
        return findJob(jobId).toJson();
    }

    /** Stops the job (its result, if any comes, is still kept by the service that did the work). */
    public JsonObject cancel(String profileUuid, String jobId) throws Exception {
        studyApi.profile(profileUuid);
        Job job = findJob(jobId);
        CancellationToken token = job.token;
        if (token != null && job.ended == null) {
            token.cancel();
        }
        job.end("cancelled", job.lesson, null);
        return job.toJson();
    }

    Job newJob(JobType type) {
        Instant old = Instant.now().minus(KEEP_JOBS);
        jobs.values().removeIf(job -> job.ended != null && job.ended.isBefore(old));
        Job job = new Job(currentUser.getId(), type);
        jobs.put(job.id, job);
        return job;
    }

    Job findJob(String id) {
        Job job = id == null ? null : jobs.get(id);
        if (job == null || !Objects.equals(job.user, currentUser.getId())) {
            throw new ApiException(404, "No such job");
        }
        return job;
    }

    /** The model of the request (one the user can use), else the one the settings name, else the only one. */
    AI model(ModelTask task, String uuid) throws Exception {
        if (uuid != null) {
            AI chosen = aiService.findAllForUser().stream().filter(ai -> uuid.equals(ai.getUuid())).findFirst()
                    .orElse(null);
            if (chosen == null) {
                throw new IllegalArgumentException("No such model: " + uuid);
            }
            return chosen;
        }
        AI ai = new ModelChooser().choose(task);
        if (ai == null) {
            throw new ApiException(409, aiService.findAllForUser().isEmpty() ? "The user has no model"
                    : "No model is set for " + task.getKey() + ": set one in the profile or send model");
        }
        return ai;
    }

    static List<Word> defaultWords(Language profile) {
        return LanguageUIBase.defaultWordsOf(profile);
    }

    Lesson lesson(Language profile, String uuid) throws Exception {
        Lesson lesson = StringUtils.isBlank(uuid) ? null : lessonService.findForUser(uuid);
        if (lesson == null || lesson.isDeleted() || lesson.getLanguage() == null
                || !Objects.equals(lesson.getLanguage().getId(), profile.getId())) {
            throw new ApiException(404, "No such lesson");
        }
        return lesson;
    }

    /** The latest attempt; with {@code open} one that is not finished (a new one when there is none). */
    private TestResult attempt(Test test, boolean open) throws Exception {
        List<TestResult> results = resultService.findByTest(test);
        TestResult latest = results.isEmpty() ? null : results.getLast();
        if (open && (latest == null || latest.isFinished())) {
            return resultService.start(test);
        }
        return latest;
    }

    /** The score of the newest judged attempt of the lesson's exercises, null when none is judged. */
    TestResult judgedAttempt(Lesson lesson) throws Exception {
        Test test = lessonService.findTest(lesson);
        if (test == null) {
            return null;
        }
        List<TestResult> results = resultService.findByTest(test);
        for (int i = results.size() - 1; i >= 0; i--) {
            if (results.get(i).isFinished() && results.get(i).getScore() != null) {
                return results.get(i);
            }
        }
        return null;
    }

    private JsonObject summary(Lesson lesson) {
        JsonObject json = new JsonObject();
        json.addProperty("uuid", lesson.getUuid());
        json.addProperty("title", lesson.getTitle());
        json.addProperty("kind", lesson.getKind().name());
        json.addProperty("kindLabel", loc.getValue(lesson.getKind().getLabel()));
        json.addProperty("day", lesson.getDay() == null ? null : lesson.getDay().toString());
        json.addProperty("finished", lesson.isFinished());
        json.addProperty("items", lesson.getItems().size());
        json.addProperty("created", LanguageProfilesApi.instant(lesson.getCreation()));
        return json;
    }

    private JsonObject detail(Lesson lesson) throws Exception {
        JsonObject json = summary(lesson);
        json.addProperty("explanation", lesson.getExplanation());
        List<LessonItemRef> items = lesson.getItems();
        List<LessonItemOutcome> outcomes = lesson.getOutcomes();
        JsonArray itemArray = new JsonArray();
        for (int i = 0; i < items.size(); i++) {
            LessonItemRef ref = items.get(i);
            JsonObject item = new JsonObject();
            item.addProperty("type", ref.type().name());
            item.addProperty("role", ref.role().name());
            item.addProperty("script", ref.script() == null ? null : ref.script().name());
            item.addProperty("name", ref.name());
            item.addProperty("reading", StringUtils.trimToNull(ref.reading()));
            item.addProperty("meaning", StringUtils.trimToNull(ref.meaning()));
            item.addProperty("direction", ref.direction().name());
            LessonItemOutcome outcome = i < outcomes.size() ? outcomes.get(i) : null;
            if (outcome != null) {
                JsonObject result = new JsonObject();
                result.addProperty("correct", outcome.correct());
                result.addProperty("before", outcome.before() == null ? null : outcome.before().name());
                result.addProperty("after", outcome.after() == null ? null : outcome.after().name());
                item.add("outcome", result);
            }
            itemArray.add(item);
        }
        json.add("itemList", itemArray);

        Test test = lessonService.findTest(lesson);
        if (test == null) {
            return json;
        }
        TestResult result = attempt(test, false);
        boolean judged = result != null && result.isFinished() && result.getScore() != null;
        Map<Long, TestQuestionResult> answers = new HashMap<>();
        if (result != null) {
            for (TestQuestionResult answer : questionResultService.findByTestResult(result)) {
                answers.put(answer.getQuestion().getId(), answer);
            }
        }
        List<TestQuestionGroup> groups = groupService.findByTest(test);
        Map<Long, Integer> groupIndexes = new HashMap<>();
        JsonArray groupArray = new JsonArray();
        for (TestQuestionGroup group : groups) {
            groupIndexes.put(group.getId(), groupArray.size());
            JsonObject data = data(group.getAttributes().get(GROUP_DATA));
            JsonObject groupJson = new JsonObject();
            groupJson.add("instructions", text(data.get("instructions"), null));
            groupJson.add("text", text(data.get("text"), null));
            groupArray.add(groupJson);
        }
        JsonArray questions = new JsonArray();
        for (TestQuestion question : questionService.findByTest(test)) {
            TestQuestionHandler<?> handler = handler(test, question);
            JsonObject data = data(question.getAttributes().get(TEST_DATA));
            JsonObject q = new JsonObject();
            q.addProperty("uuid", question.getUuid());
            q.addProperty("group", question.getQuestionGroup() == null ? null
                    : groupIndexes.get(question.getQuestionGroup().getId()));
            q.addProperty("kind", kind(handler));
            q.add("instructions", text(data.get("instructions"), null));
            String target = string(data.get("targetKanji"));
            JsonElement passage = data.has("sentence") ? data.get("sentence") : data.get("text");
            q.add("passage", text(passage, target));
            q.addProperty("target", StringUtils.trimToNull(target));
            q.add("choices", indexed(data.get("choices"), false));
            q.add("segments", indexed(data.get("segments"), true));
            TestQuestionResult answer = answers.get(question.getId());
            q.addProperty("answer", answer == null ? null : answer.getAnswer());
            q.addProperty("dontKnow", answer != null && answer.isDontKnow());
            if (judged && answer != null && handler != null) {
                JsonObject verdict = new JsonObject();
                TestVerdict value = answer.getVerdict();
                verdict.addProperty("verdict", value == null ? null : value.name());
                verdict.addProperty("feedback", StringUtils.trimToNull(answer.getFeedback()));
                verdict.addProperty("correct", handler.getCorrectAnswerText());
                verdict.addProperty("yours", handler.describeAnswer(answer.getAnswer()));
                verdict.addProperty("gradedBy", answer.getGradedBy() == null ? null : answer.getGradedBy().name());
                q.add("result", verdict);
            }
            questions.add(q);
        }
        JsonObject exercises = new JsonObject();
        exercises.add("groups", groupArray);
        exercises.add("questions", questions);
        json.add("exercises", exercises);
        if (result != null) {
            JsonObject attempt = new JsonObject();
            attempt.addProperty("finished", result.isFinished());
            attempt.addProperty("judged", judged);
            attempt.addProperty("score", result.getScore());
            attempt.addProperty("maxScore", result.getMaxScore());
            attempt.addProperty("correct", result.getCorrectCount());
            attempt.addProperty("partial", result.getPartialCount());
            attempt.addProperty("summary", StringUtils.trimToNull(result.getAiSummary()));
            json.add("attempt", attempt);
        }
        return json;
    }

    private TestQuestionHandler<?> handler(Test test, TestQuestion question) {
        TestQuestionFactory factory = questionFactories.getFactory(question);
        return factory == null ? null : factory.createHandler(test, question);
    }

    private static String kind(TestQuestionHandler<?> handler) {
        return switch (handler) {
            case SingleChoiceHandler<?> _ -> "SINGLE";
            case MultipleChoiceHandler<?> _ -> "MULTIPLE";
            case WordOrderQuestionHandler _ -> "ORDER";
            case WritingQuestionHandler _ -> "WRITING";
            case null, default -> "UNSUPPORTED";
        };
    }

    private static JsonObject data(JsonElement element) {
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : new JsonObject();
    }

    private static String string(JsonElement element) {
        return element == null || !element.isJsonPrimitive() ? null : element.getAsString();
    }

    /** The texts of a list with their index in the stored order; segments shuffled, as the screen offers them. */
    private static JsonArray indexed(JsonElement element, boolean shuffle) {
        JsonArray array = new JsonArray();
        if (element == null || !element.isJsonArray()) {
            return array;
        }
        List<JsonObject> items = new ArrayList<>();
        int index = 0;
        for (JsonElement value : element.getAsJsonArray()) {
            JsonObject item = new JsonObject();
            item.addProperty("index", index++);
            item.add("text", text(value, null));
            items.add(item);
        }
        if (shuffle && items.size() > 1) {
            List<JsonObject> stored = List.copyOf(items);
            for (int attempt = 0; attempt < 10 && items.equals(stored); attempt++) {
                Collections.shuffle(items);
            }
        } else if (!shuffle && items.size() > 1) {
            // the model writes the correct choice first
            Collections.shuffle(items);
        }
        items.forEach(array::add);
        return array;
    }

    /**
     * A {@code LanguageString} as the phone gets it; the furigana over {@code hiddenKanji} left out (the learner is
     * asked its reading).
     */
    private static JsonElement text(JsonElement element, String hiddenKanji) {
        if (element == null || !element.isJsonObject()) {
            return null;
        }
        JsonObject value = element.getAsJsonObject();
        String raw = string(value.get("rawString"));
        if (raw == null) {
            return null;
        }
        String core = StringUtils.isBlank(hiddenKanji) ? "" : Furigana.kanjiCore(hiddenKanji);
        JsonArray annotations = new JsonArray();
        JsonElement metadata = value.get("metadata");
        if (metadata != null && metadata.isJsonArray()) {
            for (JsonElement entry : metadata.getAsJsonArray()) {
                if (!entry.isJsonObject()) {
                    continue;
                }
                JsonObject m = entry.getAsJsonObject();
                int start = m.has("start") ? m.get("start").getAsInt() : -1;
                int end = m.has("end") ? m.get("end").getAsInt() : -1;
                if (start < 0 || end > raw.length() || start >= end) {
                    continue;
                }
                String type = string(m.get("type"));
                if (Furigana.TYPE.equals(type) && !core.isEmpty() && raw.substring(start, end).contains(core)) {
                    continue;
                }
                JsonObject annotation = new JsonObject();
                annotation.addProperty("type", type);
                annotation.addProperty("start", start);
                annotation.addProperty("end", end);
                annotation.addProperty("value", string(m.get("value")));
                annotations.add(annotation);
            }
        }
        JsonObject json = new JsonObject();
        json.addProperty("text", raw);
        json.add("annotations", annotations);
        return json;
    }
}
