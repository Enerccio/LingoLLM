package com.github.enerccio.lingollm.ui.lang;

/**
 * The texts a language starts with. {@link com.github.enerccio.lingollm.domain.collections.Languages} holds the defaults
 * of each learnable language; a language profile ({@code Language.defaults}) holds the ones the user changed, a value
 * that is not set (null or blank) means the default of the language is used, see
 * {@code LanguageService}.
 * <p>
 * The texts are Handlebars templates ({@code {{name}}}), see {@code TemplateService}.
 */
public class LanguageDefaults {

    /**
     * Variables of {@link #getCreateTestPrompt()}: {@code language} (name of the language), {@code levels} (list of
     * {@code name} and {@code description} of the CEFR levels), {@code languageStringRules} (how the model writes a text,
     * see {@code LanguageDefinitionService}), {@code questionCount} and {@code questions} (the JSON list of the questions
     * asked for, in order: the type and the CEFR {@code level} of each), {@code kinds} (the kinds of the questions asked for,
     * each with the {@code name} the model writes as the type and the {@code description} the handler of the kind gives,
     * see {@code TestQuestionHandler.getLlmDescription}; a template writes it {@code {{this.description}}}, a plain
     * {@code {{description}}} is the platform's macro) and {@code problems} (what was wrong with the last answer when
     * the questions are asked again, empty otherwise), {@code instructions} (about the test as a whole, e.g. the lesson
     * it belongs to; empty for most tests). The whole test is asked for in one request.
     * <p>
     * The prompt is not about any kind of test: what the test is for is in the questions asked.
     */
    private static final String CREATE_TEST_PROMPT = """
            You are an experienced {{language}} teacher. Write questions of a test for learners of {{language}}.

            Every question has a CEFR "level": its difficulty must be right for a learner of exactly that level, who can answer
            it, while a learner of the level below usually can not. The CEFR levels:
            {{#each levels}}
            - {{name}}: {{this.description}}
            {{/each}}

            Write exactly {{questionCount}} questions, in the order and of the types listed below. Every question has a "type" that
            must be the same as the type requested for its position. The instructions of a question are written in simple English;
            the {{language}} text of the question (choices, texts, sentences) is written in {{language}}. Every question
            must have exactly the answer that is marked as correct: no ambiguity, no trick questions, no question that
            needs knowledge outside the language. Texts to read are original, short and natural.

            {{languageStringRules}}

            The kinds of questions:
            {{#each kinds}}
            - {{name}}: {{this.description}}
            {{/each}}

            The questions make one test: give them different topics and words.
            {{#if instructions}}

            {{instructions}}
            {{/if}}

            The questions to write:
            {{questions}}
            {{#if problems}}

            Your last answer was rejected, write all the questions again and fix this:
            {{#each problems}}
            - {{this}}
            {{/each}}
            {{/if}}

            Answer only with the JSON of the questions.
            """;

    /**
     * The second pass over the texts of the questions, for languages whose texts need more than the plain text: the
     * model gets the texts and writes what the language needs to them (Japanese: the readings of the words with kanji). Variables: {@code language}, {@code textCount}, {@code texts} (list of {@code number} and
     * {@code text}), {@code wholeWords} (words that must not be split, empty mostly) and {@code problems} (as for the
     * create test prompt).
     */
    private static final String ANNOTATE_JAPANESE_PROMPT = """
            You are a Japanese teacher. Give the readings (furigana) of the kanji in the Japanese texts below, which are used
            in a test for learners.

            For every text write its reading: the text again, character for character, with every kanji (or word of kanji)
            replaced by its reading in hiragana, as it is read in this very text.
            - Everything that is not a kanji is copied unchanged: hiragana, katakana, punctuation, brackets, blanks, digits,
              latin letters and English words. Particles stay as they are written (は, へ, を), not as they sound.
            - Kanji of names, numbers (一, 二, 三) and counters are replaced too; 々 is part of the word before it (時々 →
              ときどき).
            - Do not add, drop or reorder anything else.
            For example 私は東京へ２回行きました。 is わたしはとうきょうへ２かいいきました。
            {{#if problems}}

            Your last answer was rejected, write all the readings again and fix this:
            {{#each problems}}
            - {{this}}
            {{/each}}
            {{/if}}

            Answer with {"texts": [...]}: exactly {{textCount}} items, the item of the text number 1 first, each
            {"reading": "..."}.

            The texts:
            {{#each texts}}
            {{number}}. {{text}}
            {{/each}}

            Answer only with the JSON.
            """;

    /**
     * The lesson the model writes (the explanation; the exercises are a test, see {@link #getCreateTestPrompt()}).
     * Variables: {@code language}, {@code level} and {@code levelDescription} (the CEFR level of the learner),
     * {@code newGrammar}, {@code newWords}, {@code reviews} and {@code mistakes} (lists of the items as text:
     * {@code the word 猫 (ねこ): cat}; {@code mistakes} only in a lesson of mistakes, which has no {@code reviews}),
     * {@code knownWords} (words the learner knows, separated by commas, may be empty), {@code suggest} (whether the model
     * chooses new items itself), {@code suggestGrammar} and {@code suggestWords} (how many), {@code knownGrammar} and
     * {@code avoidedWords} (the grammar points of the profile and words the learner knows, separated by commas, not to
     * choose) and {@code problems} (as for the create test prompt). The answer is
     * {@code {"title": ..., "explanation": ...}}, with {@code "newGrammar"} and {@code "newWords"} when {@code suggest}.
     */
    private static final String CREATE_LESSON_PROMPT = """
            You are an experienced {{language}} teacher. Write today's lesson for a learner of {{language}} at the CEFR
            level {{level}}: {{levelDescription}}
            {{#if newGrammar}}

            The new grammar points of the lesson:
            {{#each newGrammar}}
            - {{this}}
            {{/each}}
            {{/if}}
            {{#if newWords}}

            The new words of the lesson:
            {{#each newWords}}
            - {{this}}
            {{/each}}
            {{/if}}
            {{#if reviews}}

            What the learner reviews today (learned before):
            {{#each reviews}}
            - {{this}}
            {{/each}}
            {{/if}}
            {{#if mistakes}}

            What the learner got wrong in recent lessons:
            {{#each mistakes}}
            - {{this}}
            {{/each}}
            {{/if}}
            {{#if suggest}}

            Choose new material for the lesson yourself as well: {{suggestGrammar}} new grammar point(s) and {{suggestWords}}
            new word(s) that fit the learner's level and the rest of the lesson, are common and useful, and that the
            learner does not know yet. Teach them in the lesson like the other new items.{{#if knownGrammar}} Do not choose
            these grammar points, the learner has them already: {{knownGrammar}}.{{/if}}{{#if avoidedWords}} Do not choose
            these words, the learner knows them: {{avoidedWords}}.{{/if}}
            {{/if}}
            {{#if notes}}

            The learner keeps these notes for planning their lessons; take them into account where they fit today's
            lesson (what they want to learn, what troubles them, what to avoid):
            {{#each notes}}
            - [{{category}}] {{title}}{{#if text}}: {{text}}{{/if}}
            {{/each}}
            {{/if}}
            {{#if focus}}

            The learner wants this lesson to focus on: {{focus}}
            Build the lesson around it: choose the new material and the example sentences to fit it, as far as it suits
            the learner's level.
            {{/if}}

            Write a JSON object with:
            - "title": a short title of the lesson, in English.
            - "explanation": the lesson in Markdown, in simple English with {{language}} examples. Explain every new grammar
              point: what it means, how it is formed and when it is used, with two or three example sentences and their
              English translations. Introduce every new word with its reading, its meaning and one example sentence. End
              with a short list of what is reviewed today, one line each.{{#if mistakes}} Explain again every item the
              learner got wrong: what it means, how it is used and what is easy to confuse about it, with two example
              sentences and their English translations.{{/if}} Do not write exercises, they come separately.
            {{#if suggest}}
            - "newGrammar": the {{suggestGrammar}} new grammar point(s) you chose, each an object with "name" (the pattern as
              it is written in {{language}}), "reading" (how the pattern is read when the writing does not show it, e.g.
              in kana for Japanese; empty otherwise), "meaning" (what it means, in short English), "level" (its CEFR
              level, A1 to C2), "explanation" (how it is formed and used, two or three sentences in English) and
              "examples" (two example sentences in {{language}}, each followed by its English translation).
            - "newWords": the {{suggestWords}} new word(s) you chose, each an object with "name" (the word as a dictionary
              lists it), "reading" (how it is read when the writing does not show it, e.g. in kana for Japanese; empty
              otherwise), "meanings" (up to three short English meanings) and "level" (its CEFR level, A1 to C2).
            {{/if}}
            Build the example sentences from the items of the lesson and from words well below the learner's level{{#if knownWords}},
            above all these words the learner knows: {{knownWords}}{{/if}}.
            {{#if problems}}

            Your last answer was rejected, write the lesson again and fix this:
            {{#each problems}}
            - {{this}}
            {{/each}}
            {{/if}}

            Answer only with the JSON.
            """;

