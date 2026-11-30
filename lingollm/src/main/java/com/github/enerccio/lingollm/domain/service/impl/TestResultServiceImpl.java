package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.TestType;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Test;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.repository.TestResultRepository;
import com.github.enerccio.lingollm.domain.service.TestQuestionResultService;
import com.github.enerccio.lingollm.domain.service.TestResultService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

public class TestResultServiceImpl extends LanguageBoundServiceImpl<TestResult, TestResultRepository>
        implements TestResultService {

    @Autowired
    private TestQuestionResultService questionResultService;

    /**
     * Deleting an attempt deletes (soft or hard, like the attempt) its answers.
     */
    @Override
    @CommonTx
    public TestResult delete(TestResult result, boolean hard) throws Exception {
        if (result != null && result.getId() != null) {
            questionResultService.deleteForTestResult(result, hard);
        }
        return super.delete(result, hard);
    }

    @Override
    @CommonTx
    public TestResult start(Test test) throws Exception {
        if (test == null || test.getOwner() == null || !test.getOwner().getId().equals(currentUser.getId())) {
            throw new IllegalArgumentException("Not a test of the current user");
        }
        TestResult result = new TestResult();
        result.setTest(test);
        result.setLanguage(test.getLanguage());
        result.setFinished(false);
        return save(result);
    }

    @Override
    @CommonTxReadOnly
    public TestResult findUnfinished(Language language, TestType type) throws Exception {
        if (language == null || language.getId() == null || type == null) {
            return null;
        }
        List<TestResult> results = getRepository().findUnfinished(currentUser, language, type);
        return results.isEmpty() ? null : results.getFirst();
    }

    @Override
    @CommonTxReadOnly
    public TestResult findLatestFinished(Language language, TestType type) throws Exception {
        List<TestResult> results = findFinished(language, type);
        return results.isEmpty() ? null : results.getFirst();
    }

    @Override
    @CommonTxReadOnly
    public List<TestResult> findAll(Language language) throws Exception {
        if (language == null || language.getId() == null) {
            return List.of();
        }
        return getRepository().findByLanguage(currentUser, language);
    }

    @Override
    @CommonTxReadOnly
    public List<TestResult> findFinished(Language language, TestType type) throws Exception {
        if (language == null || language.getId() == null || type == null) {
            return List.of();
        }
        return getRepository().findFinished(currentUser, language, type);
    }

    @Override
    @CommonTx
    public int deleteForTest(Test test, boolean hard) throws Exception {
        return hard ? getRepository().hardDeleteByTest(test) : getRepository().softDeleteByTest(test);
    }

    @Override
    @CommonTxReadOnly
    public List<TestResult> findByTest(Test test) throws Exception {
        if (test == null || test.getOwner() == null || !test.getOwner().getId().equals(currentUser.getId())) {
            throw new IllegalArgumentException("Not a test of the current user");
        }
        return getRepository().findByTest(test);
    }

}
