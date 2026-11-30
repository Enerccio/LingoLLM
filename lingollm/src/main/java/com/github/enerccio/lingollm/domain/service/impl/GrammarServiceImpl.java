package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.model.impl.Grammar;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.GrammarRepository;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.apache.commons.lang3.StringUtils;

import java.util.Objects;
import java.util.Optional;

public class GrammarServiceImpl extends LanguageBoundServiceImpl<Grammar, GrammarRepository> implements GrammarService {

    @Override
    @CommonTxReadOnly
    public Optional<Grammar> findByName(Language language, String name) throws Exception {
        String trimmed = StringUtils.trimToNull(name);
        if (trimmed == null || language == null || language.getId() == null) {
            return Optional.empty();
        }
        return getRepository().findByName(currentUser, language, trimmed).stream().findFirst();
    }

    @Override
    @CommonTxReadOnly
    public boolean isDuplicate(Language language, Grammar grammar) throws Exception {
        String trimmed = StringUtils.trimToNull(grammar.getName());
        if (trimmed == null || language == null || language.getId() == null) {
            return false;
        }
        return getRepository().findByName(currentUser, language, trimmed).stream()
                .anyMatch(other -> !Objects.equals(other.getId(), grammar.getId()));
    }

}
