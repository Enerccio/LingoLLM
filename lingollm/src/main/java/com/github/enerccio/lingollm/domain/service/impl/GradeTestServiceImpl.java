package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestion;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionResult;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.service.GradeTestService;
import com.github.enerccio.lingollm.domain.service.LanguageDefinitionService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.TestService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;

public class GradeTestServiceImpl implements GradeTestService {

    @Autowired
    private LanguageService languageService;

    @Autowired
    private TestService testService;

    @Autowired
    private TestResultService resultService;

    @Autowired
    private TestQuestionService questionService;

    @Autowired
    private TestQuestionResultService answerService;

    @Override
    @CommonTxReadOnly
    public GradeEvaluation evaluate(TestResult result, LanguageDefinitionService definition) throws Exception {
        TestResult loaded = result == null || result.getId() == null ? null : resultService.find(result.getId());
        if (loaded == null) {
            throw new IllegalArgumentException("No such attempt");
        }
        if (loaded.getScore() == null) {
            return null;
        }
        Test test = testService.find(loaded.getTest().getId());
        if (test.getType() != TestType.GRADE) {
            throw new IllegalArgumentException("Not an attempt at a grade test");
        }
        List<TestQuestion> questions = questionService.findByTest(test);
        List<CEFR> levels = levelsOf(questions, definition);

        Map<Long, TestQuestionResult> answers = new HashMap<>();
        for (TestQuestionResult answer : answerService.findByTestResult(loaded)) {
            if (answer.getQuestion() != null) {
                answers.put(answer.getQuestion().getId(), answer);
            }
        }
        Map<CEFR, int[]> points = new EnumMap<>(CEFR.class);
        for (int i = 0; i < questions.size(); i++) {
            CEFR level = levels.get(i);
            if (level == null) {
                continue;
            }
            TestQuestionResult answer = answers.get(questions.get(i).getId());
            int score = answer == null || answer.getVerdict() == null ? 0 : switch (answer.getVerdict()) {
                case CORRECT -> 2;
                case PARTIAL -> 1;
                case WRONG -> 0;
            };
            int[] sum = points.computeIfAbsent(level, _ -> new int[2]);
            sum[0] += score;
            sum[1] += 2;
        }
        List<LevelScore> scores = new ArrayList<>();
        points.forEach((level, sum) -> scores.add(new LevelScore(level, sum[0], sum[1])));
        return new GradeEvaluation(GradeTestService.levelOf(scores), scores, loaded.getImpressions());
    }

    /**
     * The levels of the questions in order: their own, or for a test saved before the questions kept them, the levels
     * of the language's grade test when it has as many questions.
     */
    private static List<CEFR> levelsOf(List<TestQuestion> questions, LanguageDefinitionService definition) {
        List<CEFR> levels = questions.stream().map(TestQuestion::getLevel).toList();
        if (levels.stream().allMatch(level -> level != null)) {
            return levels;
        }
        List<CEFR> defaults = definition == null ? List.of() : definition.getGaugeTestLevels();
        if (defaults.size() != questions.size()) {
            throw new IllegalStateException("The questions of the test have no levels");
        }
        List<CEFR> merged = new ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            merged.add(levels.get(i) != null ? levels.get(i) : defaults.get(i));
        }
        return merged;
    }

    @Override
    @CommonTx
    public Applied apply(Language language, TestResult result, LanguageDefinitionService definition) throws Exception {
        GradeEvaluation evaluation = evaluate(result, definition);
        if (evaluation == null) {
            throw new IllegalStateException("The attempt is not judged yet");
        }
        TestResult loaded = resultService.find(result.getId());
        loaded.setLevel(evaluation.level());
        resultService.save(loaded);
        Language profile = languageService.find(language);
        profile.setUserGrade(evaluation.level());
        if (evaluation.impressions() != null) {
            profile.setUserGradeFineDetails(impressions(profile, result, evaluation.impressions()));
        }
        return new Applied(evaluation, languageService.save(profile));
    }

    /**
     * The new impressions in place of the old ones when those are empty or were written by an earlier grade test (also
     * below what the learner wrote), else below them.
     */
    private String impressions(Language profile, TestResult result, String written) throws Exception {
        String current = StringUtils.trimToNull(profile.getUserGradeFineDetails());
        if (current == null) {
            return written;
        }
        Set<String> earlier = new HashSet<>();
        for (TestResult other : resultService.findFinished(profile, TestType.GRADE)) {
            if (other.getImpressions() != null) {
                earlier.add(other.getImpressions().strip());
            }
        }
        if (earlier.contains(current)) {
            return written;
        }
        // what the learner wrote stays, the impressions of an earlier test below it are replaced
        for (String text : earlier) {
            if (current.endsWith("\n\n" + text)) {
                return current.substring(0, current.length() - text.length()) + written;
            }
        }
        return current + "\n\n" + written;
    }
}