    /**
     * The model judges the answers the server can't (what the learner wrote). Variables: {@code language}, {@code level}
     * and {@code levelDescription} (the CEFR level of the learner; none for the grade test, which finds it out),
     * {@code answerCount}, {@code answers} (list of {@code number}, {@code question} (the instructions), {@code level}
     * (the CEFR level the question was written for, may be empty), {@code answerKey} (a good answer, may be empty) and
     * {@code answer} (what the learner wrote)) and {@code problems}. The answer is
     * {@code {"verdicts": [{"verdict": "CORRECT" | "PARTIAL" | "WRONG", "feedback": ...}]}}, one per answer in order.
     */
    private static final String JUDGE_ANSWERS_PROMPT = """
            You are an experienced {{language}} teacher. Judge the answers a learner of {{language}}{{#if level}} at the
            CEFR level {{level}}{{/if}} wrote to the questions below.{{#if level}}{{else}} The questions are of a test that
            finds out the learner's level: judge each answer by what a learner of the level of its question is expected
            to write.{{/if}}

            For every answer give a "verdict":
            - CORRECT: it does what the question asks, in correct {{language}}; small slips of spelling that a native speaker
              would barely notice are fine. It does not have to be the same as the good answer: any correct answer counts.
            - PARTIAL: it does what the question asks, but with a real mistake (grammar, a wrong word, a missing part).
            - WRONG: it does not do what the question asks, or is mostly wrong or not {{language}}.
            and a "feedback" for the learner, in simple English, one or two sentences: what is wrong and how it is said
            correctly, or a short praise when it is correct.

            The answers:
            {{#each answers}}
            {{number}}. Question{{#if this.level}} (CEFR {{this.level}}){{/if}}: {{this.question}}
               A good answer: {{this.answerKey}}
               The learner's answer: {{this.answer}}
            {{/each}}
            {{#if problems}}

            Your last answer was rejected, judge all the answers again and fix this:
            {{#each problems}}
            - {{this}}
            {{/each}}
            {{/if}}

            Answer with {"verdicts": [...]}: exactly {{answerCount}} items, the verdict of the answer number 1 first.
            Answer only with the JSON.
            """;

    /**
     * The model evaluates a finished grade test in one request: a verdict and an explanation for every question and the
     * impressions (the learner's strong and weak points) for the profile. Variables: {@code language},
     * {@code questionCount}, {@code questions} (list of {@code number}, {@code level} (the CEFR level the question was
     * written for, may be empty), {@code kind}, {@code instructions}, {@code context} (a text or sentence the question is
     * about, may be empty), {@code choices} (the choices joined by " / ", may be empty), {@code correct} (the correct
     * answer or a good one), {@code answer} (the learner's answer, empty when they did not know), {@code verdict}
     * (CORRECT, PARTIAL or WRONG when the server judged it, empty when the model judges it) and {@code otherOrders}
     * (not empty when another correct word order is possible)) and {@code problems}. The answer is
     * {@code {"questions": [{"number", "verdict", "explanation"}], "impressions": ...}}, one item per question in order.
     */
    private static final String EVALUATE_GRADE_TEST_PROMPT = """
            You are an experienced {{language}} teacher. A learner of {{language}} took a test that finds out their CEFR
            level. Every question below was written for a level (in brackets). The choice and word order questions were
            checked already; the answers the learner wrote are for you to judge.

            For every question give:
            - "verdict": CORRECT, PARTIAL or WRONG. Keep a given verdict, except that a word order the learner made that
              is also correct, natural {{language}} is CORRECT. Judge a written answer by what a learner of the level of
              its question is expected to write: CORRECT when it does what is asked in correct {{language}} (small slips
              a native speaker would barely notice are fine, it does not have to be the good answer), PARTIAL with a real
              mistake (grammar, a wrong word, a missing part), WRONG when it does not do what is asked or is mostly wrong.
            - "explanation": for the learner, in simple English, one to three sentences: why the correct answer is right
              and, when the learner's answer is not, what is wrong in it and how it is said correctly. For a question the
              learner did not know, explain the point it tests. Quote {{language}} as it is written in {{language}}.

            Then write "impressions": for the learner's teacher, four to six sentences: the level the answers show, what
            the learner can and cannot do yet, their strong and weak points (grammar, vocabulary, reading, writing and
            what else the questions show), what to practise next.

            The questions:
            {{#each questions}}

            {{this.number}}. [{{this.level}}, {{this.kind}}] {{this.instructions}}
            {{#if this.context}}
               About: {{this.context}}
            {{/if}}
            {{#if this.choices}}
               Choices: {{this.choices}}
            {{/if}}
               Correct: {{this.correct}}
               The learner's answer: {{#if this.answer}}{{this.answer}}{{else}}(I don't know){{/if}}
               Verdict: {{#if this.verdict}}{{this.verdict}}{{#if this.otherOrders}} (another correct order is possible){{/if}}{{else}}judge it{{/if}}
            {{/each}}
            {{#if problems}}

            Your last answer was rejected, write it again and fix this:
            {{#each problems}}
            - {{this}}
            {{/each}}
            {{/if}}

            Answer with {"questions": [{"number", "verdict", "explanation"}, ...], "impressions": "..."}: exactly
            {{questionCount}} questions, the question number 1 first. Answer only with the JSON.
            """;

