package com.github.enerccio.lingollm.domain.service.dto;

/**
 * One step of a topic, as the learner goes through it: reading a section of a lesson, doing the exercises of the
 * section, reviewing earlier items and translating sentences after a lesson, waiting for the next lesson to be written,
 * or the end of the topic.
 *
 * @param kind    what the step is
 * @param lesson  the index of the lesson in the plan of the topic; for {@link Kind#DONE} the number of lessons
 * @param section the index of the section in the lesson, 0 for the other kinds
 */
public record TopicStep(Kind kind, int lesson, int section) {

    public enum Kind {
        /** Reading a section of a lesson. */
        PART,
        /** The exercises of a section: the questions about its items. */
        EXERCISES,
        /** After a lesson: the due cards of earlier lessons and topics, a few. */
        REVIEW,
        /** After a lesson: a few sentences about it to translate. */
        TRANSLATE,
        /** The lesson is not written yet. */
        WAITING,
        /** Every lesson is done. */
        DONE
    }
}
