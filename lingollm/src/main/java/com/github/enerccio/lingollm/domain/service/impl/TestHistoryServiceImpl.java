package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.TestVerdict;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestQuestionResult;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.service.TestHistoryService;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestQuestionService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.lingollm.domain.service.TestService;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TestHistoryServiceImpl implements TestHistoryService {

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
    public List<TestAttempt> findAttempts(Language language) throws Exception {
        List<TestAttempt> attempts = new ArrayList<>();
        // the attempts at a test share its questions
        Map<Long, Integer> questionCounts = new HashMap<>();
        Map<Long, Test> tests = new HashMap<>();
        for (TestResult result : resultService.findAll(language)) {
            Long testId = result.getTest().getId();
            if (!tests.containsKey(testId)) {
                tests.put(testId, testService.find(testId));
            }
            Test test = tests.get(testId);
            if (test == null) {
                continue;
            }
            // judging keeps the numbers on the attempt; an attempt without them is counted from its answers
            if (result.getQuestionCount() != null && result.getCorrectCount() != null
                    && result.getPartialCount() != null) {
                attempts.add(new TestAttempt(result, test, result.getQuestionCount(), result.getCorrectCount(),
                        result.getPartialCount()));
                continue;
            }
            Integer questions = questionCounts.get(testId);
            if (questions == null) {
                questions = questionService.findByTest(test).size();
                questionCounts.put(testId, questions);
            }
            int correct = 0;
            int partial = 0;
            for (TestQuestionResult answer : answerService.findByTestResult(result)) {
                if (answer.getVerdict() == TestVerdict.CORRECT) {
                    correct++;
                } else if (answer.getVerdict() == TestVerdict.PARTIAL) {
                    partial++;
                }
            }
            attempts.add(new TestAttempt(result, test, questions, correct, partial));
        }
        return attempts;
    }
}