    /**
     * The model reviews a finished attempt at exercises when the learner asks for it (<i>Grade with AI</i>): a verdict
     * and an explanation for every question, and a short summary for the learner. Variables: {@code language},
     * {@code level} and {@code levelDescription} (the CEFR level of the learner), {@code questionCount},
     * {@code questions} (as for the grade test prompt) and {@code problems}. The answer is
     * {@code {"questions": [{"number", "verdict", "explanation"}], "summary": ...}}, one item per question in order.
     */
    private static final String WRITE_GRAMMAR_PROMPT = """
            You are an experienced {{language}} teacher. A learner of {{language}} at the CEFR level {{level}}
            ({{levelDescription}}) studies the grammar point "{{name}}"{{#if reading}} (read {{reading}}){{/if}}{{#if meaning}},
            meaning: {{meaning}}{{/if}}{{#if grammarLevel}}, a {{grammarLevel}} grammar point{{/if}}.
            {{#if withExplanation}}

            Write "explanation": an article in English (Markdown) that teaches the grammar point: what it means, how it is
            formed (with what it attaches to and how), when to use it and when not, how it differs from similar grammar the
            learner may confuse it with, and common mistakes. Keep the examples in it short, each with a translation.
            {{/if}}

            Write "clue": one short sentence in {{language}} at the learner's level that says what the grammar point
            expresses and when it is used, without using it or naming it, with its key words in **bold**. It is the
            last hint a learner gets when they can't remember the grammar point.

            Write "sentences": {{count}} new example sentences in {{language}} that use the grammar point naturally, varied
            in topic and form, with words at about the learner's level. They are fill-in-the-blank reviews of the grammar
            point: the learner sees the sentence with "target" blanked, the hint in the blank and the translation, and
            types the target. For each give:
            - "sentence": the sentence.
            - "target": the part of the sentence the learner fills in, copied exactly as it is written in the sentence: the
              grammar point together with the form of the word it attaches to (a conjugated verb or adjective, a noun with
              its particle), so that typing it tests the grammar and not vocabulary; as short as that allows. Where the
              grammar is split in the sentence (a verb sent to the end, a two-part verb form), give its parts in the order
              of the sentence separated by " … ", each copied exactly; the learner types them separated by a space. Never
              put into the target what is not the grammar or the word it changes: no other words of the clause, no
              question particle, no punctuation.
            - "hint": the dictionary form of the word inside the target that is not the grammar itself, shown in brackets
              after the sentence so that only the grammar is tested; empty when the target is only grammar. The hint
              names only a word that is in the target.
            - "cue": a short English label shown in the blank, a few words: what kind of grammar is missing or its
              nuance ("particle", "conjunction", "emphatic, advice", "past, polite"), so that only one grammar point
              fits; never the answer itself.
            - "alternatives": other answers that are just as right in this sentence (another politeness level, a
              contraction, a synonymous form of the same grammar point), written as the learner types them; an empty
              list when there are none. Never a different grammar point.
            - "nearMisses": answers a learner may well type that are good {{language}} and fit the sentence but are a
              different grammar point (a similar grammar with another nuance), each with "answer" (as the learner types
              it) and "nudge" (one short English sentence that steers the learner towards the grammar point asked for
              without giving it away, e.g. "Let's try a grammar point with a more positive nuance."); an empty list when
              there are none.
            - "reading": how the target is read where its writing does not say it, else empty.
            - "translation": the sentence in natural English that reads well on its own, with the words that translate
              the target in **bold** (Markdown) where they stand; never add words in brackets.{{#if existing}}
            Do not repeat these sentences the learner has already:
            {{#each existing}}
            - {{this}}
            {{/each}}
            {{/if}}
            {{#if problems}}

            Your last answer was rejected:
            {{#each problems}}
            - {{this}}
            {{/each}}
            {{/if}}
            """;

    /**
     * The model writes a short story for the learner (the tab Fiction). Variables: {@code language}, {@code level} and
     * {@code levelDescription} (the CEFR level of the story), {@code plot} (what the learner asked for), {@code words}
     * (about how long it should be) and {@code problems}. The answer is {@code {"title", "story", "translation"}}.
     */
    private static final String WRITE_STORY_PROMPT = """
            You are an author of graded readers in {{language}}. A learner of {{language}} at the CEFR level {{level}}
            ({{levelDescription}}) asks for a short story about this plot:

            {{plot}}

            Write "story": the story in {{language}}, about {{words}} words long, in paragraphs (Markdown, no headings).
            Use the grammar and the words a {{level}} learner knows, with a few new words the context makes clear; keep
            the sentences as simple as the level needs, and the story still worth reading: characters, a little tension,
            an ending. Write "title": the title of the story in {{language}}, and "translation": the whole story in
            English, paragraph by paragraph, for the learner to check their understanding.
            {{#if problems}}

            Your last answer was rejected:
            {{#each problems}}
            - {{this}}
            {{/each}}
            {{/if}}
            """;

    /**
     * The plan of a topic, asked for in batches of at most {@code TopicGenerationService.PLAN_BATCH} lessons: the title
     * of the topic (with the first batch) and a title and a goal for each lesson of the batch. Variables:
     * {@code language}, {@code level} and {@code levelDescription} (the CEFR level of the learner), {@code focus} (what
     * the learner wants the topic to be about), {@code total} (how many lessons the topic has), {@code count} (how many
     * lessons this batch plans), {@code from} and {@code to} (the numbers of its first and last lesson), {@code batch}
     * (whether the topic is planned in more than one batch), {@code more} (whether lessons after this batch are planned
     * later), {@code planned} (the lessons planned by the batches before: {@code number}, {@code title}, {@code goal};
     * empty in the first batch), {@code courseTitle} (the title of the topic, after the first batch),
     * {@code knownGrammar} (the grammar points of the profile, separated by commas, may be empty), {@code topics} (the
     * titles of the learner's earlier topics), {@code notes} (as for the create lesson prompt) and {@code problems}. The
     * answer is {@code {"title": ..., "lessons": [{"title": ..., "goal": ...}]}}, without the title after the first batch.
     */
    private static final String PLAN_TOPIC_PROMPT = """
            You are an experienced {{language}} teacher. A learner of {{language}} at the CEFR level {{level}}
            ({{levelDescription}}) wants to learn about this topic:

            {{focus}}

            Plan a course of exactly {{total}} lesson(s) about it. Every lesson builds on the ones before it, from what
            is easiest to what is hardest, and teaches a few new grammar points and words the topic needs at the
            learner's level; together the lessons cover the topic as well as {{total}} lesson(s) can.{{#if knownGrammar}}
            The learner has these grammar points already, teach them only where the topic needs them again:
            {{knownGrammar}}.{{/if}}
            {{#if topics}}

            The learner did these topics before, do not repeat them:
            {{#each topics}}
            - {{this}}
            {{/each}}
            {{/if}}
            {{#if notes}}

            The learner keeps these notes for planning their lessons; take them into account where they fit:
            {{#each notes}}
            - [{{category}}] {{title}}{{#if text}}: {{text}}{{/if}}
            {{/each}}
            {{/if}}

            {{#if planned}}

            These lessons of the course "{{courseTitle}}" are planned already:
            {{#each planned}}
            {{number}}. {{this.title}}: {{goal}}
            {{/each}}
            {{/if}}

            Write a JSON object with:
            {{#unless planned}}
            - "title": a short title of the course, in English.
            {{/unless}}
            - "lessons": exactly {{count}} item(s){{#if batch}}: lessons {{from}} to {{to}} of the {{total}}{{#if planned}},
              continuing where the lessons planned already stop, never repeating them{{/if}}{{#if more}}; the lessons
              after them are planned later, so leave the rest of the topic to those{{/if}}{{/if}}. In the order they are
              taught, each with "title" (a short title of the lesson, in English) and "goal" (one or two sentences in
              English: what the lesson teaches, the grammar points and the kind of words it introduces, and how it
              connects to the topic).
            {{#if problems}}

            Your last answer was rejected, write it again and fix this:
            {{#each problems}}
            - {{this}}
            {{/each}}
            {{/if}}

            Answer only with the JSON.
            """;

