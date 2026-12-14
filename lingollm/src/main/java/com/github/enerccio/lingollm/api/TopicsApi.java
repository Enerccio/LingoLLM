package com.github.enerccio.lingollm.api;

import com.github.enerccio.lingollm.api.LessonsApi.Job;
import com.github.enerccio.lingollm.api.LessonsApi.JobType;
import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.model.LessonSection;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.ComplexTopicService;
import com.github.enerccio.lingollm.domain.service.StudyService;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService.TopicCallback;
import com.github.enerccio.lingollm.domain.service.TopicReportService;
import com.github.enerccio.lingollm.domain.service.dto.SrsReview;
import com.github.enerccio.lingollm.domain.service.dto.TopicStep;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.KanaInput;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.RomajiKana;
import com.github.enerccio.llm.commons.api.ApiException;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.loc.Localization;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.context.request.RequestAttributes;

import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The Topics tab over the HTTP API ({@link TopicsApiRoute}), as the guided view of the phone goes through a topic: the
 * topics of a profile, one topic with its plan, steps and the sections of its written lessons, moving on to the next
 * step, the cards to review after a lesson, writing the next lesson and the report, planning a new topic. The
 * exercises of a step are those of the lesson ({@link LessonsApi}: {@code check} records an answer and says its
 * verdict, {@code finish} judges the lesson), the translation of a step is a {@link TranslationsApi} translation and the
 * review is graded like the Study tab's cards ({@link StudyApi#answer}). Writing takes the model a while: those calls
 * answer the job of {@link LessonsApi}.
 */
public class TopicsApi {

    @Autowired
    private StudyApi studyApi;

    @Autowired
    private LessonsApi lessonsApi;

    @Autowired
    private ComplexTopicService topicService;

    @Autowired
    private TopicGenerationService generationService;

    @Autowired
    private TopicReportService reportService;

    @Autowired
    private StudyService studyService;

    @Autowired
    private LessonService lessonService;

    @Autowired
    private TestQuestionService questionService;

    @Autowired
    private Localization loc;

    @Autowired
    private LanguageService languageService;

    /** The topics of the profile, unfinished first, then the newest. */
    public JsonObject list(String profileUuid) throws Exception {
        Language profile = studyApi.profile(profileUuid);
        JsonArray topics = new JsonArray();
        for (ComplexTopic topic : topicService.findNewestFirst(profile)) {
            topics.add(summary(topic, topicService.findLessons(topic)));
        }
        JsonObject json = new JsonObject();
        json.addProperty("maxLessons", ComplexTopicService.MAX_LESSONS);
        json.add("topics", topics);
        return json;
    }

    /** One topic with its plan, its steps and where the learner is. */
    public JsonObject get(String profileUuid, String topicUuid) throws Exception {
        Language profile = studyApi.profile(profileUuid);
        return detail(topic(profile, topicUuid));
    }

