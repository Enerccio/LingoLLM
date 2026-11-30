package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.FreeChatService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.lingollm.test.LingoLLMTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The system message of a free chat is written from the profile: level, impressions, topic, known and due words. */
class FreeChatPromptTest extends LingoLLMTestBase {

    @Autowired
    private FreeChatService freeChatService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private WordService wordService;

    private Language german;

    @BeforeEach
    void profile() throws Exception {
        login();
        Language l = new Language();
        l.setLanguage(Languages.GERMAN);
        l.setUserGrade(CEFR.A2);
        l.setUserGradeFineDetails("I mix up the cases.");
        german = languageService.save(l);
        word("Katze", SrsLevel.GURU_1, null);
        word("Fahrrad", SrsLevel.APPRENTICE_3, Date.from(Instant.now().minus(Duration.ofHours(1))));
    }

    private void word(String name, SrsLevel level, Date nextReview) throws Exception {
        Word word = new Word();
        word.setLanguage(german);
        word.setName(name);
        word.setReading("");
        word.setLevel(CEFR.A1);
        word.setMeanings(List.of(name.toLowerCase()));
        word.setSrsLevel(level);
        word.setNextReview(nextReview);
        wordService.save(word);
    }

    @Test
    void thePromptHasTheLearnerAndTheirWords() throws Exception {
        String prompt = freeChatService.writeRootPrompt(german, "  my bike  ", List.of());
        assertThat(prompt).contains("speaks German").contains("CEFR level A2")
                .contains("What the learner says about their German:").contains("I mix up the cases.")
                .contains("The learner wants to talk about: my bike")
                .doesNotContain("Choose an everyday topic")
                .contains("use them freely: Katze")
                .contains("reviewing these now").contains("Fahrrad")
                .contains("Say \"du\"").doesNotContain("{{");
    }

    @Test
    void withoutATopicTheModelChooses() throws Exception {
        Language l = new Language();
        l.setLanguage(Languages.JAPANESE);
        Language japanese = languageService.save(l);
        String prompt = freeChatService.writeRootPrompt(japanese, null, List.of());
        assertThat(prompt).contains("speaks Japanese").contains("CEFR level A1")
                .contains("Choose an everyday topic").doesNotContain("wants to talk about")
                .doesNotContain("What the learner says").doesNotContain("use them freely")
                .contains("です/ます").doesNotContain("{{");
    }
}