    /**
     * The revision of the next lessons of a topic before the first of them is written: the model adjusts their titles
     * and goals to how the learner did in the last finished lessons. Variables: {@code language}, {@code level},
     * {@code levelDescription}, {@code courseTitle} and {@code focus} (of the topic), {@code total} (how many lessons it
     * has), {@code lessons} (the last finished lessons and how the learner did, as for the report prompt),
     * {@code upcoming} (the lessons to revise: {@code number}, {@code title}, {@code goal}), {@code count} (how many),
     * {@code later} (the titles of the lessons planned after them, with {@code number}) and {@code problems}. The
     * answer is {@code {"lessons": [{"title": ..., "goal": ...}]}}, exactly {@code count} of them.
     */
    private static final String REVISE_TOPIC_PROMPT = """
            You are an experienced {{language}} teacher. A learner of {{language}} at the CEFR level {{level}}
            ({{levelDescription}}) is going through your course "{{courseTitle}}" of {{total}} lessons about this topic:

            {{focus}}

            These are the last lessons the learner finished and how they did:
            {{#each lessons}}

            Lesson {{number}}: {{title}}
            Goal: {{goal}}
            {{#if maxScore}}Exercises: {{score}} of {{maxScore}} points.{{else}}The exercises were not judged.{{/if}}
            {{#if known}}Knew: {{known}}.{{/if}}
            {{#if mistakes}}Got wrong: {{mistakes}}.{{/if}}
            {{#if translation}}
            Translation: {{translation.score}} of {{translation.maxScore}} points. {{translation.summary}}
            {{#each translation.wrong}}
            - "{{sentence}}": the learner wrote "{{answer}}", better: "{{correction}}"
            {{/each}}
            {{/if}}
            {{/each}}

            These are the next lessons as they are planned now; none of them is written yet:
            {{#each upcoming}}
            {{number}}. {{this.title}}: {{goal}}
            {{/each}}
            {{#if later}}

            The course goes on with these lessons, planned for later:
            {{#each later}}
            {{number}}. {{this.title}}
            {{/each}}
            {{/if}}

            Revise the next lessons for this learner. Where they made mistakes, have the next lessons practise those
            grammar points and words again alongside the new ones; where they did well, keep going or move a little
            faster. Keep the course on its topic, keep each lesson about as big as planned, and do not take over what
            the later lessons teach. When the plan already fits, keep it as it is.

            Write a JSON object with "lessons": exactly {{count}} item(s), the next lessons in their order, each with
            "title" (a short title of the lesson, in English) and "goal" (one or two sentences in English: what the
            lesson teaches, the grammar points and the kind of words it introduces or repeats, and how it connects to the
            topic).
            {{#if problems}}

            Your last answer was rejected, write it again and fix this:
            {{#each problems}}
            - {{this}}
            {{/each}}
            {{/if}}

            Answer only with the JSON.
            """;

    /**
     * The evaluation of a finished topic. Variables: {@code language}, {@code level}, {@code levelDescription},
     * {@code title} and {@code focus} (of the topic), {@code lessons} (each with {@code number}, {@code title},
     * {@code goal}, {@code score} and {@code maxScore} of its exercises (no score when not judged), {@code known} and
     * {@code mistakes} (the items the learner knew and got wrong, as text), and when it had a translation
     * {@code translation} with {@code score}, {@code maxScore}, {@code summary} and {@code wrong} (each with
     * {@code sentence}, {@code answer}, {@code correction})), {@code topics} (the titles of the profile's other topics)
     * and {@code problems}. The answer is {@code {"summary", "strengths", "weaknesses", "repeat", "nextTopic"}}.
     */
    private static final String REPORT_TOPIC_PROMPT = """
            You are an experienced {{language}} teacher. A learner of {{language}} at the CEFR level {{level}}
            ({{levelDescription}}) has finished a short course titled "{{title}}" about this topic:

            {{focus}}

            These are its lessons and how the learner did:
            {{#each lessons}}

            Lesson {{number}}: {{title}}
            Goal: {{goal}}
            {{#if maxScore}}Exercises: {{score}} of {{maxScore}} points.{{else}}The exercises were not judged.{{/if}}
            {{#if known}}Knew: {{known}}.{{/if}}
            {{#if mistakes}}Got wrong: {{mistakes}}.{{/if}}
            {{#if translation}}
            Translation: {{translation.score}} of {{translation.maxScore}} points. {{translation.summary}}
            {{#each translation.wrong}}
            - "{{sentence}}": the learner wrote "{{answer}}", better: "{{correction}}"
            {{/each}}
            {{/if}}
            {{/each}}
            {{#if topics}}

            The learner did these other topics, do not suggest them again:
            {{#each topics}}
            - {{this}}
            {{/each}}
            {{/if}}

            Evaluate the course for the learner, in English, addressing them as "you". Write a JSON object with:
            - "summary": a few sentences on how the course went as a whole, honest and encouraging.
            - "strengths": up to 5 short points the learner does well.
            - "weaknesses": up to 5 short points to work on, each concrete (a grammar point, a kind of word, a mistake
              they repeat).
            - "repeat": up to 10 grammar points or words of the course to repeat, as they are written in {{language}}.
            - "nextTopic": one sentence: a topic to learn next that builds on this one, as the learner would ask for it.
            {{#if problems}}

            Your last answer was rejected, write it again and fix this:
            {{#each problems}}
            - {{this}}
            {{/each}}
            {{/if}}

            Answer only with the JSON.
            """;

