package com.github.enerccio.lingollm.domain.service.dto;

/**
 * One step of a topic, as the learner goes through it: reading a section of a lesson, doing the exercises of the
 * section, waiting for the next lesson to be written, or the end of the topic.
 *
 * @param kind    what the step is
 * @param lesson  the index of the lesson in the plan of the topic; for {@link Kind#DONE} the number of lessons
 * @param section the index of the section in the lesson, 0 for {@link Kind#WAITING} and {@link Kind#DONE}
 */
public record TopicStep(Kind kind, int lesson, int section) {

    public enum Kind {
        /** Reading a section of a lesson. */
        PART,
        /** The exercises of a section: the questions about its items. */
        EXERCISES,
        /** The lesson is not written yet. */
        WAITING,
        /** Every lesson is done. */
        DONE
    }
}
