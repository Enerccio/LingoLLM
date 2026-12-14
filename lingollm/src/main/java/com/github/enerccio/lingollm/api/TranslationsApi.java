package com.github.enerccio.lingollm.api;

import com.github.enerccio.lingollm.api.LessonsApi.Job;
import com.github.enerccio.lingollm.api.LessonsApi.JobType;
import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.model.TranslationSentence;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.service.TranslationExerciseService;
import com.github.enerccio.lingollm.domain.service.TranslationExerciseService.TranslationCallback;
import com.github.enerccio.lingollm.domain.service.TranslationService;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A translation exercise of the Translations tab over the HTTP API ({@link TranslationsApiRoute}): the sentences to
 * translate, the learner's translations and grading them by the model (a job of {@link LessonsApi}). The phone uses it
 * for the translation step of a topic. Until it is graded a sentence has no sample translation.
 */
public class TranslationsApi {

    @Autowired
    private StudyApi studyApi;

    @Autowired
    private LessonsApi lessonsApi;

    @Autowired
    private TranslationService translationService;

    @Autowired
    private TranslationExerciseService exerciseService;

    @Autowired
    private Localization loc;

    /** One translation exercise of the profile. */
    public JsonObject get(String profileUuid, String translationUuid) throws Exception {
        Language profile = studyApi.profile(profileUuid);
        return detail(translation(profile, translationUuid));
    }

    /**
     * Keeps the translations: {@code {"answers": ["...", null, ...]}} in the order of the sentences (a missing or blank
     * one is not answered). A graded exercise is not changed any more (409). Answers the exercise.
     */
    public JsonObject answer(String profileUuid, String translationUuid, byte[] body) throws Exception {
        Language profile = studyApi.profile(profileUuid);
        Translation translation = translation(profile, translationUuid);
        refuseGraded(translation);
        JsonObject json = LanguageProfilesApi.parse(body);
        JsonElement answers = json.get("answers");
        if (answers == null || !answers.isJsonArray()) {
            throw new IllegalArgumentException("answers must be a list");
        }
        if (answers.getAsJsonArray().size() > translation.getSentences().size()) {
            throw new IllegalArgumentException("More answers than sentences");
        }
        List<String> texts = new ArrayList<>();
        for (JsonElement answer : answers.getAsJsonArray()) {
            texts.add(answer == null || answer.isJsonNull() ? null : LanguageProfilesApi.string(answer, "answer"));
        }
        return detail(translationService.saveAnswers(translation, texts));
    }

    /**
     * Has the model grade every answered sentence: {@code {"model": <AI uuid>}} optional. Answers the job; 409 when a
     * sentence has no translation or the exercise is graded already.
     */
    public JsonObject grade(String profileUuid, String translationUuid, byte[] body) throws Exception {
        Language profile = studyApi.profile(profileUuid);
        Translation translation = translation(profile, translationUuid);
        refuseGraded(translation);
        if (translation.getAnswered() < translation.getSentences().size()) {
            throw new ApiException(409, "Every sentence needs a translation first");
        }
        JsonObject json = body == null || body.length == 0 ? new JsonObject() : LanguageProfilesApi.parse(body);
        AI ai = lessonsApi.model(ModelTask.GRADING, LanguageProfilesApi.string(json.get("model"), "model"));
        Job job = lessonsApi.newJob(JobType.GRADE);
        job.subject = translation.getUuid();
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        job.token = exerciseService.grade(translation, ai, new TranslationCallback() {
            @Override
            public void onDone(Translation done) {
                job.end("done", null, null);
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
        });
        return job.toJson();
    }

    /** A graded exercise is done, as in the web: its answers and their grading stay as they are. */
    private static void refuseGraded(Translation translation) {
        if (translation.isGraded()) {
            throw new ApiException(409, "The translations are graded already");
        }
    }

    private Translation translation(Language profile, String uuid) throws Exception {
        Translation translation = StringUtils.isBlank(uuid) ? null : translationService.findForUser(uuid);
        if (translation == null || translation.isDeleted() || translation.getLanguage() == null
                || !Objects.equals(translation.getLanguage().getId(), profile.getId())) {
            throw new ApiException(404, "No such translation");
        }
        return translation;
    }

    private JsonObject detail(Translation translation) {
        JsonObject json = new JsonObject();
        json.addProperty("uuid", translation.getUuid());
        json.addProperty("topic", translation.getTopic());
        json.addProperty("level", translation.getLevel() == null ? null : translation.getLevel().name());
        boolean graded = translation.isGraded();
        json.addProperty("graded", graded);
        json.addProperty("score", graded ? translation.getScore() : null);
        json.addProperty("maxScore", graded ? translation.getMaxScore() : null);
        json.addProperty("summary", StringUtils.trimToNull(translation.getSummary()));
        JsonArray sentences = new JsonArray();
        for (TranslationSentence sentence : translation.getSentences()) {
            JsonObject value = new JsonObject();
            value.addProperty("sentence", sentence.sentence());
            value.addProperty("answer", sentence.answer());
            value.addProperty("verdict", sentence.verdict() == null ? null : sentence.verdict().name());
            value.addProperty("correction", StringUtils.trimToNull(sentence.correction()));
            value.addProperty("explanation", StringUtils.trimToNull(sentence.explanation()));
            // the sample answer only once graded: before, it would give the translation away
            value.addProperty("sample", graded ? sentence.sample() : null);
            sentences.add(value);
        }
        json.add("sentences", sentences);
        json.addProperty("created", LanguageProfilesApi.instant(translation.getCreation()));
        return json;
    }
}