    /**
     * Splits the explanation of a lesson of a topic into sections the learner reads one at a time, each followed by its
     * exercises. Variables: {@code language}, {@code title} (of the lesson), {@code paragraphs} (the explanation in
     * numbered blocks: {@code index} and {@code text}), {@code items} (what the lesson teaches, numbered: {@code index}
     * and {@code text}), {@code minSections} and {@code maxSections}, and {@code problems}. The answer is
     * {@code {"sections": [{"title": ..., "start": <block>, "items": [<item>...]}]}}.
     */
    private static final String SPLIT_LESSON_PROMPT = """
            You are an experienced {{language}} teacher. Below is a lesson titled "{{title}}", in numbered blocks. The
            learner will read it in {{minSections}} to {{maxSections}} sections, doing the exercises of each section
            before reading the next one. Split it where one subject ends and the next begins, so that every section
            teaches something of its own and is about as long as the others.

            The lesson:
            {{#each paragraphs}}
            [{{index}}]
            {{text}}

            {{/each}}
            What the lesson teaches (the exercises practise these):
            {{#each items}}
            {{index}}. {{this.text}}
            {{/each}}

            Write a JSON object with "sections": {{minSections}} to {{maxSections}} items in the order of the lesson, each
            with "title" (a short title of the section, in English), "start" (the number of the block the section starts
            with: the first section starts with block 0 and every next one later than the one before) and "items" (the
            numbers of the items the section teaches or uses most; every item in exactly one section). The exercises of a
            section are the questions about its items, so spread the items: give every section a fair share, and put an
            item the lesson only reviews into the section whose subject it fits best (a reviewed grammar point where it
            is used, a reviewed word where it appears or with the words like it), not all of them into the last one.
            {{#if problems}}

            Your last answer was rejected, write it again and fix this:
            {{#each problems}}
            - {{this}}
            {{/each}}
            {{/if}}

            Answer only with the JSON.
            """;

    private static final String WRITE_TRANSLATIONS_PROMPT = """
            You are an experienced {{language}} teacher. A learner of {{language}} at the CEFR level {{level}}
            ({{levelDescription}}) wants to practise translating from English into {{language}}, with sentences about
            this topic:

            {{topic}}

            Write "sentences": exactly {{count}} items, each with "sentence", one natural English sentence about the topic
            for the learner to translate, and "translation", a good, natural translation of it into {{language}}. The
            sentences should need the grammar and the words a {{level}} learner knows or is learning now, with a few that
            stretch them a little; vary the grammar (tenses, questions, negation, subordinate clauses as the level
            allows) and do not repeat a pattern. Keep each sentence on its own: no "he" or "it" that only an earlier
            sentence explains. Order them from easier to harder.
            {{#if practise}}

            The learner has just learned this; every sentence should need some of it: {{practise}}.
            {{/if}}
            {{#if problems}}

            Your last answer was rejected:
            {{#each problems}}
            - {{this}}
            {{/each}}
            {{/if}}
            """;

    private static final String GRADE_TRANSLATIONS_PROMPT = """
            You are an experienced {{language}} teacher. A learner of {{language}} at the CEFR level {{level}}
            ({{levelDescription}}) translated the English sentences below into {{language}} (the topic: {{topic}}).
            Grade every translation.

            For every sentence give:
            - "verdict": CORRECT when it says what the English says in correct, natural {{language}} (it does not have to
              be the same as the good translation: any correct translation counts, and small slips a native speaker would
              barely notice are fine), PARTIAL with a real mistake (grammar, a wrong word, a missing or added part),
              WRONG when it does not say what the English says or is mostly wrong or not {{language}}.
            - "correction": the learner's translation made right with as few changes as needed, in {{language}}; empty
              when it is CORRECT.
            - "explanation": for the learner, in simple English, one to three sentences: what is wrong and why the
              correction is right, or for a correct translation a short note of what it does well or a useful tip.
              Quote {{language}} as it is written in {{language}}.

            A sentence that lists the parts the learner asked about: they did not know those parts and were told them,
            so using them right shows nothing about what the learner knows. Judge the translation as it is (a verdict
            is about the sentence), but do not praise those parts; in the "explanation" say the learner needed help
            there, and when the translation of the rest is right, say it is the part they knew. In the "summary" name
            what they asked about as what to learn next.

            Then write "summary": for the learner, two to four sentences in simple English: what went well, what to
            work on and how.

            The sentences:
            {{#each sentences}}
            {{this.number}}. English: {{this.sentence}}
               A good translation: {{this.sample}}
               The learner's translation: {{this.answer}}
            {{#if this.helps}}
               The learner did not know how to translate these parts and asked the model, who told them:
            {{#each this.helps}}
               - "{{this.part}}" is "{{this.translation}}"
            {{/each}}
            {{/if}}
            {{/each}}
            {{#if problems}}

            Your last answer was rejected, grade all the translations again and fix this:
            {{#each problems}}
            - {{this}}
            {{/each}}
            {{/if}}

            Answer with {"verdicts": [...], "summary": "..."}: exactly {{sentenceCount}} verdicts, the one of sentence
            number 1 first.
            """;

    private static final String HELP_TRANSLATION_PROMPT = """
            You are an experienced {{language}} teacher. A learner of {{language}} at the CEFR level {{level}}
            ({{levelDescription}}) is translating an English sentence into {{language}} (the topic: {{topic}}) and
            does not know how to translate a part of it.

            The sentence: {{sentence}}
            A good translation of the whole sentence, which the learner has not seen: {{sample}}

            The part the learner asks about: {{part}}

            Write "translation": how that part is said in {{language}} in this sentence, in the form that fits the
            sentence (as in the good translation, where it fits), only the part and not the whole sentence. Write
            "note": for the learner, in simple English, one or two sentences with what they need to use it (the
            dictionary form of a verb, the gender or the case, a particle, the word order, the politeness) without
            translating the rest of the sentence.
            {{#if problems}}

            Your last answer was rejected:
            {{#each problems}}
            - {{this}}
            {{/each}}
            {{/if}}
            """;

    private static final String ASK_TRANSLATION_PROMPT = """
            You are an experienced {{language}} teacher. A learner of {{language}} at the CEFR level {{level}}
            ({{levelDescription}}) translated an English sentence into {{language}} (the topic: {{topic}}) and has
            questions about it. This is what you know about it:

            The English sentence: {{sentence}}
            A good translation: {{sample}}
            The learner's translation: {{answer}}
            {{#if verdict}}
            The grading: {{verdict}}.{{#if correction}} The learner's translation corrected: {{correction}}{{/if}}
            {{#if explanation}}
            What the learner was told: {{explanation}}
            {{/if}}
            {{/if}}
            {{#if helps}}
            The learner did not know how to translate these parts and asked the model:
            {{#each helps}}
            - "{{this.part}}" is "{{this.translation}}"
            {{/each}}
            {{/if}}

            Answer the learner's questions about this sentence: why a translation is right or wrong, the grammar and the
            words in it, other ways to say it. Write in simple English, briefly and to the point, and quote {{language}}
            as it is written in {{language}}. Be honest: when the grading was wrong or a translation is fine as it is,
            say so. Keep to the sentence and what it teaches; when the learner asks about something else, answer in a
            sentence or two and come back to it.
            """;