    /**
     * Moves the learner on: {@code {"step": n}}, the step after the current one. A step already reached changes nothing
     * (a reply lost and the call sent again); a step further on is a 400. Answers the topic.
     */
    public JsonObject advance(String profileUuid, String topicUuid, byte[] body) throws Exception {
        Language profile = studyApi.profile(profileUuid);
        ComplexTopic topic = topic(profile, topicUuid);
        JsonObject json = LanguageProfilesApi.parse(body);
        JsonElement value = json.get("step");
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("step must be a number");
        }
        int step = value.getAsInt();
        List<TopicStep> steps = ComplexTopicService.steps(topic, topicService.findLessons(topic));
        if (step > topic.getStep() + 1 || step >= steps.size()) {
            throw new IllegalArgumentException("Not the next step: " + step);
        }
        if (step > topic.getStep()) {
            topic = topicService.advance(topic, step);
        }
        return detail(topic);
    }

    /**
     * The due cards to review after a lesson of the topic ({@code ?lesson=} its index in the plan; the lesson of the
     * current step when not given), as a session of {@link StudyApi#session}: the cards are graded with the Study tab's
     * answers call.
     */
    public JsonObject review(String profileUuid, String topicUuid, String lessonIndex) throws Exception {
        Language profile = studyApi.profile(profileUuid);
        ComplexTopic topic = topic(profile, topicUuid);
        List<Lesson> lessons = topicService.findLessons(topic);
        int index;
        if (StringUtils.isBlank(lessonIndex)) {
            List<TopicStep> steps = ComplexTopicService.steps(topic, lessons);
            index = steps.get(Math.min(topic.getStep(), steps.size() - 1)).lesson();
        } else {
            try {
                index = Integer.parseInt(lessonIndex.trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("lesson must be a number");
            }
        }
        Lesson lesson = index >= 0 && index < lessons.size() ? lessons.get(index) : null;
        if (lesson == null) {
            throw new ApiException(404, "No such lesson in the topic");
        }
        Date now = studyService.now();
        List<SrsReview> cards = topicService.reviewCards(lesson, now);
        boolean onHiragana = profile.isOnyomiInHiragana();
        JsonArray array = new JsonArray();
        for (SrsReview card : cards) {
            array.add(studyApi.card(card, onHiragana));
        }
        JsonObject json = new JsonObject();
        json.add("deck", null);
        json.add("set", null);
        json.addProperty("name", topic.getTitle());
        json.addProperty("repeatFailed", studyService.isRepeatFailedByDefault(profile));
        json.addProperty("kanaInput", KanaInput.isOn(profile));
        if (KanaInput.isOn(profile)) {
            json.add("kanaTable", RomajiKana.tableJson());
        }
        json.addProperty("created", LanguageProfilesApi.instant(now));
        json.add("cards", array);
        return json;
    }

    /**
     * Plans a topic: {@code {"focus": ..., "lessons": 1..MAX_LESSONS (3), "model": <AI uuid>}}; the model plans it (a
     * long topic in batches: the job's {@code done} and {@code total} count the lessons planned) and writes the first
     * lesson (then they count its exercises). Answers the job, whose {@code subject} is the topic once it is planned.
     */
    public JsonObject create(String profileUuid, byte[] body) throws Exception {
        Language profile = studyApi.profile(profileUuid);
        JsonObject json = LanguageProfilesApi.parse(body);
        String focus = StringUtils.trimToNull(LanguageProfilesApi.string(json.get("focus"), "focus"));
        if (focus == null) {
            throw new IllegalArgumentException("focus is required");
        }
        int lessons = 3;
        JsonElement count = json.get("lessons");
        if (count != null && !count.isJsonNull()) {
            if (!count.isJsonPrimitive() || !count.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException("lessons must be a number");
            }
            lessons = count.getAsInt();
        }
        if (lessons < 1 || lessons > ComplexTopicService.MAX_LESSONS) {
            throw new IllegalArgumentException("lessons must be 1 to " + ComplexTopicService.MAX_LESSONS);
        }
        AI ai = lessonsApi.model(ModelTask.LESSONS, LanguageProfilesApi.string(json.get("model"), "model"));
        Job job = lessonsApi.newJob(JobType.TOPIC);
        job.token = generationService.create(profile, ai, focus, lessons, LessonsApi.defaultWords(profile),
                callback(job));
        return job.toJson();
    }

    /** Writes the next lesson of the topic now (instead of overnight): {@code {"model": <AI uuid>}} optional. */
    public JsonObject write(String profileUuid, String topicUuid, byte[] body) throws Exception {
        Language profile = studyApi.profile(profileUuid);
        ComplexTopic topic = topic(profile, topicUuid);
        if (!TopicGenerationService.needsLesson(topic, topicService.findLessons(topic))) {
            throw new ApiException(409, "The topic needs no lesson now");
        }
        JsonObject json = body == null || body.length == 0 ? new JsonObject() : LanguageProfilesApi.parse(body);
        AI ai = lessonsApi.model(ModelTask.LESSONS, LanguageProfilesApi.string(json.get("model"), "model"));
        Job job = lessonsApi.newJob(JobType.TOPIC);
        job.subject = topic.getUuid();
        job.token = generationService.writeNext(topic, ai, LessonsApi.defaultWords(profile), callback(job));
        return job.toJson();
    }

    /** Writes the report of a finished topic (again): {@code {"model": <AI uuid>}} optional. */
    public JsonObject report(String profileUuid, String topicUuid, byte[] body) throws Exception {
        Language profile = studyApi.profile(profileUuid);
        ComplexTopic topic = topic(profile, topicUuid);
        if (!topic.isFinished()) {
            throw new ApiException(409, "The topic is not finished");
        }
        JsonObject json = body == null || body.length == 0 ? new JsonObject() : LanguageProfilesApi.parse(body);
        AI ai = lessonsApi.model(ModelTask.GRADING, LanguageProfilesApi.string(json.get("model"), "model"));
        Job job = lessonsApi.newJob(JobType.REPORT);
        job.subject = topic.getUuid();
        job.token = reportService.report(topic, ai, callback(job));
        return job.toJson();
    }

    private TopicCallback callback(Job job) {
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        return new TopicCallback() {
            @Override
            public void onPlanProgress(int planned, int total) {
                job.done = planned;
                job.total = total;
            }

            @Override
            public void onPlanned(ComplexTopic topic) {
                job.subject = topic.getUuid();
            }

            @Override
            public void onTopic(ComplexTopic topic) {
                job.end("done", null, null);
                job.subject = topic.getUuid();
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
    }

    private ComplexTopic topic(Language profile, String uuid) throws Exception {
        ComplexTopic topic = StringUtils.isBlank(uuid) ? null : topicService.findForUser(uuid);
        if (topic == null || topic.isDeleted() || topic.getLanguage() == null
                || !Objects.equals(topic.getLanguage().getId(), profile.getId())) {
            throw new ApiException(404, "No such topic");
        }
        return topic;
    }

    private JsonObject summary(ComplexTopic topic, List<Lesson> lessons) {
        List<TopicStep> steps = ComplexTopicService.steps(topic, lessons);
        int current = Math.min(topic.getStep(), steps.size() - 1);
        TopicStep step = steps.get(current);
        JsonObject json = new JsonObject();
        json.addProperty("uuid", topic.getUuid());
        json.addProperty("title", topic.getTitle());
        json.addProperty("focus", topic.getFocus());
        json.addProperty("lessons", topic.getParts().size());
        json.addProperty("lesson", Math.min(step.lesson(), topic.getParts().size()));
        json.addProperty("finished", topic.isFinished());
        json.addProperty("status", topic.isFinished() || step.kind() == TopicStep.Kind.DONE ? "FINISHED"
                : step.kind() == TopicStep.Kind.WAITING
                ? StringUtils.isNotBlank(topic.getError()) ? "FAILED" : "WAITING" : "LESSON");
        json.addProperty("progress", ComplexTopicService.progress(steps, topic.getParts().size(), current));
        json.addProperty("created", LanguageProfilesApi.instant(topic.getCreation()));
        return json;
    }

    private JsonObject detail(ComplexTopic topic) throws Exception {
        List<Lesson> lessons = topicService.findLessons(topic);
        List<TopicStep> steps = ComplexTopicService.steps(topic, lessons);
        int parts = topic.getParts().size();
        JsonObject json = summary(topic, lessons);
        json.addProperty("step", Math.min(topic.getStep(), steps.size() - 1));
        json.addProperty("error", StringUtils.trimToNull(topic.getError()));
        json.addProperty("overnight", topic.getLanguage() == null
                || !Boolean.FALSE.equals(languageOf(topic).getTopicsOvernight()));

        JsonArray stepArray = new JsonArray();
        for (int i = 0; i < steps.size(); i++) {
            TopicStep step = steps.get(i);
            JsonObject value = new JsonObject();
            value.addProperty("kind", step.kind().name());
            value.addProperty("lesson", step.lesson());
            value.addProperty("section", step.section());
            value.addProperty("finishesLesson", ComplexTopicService.finishesLesson(steps, i));
            value.addProperty("progress", ComplexTopicService.progress(steps, parts, i));
            stepArray.add(value);
        }
        json.add("steps", stepArray);

        JsonArray partArray = new JsonArray();
        for (int index = 0; index < parts; index++) {
            ComplexTopic.Part part = topic.getParts().get(index);
            Lesson lesson = index < lessons.size() ? lessons.get(index) : null;
            JsonObject value = new JsonObject();
            value.addProperty("title", part.title());
            value.addProperty("goal", part.goal());
            if (lesson != null) {
                value.addProperty("lesson", lesson.getUuid());
                value.addProperty("lessonTitle", lesson.getTitle());
                value.addProperty("finished", lesson.isFinished());
                TestResult judged = lessonsApi.judgedAttempt(lesson);
                value.addProperty("score", judged == null ? null : judged.getScore());
                value.addProperty("maxScore", judged == null ? null : judged.getMaxScore());
                value.addProperty("reviews", lesson.getTopicReviews());
                value.addProperty("translation", lesson.getTopicTranslation());
                Map<Integer, String> questions = questionUuids(lesson);
                JsonArray sections = new JsonArray();
                List<LessonSection> lessonSections = ComplexTopicService.sectionsOf(lesson);
                for (int s = 0; s < lessonSections.size(); s++) {
                    LessonSection section = lessonSections.get(s);
                    JsonObject sectionJson = new JsonObject();
                    sectionJson.addProperty("title", section.title());
                    sectionJson.addProperty("text", section.text());
                    JsonArray uuids = new JsonArray();
                    for (int ordinal : ComplexTopicService.questionsOf(lesson, s)) {
                        String uuid = questions.get(ordinal);
                        if (uuid != null) {
                            uuids.add(uuid);
                        }
                    }
                    sectionJson.add("questions", uuids);
                    sections.add(sectionJson);
                }
                value.add("sections", sections);
            }
            partArray.add(value);
        }
        json.add("parts", partArray);

        ComplexTopic.Report report = topic.getReport();
        if (report != null) {
            JsonObject value = new JsonObject();
            value.addProperty("summary", report.summary());
            value.add("strengths", strings(report.strengths()));
            value.add("weaknesses", strings(report.weaknesses()));
            value.add("repeat", strings(report.repeat()));
            value.addProperty("nextTopic", report.nextTopic());
            json.add("report", value);
        }
        return json;
    }

    /** The profile of the topic as stored (the topic holds a reference). */
    private Language languageOf(ComplexTopic topic) throws Exception {
        Language language = languageService.find(topic.getLanguage().getId());
        return language == null ? topic.getLanguage() : language;
    }

    /** The uuids of the lesson's questions by their ordinal. */
    private Map<Integer, String> questionUuids(Lesson lesson) throws Exception {
        Map<Integer, String> uuids = new HashMap<>();
        Test test = lessonService.findTest(lesson);
        if (test != null) {
            for (TestQuestion question : questionService.findByTest(test)) {
                uuids.put(question.getOrdinal(), question.getUuid());
            }
        }
        return uuids;
    }

    private static JsonArray strings(List<String> values) {
        JsonArray array = new JsonArray();
        values.forEach(array::add);
        return array;
    }
}
