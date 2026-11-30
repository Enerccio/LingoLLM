package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.repository.WordRepository;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

public class WordServiceImpl extends LanguageBoundServiceImpl<Word, WordRepository> implements WordService {

    @Override
    @CommonTxReadOnly
    public List<Word> withStored(Language language, List<Word> defaults) throws Exception {
        if (defaults.isEmpty() || language == null || language.getId() == null) {
            return new ArrayList<>(defaults);
        }
        Collection<String> names = new LinkedHashSet<>(defaults.stream().map(Word::getName).toList());
        Map<String, Word> stored = new HashMap<>();
        for (Word word : getRepository().findByNames(currentUser, language, names)) {
            stored.putIfAbsent(word.getKey(), word);
        }
        List<Word> words = new ArrayList<>(defaults.size());
        for (Word word : defaults) {
            words.add(stored.getOrDefault(word.getKey(), word));
        }
        return words;
    }

    @Override
    @CommonTxReadOnly
    public List<Word> findByNames(Language language, Collection<String> names) throws Exception {
        if (names.isEmpty() || language == null || language.getId() == null) {
            return List.of();
        }
        return getRepository().findByNames(currentUser, language, names);
    }

    @Override
    @CommonTxReadOnly
    public List<Word> findBySrsLevel(Language language, SrsLevel level) throws Exception {
        if (language == null || language.getId() == null) {
            return List.of();
        }
        return getRepository().findBySrsLevel(currentUser, language, level);
    }

    @Override
    @CommonTx
    public List<Word> saveAll(Collection<Word> words) throws Exception {
        List<Word> saved = new ArrayList<>(words.size());
        for (Word word : words) {
            saved.add(save(word));
        }
        return saved;
    }

    @Override
    @CommonTx
    public int setSrsLevel(Language language, Collection<Word> words, SrsLevel level) throws Exception {
        int changed = 0;
        for (Word word : words) {
            Word target = word.isStored() ? find(word.getId()) : word;
            if (target == null || target.getSrsLevel() == level) {
                // reset meanwhile, or nothing to change (a default has no level)
                continue;
            }
            if (target.getLanguage() == null) {
                target.setLanguage(language);
            }
            target.setSrsLevel(level);
            save(target);
            changed++;
        }
        return changed;
    }

    @Override
    @CommonTx
    public void reset(Word word) throws Exception {
        if (word != null && word.getId() != null) {
            delete(find(word.getId()), true);
        }
    }

}