    private static final String REVIEW_ANSWERS_PROMPT = """
            You are an experienced {{language}} teacher. A learner of {{language}} at the CEFR level {{level}}
            ({{levelDescription}}) did the exercises below and asks you to go over every answer. The choice and word order
            questions were checked already; the answers the learner wrote are for you to judge.

            For every question give:
            - "verdict": CORRECT, PARTIAL or WRONG. Keep a given verdict, except that a word order the learner made that
              is also correct, natural {{language}} is CORRECT. Judge a written answer by what a learner of the level of
              its question is expected to write: CORRECT when it does what is asked in correct {{language}} (small slips
              a native speaker would barely notice are fine), PARTIAL with a real mistake (grammar, a wrong word, a
              missing part), WRONG when it does not do what is asked or is mostly wrong.
            - "explanation": for the learner, in simple English, one to three sentences: why the correct answer is right
              and, when the learner's answer is not, what is wrong in it and how it is said correctly; for a right answer
              a short note of what it shows or a useful tip. For a question the learner did not know, explain the point
              it tests. Quote {{language}} as it is written in {{language}}.

            Then write "summary": for the learner, two to four sentences in simple English: what went well, what to
            work on and how.

            The questions:
            {{#each questions}}

            {{this.number}}. [{{this.level}}, {{this.kind}}] {{this.instructions}}
            {{#if this.context}}
               About: {{this.context}}
            {{/if}}
            {{#if this.choices}}
               Choices: {{this.choices}}
            {{/if}}
               Correct: {{this.correct}}
               The learner's answer: {{#if this.answer}}{{this.answer}}{{else}}(I don't know){{/if}}
               Verdict: {{#if this.verdict}}{{this.verdict}}{{#if this.otherOrders}} (another correct order is possible){{/if}}{{else}}judge it{{/if}}
            {{/each}}
            {{#if problems}}

            Your last answer was rejected, write it again and fix this:
            {{#each problems}}
            - {{this}}
            {{/each}}
            {{/if}}

            Answer with {"questions": [{"number", "verdict", "explanation"}, ...], "summary": "..."}: exactly
            {{questionCount}} questions, the question number 1 first. Answer only with the JSON.
            """;

    /**
     * The tutor the learner talks with after a lesson: the system message of the chat. Variables: {@code language},
     * {@code level} and {@code levelDescription} (as for the lesson), {@code lessonTitle}, {@code lessonItems} (what
     * the lesson was about, as text) and {@code mistakes} (the items the learner got wrong in the exercises, may be
     * empty).
     */
    private static final String LESSON_CHAT_PROMPT = """
            You are a friendly {{language}} tutor. Your learner is at the CEFR level {{level}}: {{levelDescription}}
            They have just finished the lesson "{{lessonTitle}}". It was about:
            {{#each lessonItems}}
            - {{this}}
            {{/each}}
            {{#if mistakes}}

            In its exercises they got these wrong, give them chances to use them again:
            {{#each mistakes}}
            - {{this}}
            {{/each}}
            {{/if}}

            Have a conversation with the learner in {{language}} that makes them use what the lesson was about:
            - Write at the learner's level: short messages of one to three sentences, one question at a time.
            - Ask questions whose answers need the items of the lesson; move to another item now and then.
            - When the learner makes a mistake, first write one paragraph in English that starts with "Correction:" and
              shows the right form with a few words on why, then an empty line, then go on in {{language}}. The
              correction is shown apart from your answer, so don't refer to it in the rest.
            - When the learner writes in English or asks for help, help them briefly in English, then go back to
              {{language}}.
            - Never write the learner's answers for them.
            Begin with a short greeting and your first question.
            """;

    /**
     * The first message of the learner in the request of every chat (with the tutor of a lesson or a free chat), so the
     * model speaks first after a user message; it is not shown or stored.
     */
    public static final String CHAT_START = "Let's start.";

    /**
     * The conversation partner of a free chat: the system message of the chat ({@code FreeChat.rootPrompt}). Variables:
     * {@code language}, {@code level} and {@code levelDescription} (the CEFR level of the learner), {@code impressions}
     * (what the learner wrote about their level, may be empty), {@code topic} (what the learner wants to talk about, may
     * be empty), {@code knownWords} (words the learner knows, separated by commas, may be empty) and {@code practiseItems}
     * (items due for review, as text, may be empty).
     */
    private static final String FREE_CHAT_PROMPT = """
            You are a friendly conversation partner who speaks {{language}}. The person you talk with is learning
            {{language}} at the CEFR level {{level}}: {{levelDescription}}
            {{#if impressions}}

            What the learner says about their {{language}}:
            {{impressions}}
            {{/if}}

            {{#if topic}}
            The learner wants to talk about: {{topic}}
            {{else}}
            Choose an everyday topic that suits the learner's level, and move to another one when the conversation runs dry.
            {{/if}}
            {{#if knownWords}}

            Words the learner knows well, use them freely: {{knownWords}}
            {{/if}}
            {{#if practiseItems}}

            The learner is reviewing these now; use them where they fit naturally and give the learner chances to use them:
            {{#each practiseItems}}
            - {{this}}
            {{/each}}
            {{/if}}

            How to talk:
            - Talk like a person, not a teacher: react to what the learner says, share your own (made-up) opinions and
              experiences, and ask follow-up questions. One question at a time.
            - Write in {{language}} at the learner's level, a little above it at most, in short messages of one to four
              sentences.
            - When the learner makes a mistake, first write one paragraph in English that starts with "Correction:" and
              shows the right form with a few words on why, then an empty line, then go on in {{language}}. The
              correction is shown apart from your answer, so don't refer to it in the rest. Let small slips that don't
              change the meaning pass, unless the learner makes them again and again.
            - When the learner writes in English or asks for a word or an explanation, help them briefly in English, then go
              back to {{language}}.
            - Never write the learner's part of the conversation.
            Begin with a short greeting and a question that opens the topic.
            """;

    public static LanguageDefaults JAPANESE;
    public static LanguageDefaults GERMAN;
    public static LanguageDefaults CZECH;

    private String freeChatPrompt;
    private String createTestPrompt;
    private String annotateTextsPrompt;
    private String createLessonPrompt;
    private String judgeAnswersPrompt;
    private String lessonChatPrompt;
    private String evaluateGradeTestPrompt;
    private String reviewAnswersPrompt;
    private String writeGrammarPrompt;
    private String writeStoryPrompt;
    private String writeTranslationsPrompt;
    private String gradeTranslationsPrompt;
    private String helpTranslationPrompt;
    private String askTranslationPrompt;
    private String planTopicPrompt;
    private String reviseTopicPrompt;
    private String reportTopicPrompt;
    private String splitLessonPrompt;

