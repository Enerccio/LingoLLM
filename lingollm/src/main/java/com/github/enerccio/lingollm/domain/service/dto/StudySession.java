package com.github.enerccio.lingollm.domain.service.dto;

import com.github.enerccio.lingollm.domain.collections.StudyGrade;
import com.github.enerccio.lingollm.domain.model.SrsEntity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * The queue of one study session of the Study tab: the cards in turn, each graded once ({@link #answer}). Only the
 * first answer of a card moves its SRS level. With {@code repeatFailed} a failed card comes back later in the session,
 * a random number of cards on, until it is answered with anything but fail; those answers move nothing (the level
 * stays failed). Every answer can be taken back, the newest first ({@link #undo}): the queue is as it was, and the
 * caller puts back the level the card had ({@link Undone#before()}).
 */
public class StudySession {

    /** The smallest and largest number of cards before a failed card comes again (fewer when fewer are left). */
    public static final int MIN_GAP = 2;
    public static final int MAX_GAP = 6;

    /** What an answer did; {@code before} is the state of the card's way before it. */
    public record Answer(SrsReview card, boolean graded, boolean again, SrsState before) {
    }

    /**
     * An answer taken back: the card (with its item as saved since) is the current one again; when {@code graded} its
     * level must be put back to {@code before}.
     */
    public record Undone(SrsReview card, boolean graded, StudyGrade grade, SrsState before) {
    }

    /** A card of the deck in the session; its item is swapped for the saved one ({@link #replace}). */
    private static final class Slot {
        SrsReview card;

        Slot(SrsReview card) {
            this.card = card;
        }
    }

    private record Step(Slot slot, List<Slot> queue, Set<Slot> repeated, List<Slot> failedSlots, int studied,
                        int failed, boolean graded, StudyGrade grade, SrsState before) {
    }

    private final List<Slot> slots = new ArrayList<>();
    private LinkedList<Slot> queue = new LinkedList<>();
    private Set<Slot> repeated = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Deque<Step> history = new ArrayDeque<>();
    // the cards whose first answer was fail, in the order they were answered
    private List<Slot> failedSlots = new ArrayList<>();
    private final boolean repeatFailed;
    private final Random random;
    private int studied;
    private int failed;

    public StudySession(List<SrsReview> cards, boolean repeatFailed, Random random) {
        for (SrsReview card : cards) {
            Slot slot = new Slot(card);
            slots.add(slot);
            queue.add(slot);
        }
        this.repeatFailed = repeatFailed;
        this.random = random;
    }

    /** The card to answer, {@code null} when the session is over. */
    public SrsReview current() {
        Slot slot = queue.peekFirst();
        return slot == null ? null : slot.card;
    }

    /** Whether the current card was failed before in this session (its answer moves nothing). */
    public boolean isRepeat() {
        Slot slot = queue.peekFirst();
        return slot != null && repeated.contains(slot);
    }

    public boolean isFinished() {
        return queue.isEmpty();
    }

    /** The cards still to answer, a failed one coming again counted once. */
    public int remaining() {
        return queue.size();
    }

    /** The cards answered for the first time. */
    public int getStudied() {
        return studied;
    }

    /** The cards whose first answer was fail. */
    public int getFailed() {
        return failed;
    }

    public boolean isRepeatFailed() {
        return repeatFailed;
    }

    /** The cards whose first answer was fail, in the order they were answered. */
    public List<SrsReview> failedCards() {
        return failedSlots.stream().map(slot -> slot.card).toList();
    }

    /** Whether there is an answer to take back. */
    public boolean canUndo() {
        return !history.isEmpty();
    }

    /**
     * Answers the current card. The caller moves the level when {@link Answer#graded()} (the first answer of the card).
     *
     * @return what happened; {@link Answer#again()} when the card comes again
     */
    public Answer answer(StudyGrade grade) {
        Slot slot = queue.peekFirst();
        if (slot == null) {
            throw new IllegalStateException("The session is over");
        }
        boolean first = !repeated.contains(slot);
        SrsState before = SrsState.of(slot.card);
        history.push(new Step(slot, new ArrayList<>(queue), copy(repeated), new ArrayList<>(failedSlots), studied,
                failed, first, grade, before));
        queue.pollFirst();
        if (first) {
            studied++;
            if (grade.isFail()) {
                failed++;
                failedSlots.add(slot);
            }
        }
        boolean again = repeatFailed && grade.isFail();
        if (again) {
            repeated.add(slot);
            int gap = Math.min(queue.size(), MIN_GAP + random.nextInt(MAX_GAP - MIN_GAP + 1));
            queue.add(gap, slot);
        }
        return new Answer(slot.card, first, again, before);
    }

    /**
     * Takes the newest answer back: the queue, the failed cards and the counts are as before it, its card is the
     * current one.
     *
     * @return the answer taken back
     */
    public Undone undo() {
        Step step = history.pop();
        queue = new LinkedList<>(step.queue());
        repeated = step.repeated();
        failedSlots = step.failedSlots();
        studied = step.studied();
        failed = step.failed();
        return new Undone(step.slot().card, step.graded(), step.grade(), step.before());
    }

    /**
     * The card was graded or its grade taken back ({@link com.github.enerccio.lingollm.domain.service.StudyService}):
     * a copy is swapped on its own card, an item on every card of it ({@link #replace(SrsEntity, SrsEntity)}).
     */
    public void replace(SrsReview card, SrsReview saved) {
        if (card.isCopy()) {
            // a copy is only on its own card
            for (Slot slot : slots) {
                if (slot.card.isCopy() && slot.card.copy().getUuid().equals(card.copy().getUuid())) {
                    slot.card = new SrsReview(slot.card.item(), slot.card.direction(), saved.copy());
                }
            }
            return;
        }
        replace(card.item(), saved.item());
    }

    /**
     * The item was saved as {@code saved}: every card of the session on the same item (both ways of a word, also in
     * the answers that can be taken back) gets it, so a default stored by the first grade is not stored twice. A copy
     * keeps its own progress.
     */
    public void replace(SrsEntity item, SrsEntity saved) {
        if (item == saved) {
            return;
        }
        for (Slot slot : slots) {
            if (slot.card.item() == item) {
                slot.card = new SrsReview(saved, slot.card.direction(), slot.card.copy());
            }
        }
    }

    private static Set<Slot> copy(Set<Slot> set) {
        Set<Slot> copy = Collections.newSetFromMap(new IdentityHashMap<>());
        copy.addAll(set);
        return copy;
    }

    /** Only for the tests: the queue in order. */
    public List<SrsReview> queue() {
        return queue.stream().map(slot -> slot.card).toList();
    }
}
