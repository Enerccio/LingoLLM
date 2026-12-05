package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.model.TranslationSentence;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Translation;
import com.github.enerccio.lingollm.domain.repository.TranslationRepository;
import com.github.enerccio.lingollm.domain.service.TranslationService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public class TranslationServiceImpl extends LanguageBoundServiceImpl<Translation, TranslationRepository>
        implements TranslationService {

    @Override
    @CommonTxReadOnly
    public List<Translation> findNewestFirst(Language language) throws Exception {
        if (language == null || language.getId() == null) {
            return List.of();
        }
        return findAllForUser(language).stream()
                .sorted(Comparator.comparing(Translation::getCreation, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Translation::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    @Override
    @CommonTx
    public Translation saveAnswers(Translation translation, List<String> answers) throws Exception {
        Translation loaded = translation == null || translation.getId() == null ? null : find(translation.getId());
        if (loaded == null) {
            throw new IllegalArgumentException("No such translation exercise");
        }
        List<TranslationSentence> sentences = new ArrayList<>();
        boolean changed = false;
        List<TranslationSentence> old = loaded.getSentences();
        for (int i = 0; i < old.size(); i++) {
            TranslationSentence sentence = old.get(i);
            String answer = answers != null && i < answers.size() ? answers.get(i) : null;
            TranslationSentence answered = sentence.withAnswer(answer);
            if (Objects.equals(answered.answer(), sentence.answer())) {
                sentences.add(sentence);
            } else {
                sentences.add(answered);
                changed = true;
            }
        }
        if (!changed) {
            return loaded;
        }
        loaded.setSentences(sentences);
        loaded.setSummary(null);
        return save(loaded);
    }
}