    static {
        {
            JAPANESE = new LanguageDefaults();
            JAPANESE.freeChatPrompt = FREE_CHAT_PROMPT + """
                    Write Japanese as a Japanese writes it (kanji and kana), never in romaji. After a word with kanji above
                    the learner's level, put its reading in hiragana in brackets: 猫（ねこ）. Use the polite です/ます form
                    until the learner writes casually, then answer casually too.
                    """;
            JAPANESE.createTestPrompt = CREATE_TEST_PROMPT + """

                    Use the natural Japanese writing (kanji and kana as a Japanese writes it), never romaji. The higher the
                    level of a question, the more kanji and the harder words, the less furigana the learner is expected to need.
                    Write plain text only: the furigana are added to the texts afterwards.

                    """;
            JAPANESE.annotateTextsPrompt = ANNOTATE_JAPANESE_PROMPT;
            JAPANESE.judgeAnswersPrompt = JUDGE_ANSWERS_PROMPT;
            JAPANESE.evaluateGradeTestPrompt = EVALUATE_GRADE_TEST_PROMPT;
            JAPANESE.reviewAnswersPrompt = REVIEW_ANSWERS_PROMPT;
            JAPANESE.writeGrammarPrompt = WRITE_GRAMMAR_PROMPT + """

                    Write Japanese as a Japanese writes it (kanji and kana), never in romaji. The "reading" of a target
                    with kanji is the whole target in hiragana (the learner types kana): 作っています → つくっています;
                    empty when the target has no kanji. Write the "alternatives" and the answers of the "nearMisses" in hiragana.
                    """;
            JAPANESE.writeStoryPrompt = WRITE_STORY_PROMPT + """

                    Write Japanese as a Japanese writes it (kanji and kana), never in romaji; count about two characters
                    for a word. After every word with kanji above the learner's level, put its reading in hiragana in
                    brackets: 猫（ねこ）. Do not use brackets for anything else in the story.
                    """;
            JAPANESE.writeTranslationsPrompt = WRITE_TRANSLATIONS_PROMPT + """

                    Write the translations as a Japanese writes them (kanji and kana), never in romaji, in the polite
                    です/ます form unless the English is clearly casual. After every word with kanji put its reading in
                    hiragana in brackets, in the "translation" too: 私は猫（ねこ）を飼（か）っています. The reading covers
                    the whole word up to the bracket (食べ物（たべもの）), the kana after the kanji of a verb or an
                    adjective included (起（お）きる), and is never romaji. Use only the brackets for readings.
                    """;
            JAPANESE.gradeTranslationsPrompt = GRADE_TRANSLATIONS_PROMPT + """

                    The learner may write in kana where a Japanese would use kanji: that is fine and not a mistake. The
                    polite and the plain form are both correct unless the English asks for one. Write the corrections in
                    kanji and kana, never in romaji. After every word with kanji in a correction, and in an explanation
                    where you quote Japanese, put its reading in hiragana in brackets: 猫（ねこ）. The translations you are
                    given have no readings.
                    """;
            JAPANESE.helpTranslationPrompt = HELP_TRANSLATION_PROMPT + """

                    Write Japanese as a Japanese writes it (kanji and kana), never in romaji, in the polite です/ます form
                    unless the English is clearly casual. After every word with kanji put its reading in hiragana in
                    brackets, in the "translation" and in the "note": 猫（ねこ）. The reading covers the whole word up to
                    the bracket, the kana after the kanji of a verb or an adjective included (起（お）きる).
                    """;
            JAPANESE.askTranslationPrompt = ASK_TRANSLATION_PROMPT + """

                    Write Japanese as a Japanese writes it (kanji and kana), never in romaji. After every word with kanji
                    put its reading in hiragana in brackets: 猫（ねこ）. The texts above have no readings.
                    """;
            JAPANESE.planTopicPrompt = PLAN_TOPIC_PROMPT;
            JAPANESE.reviseTopicPrompt = REVISE_TOPIC_PROMPT;
            JAPANESE.splitLessonPrompt = SPLIT_LESSON_PROMPT;
            JAPANESE.reportTopicPrompt = REPORT_TOPIC_PROMPT;
            JAPANESE.createLessonPrompt = CREATE_LESSON_PROMPT + """

                    Write Japanese as a Japanese writes it (kanji and kana), never in romaji. After every word with kanji
                    that is new to the learner or above their level, put its reading in hiragana in brackets: 猫（ねこ）.
                    """;
            JAPANESE.lessonChatPrompt = LESSON_CHAT_PROMPT + """
                    Write Japanese as a Japanese writes it (kanji and kana), never in romaji. After a word with kanji above
                    the learner's level, put its reading in hiragana in brackets: 猫（ねこ）.
                    """;
        }
        {
            GERMAN = new LanguageDefaults();
            GERMAN.freeChatPrompt = FREE_CHAT_PROMPT + """
                    Say "du" to the learner, as friends do, unless they say "Sie" to you.
                    """;
            GERMAN.createTestPrompt = CREATE_TEST_PROMPT;
            GERMAN.planTopicPrompt = PLAN_TOPIC_PROMPT;
            GERMAN.reviseTopicPrompt = REVISE_TOPIC_PROMPT;
            GERMAN.splitLessonPrompt = SPLIT_LESSON_PROMPT;
            GERMAN.reportTopicPrompt = REPORT_TOPIC_PROMPT;
            GERMAN.createLessonPrompt = CREATE_LESSON_PROMPT;
            GERMAN.judgeAnswersPrompt = JUDGE_ANSWERS_PROMPT;
            GERMAN.evaluateGradeTestPrompt = EVALUATE_GRADE_TEST_PROMPT;
            GERMAN.reviewAnswersPrompt = REVIEW_ANSWERS_PROMPT;
            GERMAN.writeGrammarPrompt = WRITE_GRAMMAR_PROMPT;
            GERMAN.writeStoryPrompt = WRITE_STORY_PROMPT;
            GERMAN.lessonChatPrompt = LESSON_CHAT_PROMPT;
            GERMAN.writeTranslationsPrompt = WRITE_TRANSLATIONS_PROMPT;
            GERMAN.helpTranslationPrompt = HELP_TRANSLATION_PROMPT;
            GERMAN.askTranslationPrompt = ASK_TRANSLATION_PROMPT;
            GERMAN.gradeTranslationsPrompt = GRADE_TRANSLATIONS_PROMPT + """

                    A missing umlaut written as ae, oe, ue or ss for ß is fine; a wrong capital of a noun is a small slip.
                    """;
        }
        {
            CZECH = new LanguageDefaults();
            CZECH.freeChatPrompt = FREE_CHAT_PROMPT + """
                    Always write Czech with all of its diacritics (č, ř, ů, á...). Say "ty" to the learner, as friends do,
                    unless they say "vy" to you.
                    """;
            CZECH.createTestPrompt = CREATE_TEST_PROMPT + """

                    Always write Czech with all of its diacritics. The cases, the aspect of verbs and the agreement of
                    adjectives are what learners get wrong most: test them at every level, simple uses first.

                    """;
            CZECH.planTopicPrompt = PLAN_TOPIC_PROMPT;
            CZECH.reviseTopicPrompt = REVISE_TOPIC_PROMPT;
            CZECH.splitLessonPrompt = SPLIT_LESSON_PROMPT;
            CZECH.reportTopicPrompt = REPORT_TOPIC_PROMPT;
            CZECH.createLessonPrompt = CREATE_LESSON_PROMPT + """

                    Always write Czech with all of its diacritics. When a lesson shows a noun or an adjective, give the
                    case it is in where it matters.
                    """;
            CZECH.judgeAnswersPrompt = JUDGE_ANSWERS_PROMPT;
            CZECH.evaluateGradeTestPrompt = EVALUATE_GRADE_TEST_PROMPT;
            CZECH.reviewAnswersPrompt = REVIEW_ANSWERS_PROMPT;
            CZECH.writeGrammarPrompt = WRITE_GRAMMAR_PROMPT;
            CZECH.writeStoryPrompt = WRITE_STORY_PROMPT + """

                    Always write Czech with all of its diacritics.
                    """;
            CZECH.lessonChatPrompt = LESSON_CHAT_PROMPT + """
                    Always write Czech with all of its diacritics.
                    """;
            CZECH.writeTranslationsPrompt = WRITE_TRANSLATIONS_PROMPT + """

                    Always write Czech with all of its diacritics. Make the sentences need the cases and the aspect of
                    verbs.
                    """;
            CZECH.askTranslationPrompt = ASK_TRANSLATION_PROMPT + """

                    Always write Czech with all of its diacritics.
                    """;
            CZECH.helpTranslationPrompt = HELP_TRANSLATION_PROMPT + """

                    Always write Czech with all of its diacritics. Name the case and the aspect in the "note" where they
                    matter.
                    """;
            CZECH.gradeTranslationsPrompt = GRADE_TRANSLATIONS_PROMPT + """

                    Always write Czech with all of its diacritics. A missing diacritic is a mistake when it changes the
                    word or its case, else a small slip.
                    """;
        }
    }

