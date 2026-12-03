import Foundation

/// The queue of one study session, as the server's `StudySession` keeps it: the cards in turn, each graded once. Only the first
/// answer of a card moves its level. With `repeatFailed` a failed card comes back later in the session, a random number of cards
/// on, until it is answered with anything but fail; those answers move nothing. Every answer can be taken back, the newest first.
public struct StudySession: Sendable {
    /// The smallest and largest number of cards before a failed card comes again (fewer when fewer are left).
    public static let minGap = 2
    public static let maxGap = 6

    /// What an answer did: `graded` for the first answer of the card (send it), `again` when the card comes back.
    public struct Answer: Sendable, Equatable {
        public let card: StudyCard
        public let graded: Bool
        public let again: Bool
        public let grade: StudyGrade
        /// The id the grade was sent with, when it was graded.
        public let answerId: String?
    }

    private struct Step: Sendable {
        let index: Int
        let queue: [Int]
        let repeated: Set<Int>
        let failedCards: [Int]
        let studied: Int
        let failed: Int
        let answer: Answer
    }

    public let cards: [StudyCard]
    public let repeatFailed: Bool
    private var queue: [Int]
    private var repeated: Set<Int> = []
    private var history: [Step] = []
    private var failedCards: [Int] = []
    public private(set) var studied = 0
    public private(set) var failed = 0
    private let pick: @Sendable (ClosedRange<Int>) -> Int

    /// - Parameter pick: a number of the range (random; the tests give their own)
    public init(cards: [StudyCard], repeatFailed: Bool,
                pick: @escaping @Sendable (ClosedRange<Int>) -> Int = { Int.random(in: $0) }) {
        self.cards = cards
        self.repeatFailed = repeatFailed
        queue = Array(cards.indices)
        self.pick = pick
    }

    /// The card to answer, nil when the session is over.
    public var current: StudyCard? { queue.first.map { cards[$0] } }

    /// Whether the current card was failed before in this session (its answer moves nothing).
    public var isRepeat: Bool { queue.first.map { repeated.contains($0) } ?? false }

    public var isFinished: Bool { queue.isEmpty }

    /// The cards still to answer, a failed one coming again counted once.
    public var remaining: Int { queue.count }

    public var canUndo: Bool { !history.isEmpty }

    /// The cards whose first answer was fail, in the order they were answered.
    public var failedList: [StudyCard] { failedCards.map { cards[$0] } }

    /// Answers the current card; a graded answer gets an id for the server.
    @discardableResult
    public mutating func answer(_ grade: StudyGrade) -> Answer {
        precondition(!queue.isEmpty, "The session is over")
        let index = queue[0]
        let first = !repeated.contains(index)
        let again = repeatFailed && grade.isFail
        let answer = Answer(card: cards[index], graded: first, again: again, grade: grade,
                            answerId: first ? UUID().uuidString : nil)
        history.append(Step(index: index, queue: queue, repeated: repeated, failedCards: failedCards, studied: studied,
                            failed: failed, answer: answer))
        queue.removeFirst()
        if first {
            studied += 1
            if grade.isFail {
                failed += 1
                failedCards.append(index)
            }
        }
        if again {
            repeated.insert(index)
            let gap = min(queue.count, pick(Self.minGap...Self.maxGap))
            queue.insert(index, at: gap)
        }
        return answer
    }

    /// Takes the newest answer back: the queue and the counts are as before it, its card is the current one again.
    @discardableResult
    public mutating func undo() -> Answer? {
        guard let step = history.popLast() else { return nil }
        queue = step.queue
        repeated = step.repeated
        failedCards = step.failedCards
        studied = step.studied
        failed = step.failed
        return step.answer
    }

    /// Only for the tests: the cards in the order they come.
    public var queued: [StudyCard] { queue.map { cards[$0] } }
}