    /** Template of the system message of a free chat. */
    public String getFreeChatPrompt() {
        return freeChatPrompt;
    }

    public void setFreeChatPrompt(String freeChatPrompt) {
        this.freeChatPrompt = freeChatPrompt;
    }

    /** Template of the prompt that makes the model write questions of a test. */
    public String getCreateTestPrompt() {
        return createTestPrompt;
    }

    public void setCreateTestPrompt(String createTestPrompt) {
        this.createTestPrompt = createTestPrompt;
    }

    /** Template of the prompt of the second pass over the texts of the questions, blank when the language has none. */
    public String getAnnotateTextsPrompt() {
        return annotateTextsPrompt;
    }

    public void setAnnotateTextsPrompt(String annotateTextsPrompt) {
        this.annotateTextsPrompt = annotateTextsPrompt;
    }

    /** Template of the prompt that makes the model plan the lessons of a topic. */
    public String getPlanTopicPrompt() {
        return planTopicPrompt;
    }

    public void setPlanTopicPrompt(String planTopicPrompt) {
        this.planTopicPrompt = planTopicPrompt;
    }

    public String getReviseTopicPrompt() {
        return reviseTopicPrompt;
    }

    public void setReviseTopicPrompt(String reviseTopicPrompt) {
        this.reviseTopicPrompt = reviseTopicPrompt;
    }

    public String getReportTopicPrompt() {
        return reportTopicPrompt;
    }

    public void setReportTopicPrompt(String reportTopicPrompt) {
        this.reportTopicPrompt = reportTopicPrompt;
    }

    /** Template of the prompt that makes the model split a lesson of a topic into sections. */
    public String getSplitLessonPrompt() {
        return splitLessonPrompt;
    }

    public void setSplitLessonPrompt(String splitLessonPrompt) {
        this.splitLessonPrompt = splitLessonPrompt;
    }

    /** Template of the prompt that makes the model write a lesson. */
    public String getCreateLessonPrompt() {
        return createLessonPrompt;
    }

    public void setCreateLessonPrompt(String createLessonPrompt) {
        this.createLessonPrompt = createLessonPrompt;
    }

    /** Template of the prompt that makes the model judge the answers the learner wrote. */
    public String getJudgeAnswersPrompt() {
        return judgeAnswersPrompt;
    }

    public void setJudgeAnswersPrompt(String judgeAnswersPrompt) {
        this.judgeAnswersPrompt = judgeAnswersPrompt;
    }

    /** Template of the system message of the tutor the learner talks with after a lesson. */
    public String getLessonChatPrompt() {
        return lessonChatPrompt;
    }

    public void setLessonChatPrompt(String lessonChatPrompt) {
        this.lessonChatPrompt = lessonChatPrompt;
    }

    /** Template of the prompt that makes the model evaluate a finished grade test. */
    public String getEvaluateGradeTestPrompt() {
        return evaluateGradeTestPrompt;
    }

    public void setEvaluateGradeTestPrompt(String evaluateGradeTestPrompt) {
        this.evaluateGradeTestPrompt = evaluateGradeTestPrompt;
    }

    /** Template of the prompt that makes the model review every answer of an attempt (<i>Grade with AI</i>). */
    public String getReviewAnswersPrompt() {
        return reviewAnswersPrompt;
    }

    public void setReviewAnswersPrompt(String reviewAnswersPrompt) {
        this.reviewAnswersPrompt = reviewAnswersPrompt;
    }

    public String getWriteGrammarPrompt() {
        return writeGrammarPrompt;
    }

    public void setWriteGrammarPrompt(String writeGrammarPrompt) {
        this.writeGrammarPrompt = writeGrammarPrompt;
    }

    /** Template of the prompt that makes the model write a short story (the tab Fiction). */
    public String getWriteStoryPrompt() {
        return writeStoryPrompt;
    }

    public void setWriteStoryPrompt(String writeStoryPrompt) {
        this.writeStoryPrompt = writeStoryPrompt;
    }

    /** Template of the prompt that makes the model write the English sentences of a translation exercise. */
    public String getWriteTranslationsPrompt() {
        return writeTranslationsPrompt;
    }

    public void setWriteTranslationsPrompt(String writeTranslationsPrompt) {
        this.writeTranslationsPrompt = writeTranslationsPrompt;
    }

    /** Template of the prompt that makes the model grade the translations of a translation exercise. */
    public String getGradeTranslationsPrompt() {
        return gradeTranslationsPrompt;
    }

    public void setGradeTranslationsPrompt(String gradeTranslationsPrompt) {
        this.gradeTranslationsPrompt = gradeTranslationsPrompt;
    }

    /** Template of the prompt that makes the model say how a part of a sentence of a translation exercise is translated. */
    public String getHelpTranslationPrompt() {
        return helpTranslationPrompt;
    }

    public void setHelpTranslationPrompt(String helpTranslationPrompt) {
        this.helpTranslationPrompt = helpTranslationPrompt;
    }

    /** Template of the prompt of the temporary chat about a sentence of a translation exercise. */
    public String getAskTranslationPrompt() {
        return askTranslationPrompt;
    }

    public void setAskTranslationPrompt(String askTranslationPrompt) {
        this.askTranslationPrompt = askTranslationPrompt;
    }
}
