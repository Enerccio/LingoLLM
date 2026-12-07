import Foundation
import LingoClient
import Observation

/// The Study screen: All due cards and the decks of the profile, from the server or, offline, as they were read last.
@MainActor
@Observable
public final class StudyListModel {
    public private(set) var overview: StudyOverview?
    public private(set) var loading = false
    public private(set) var fromCache = false
    private let app: AppModel

    public init(app: AppModel) {
        self.app = app
    }

    public func load() async {
        guard let client = app.client, let profile = app.profile else { return }
        loading = true
        defer { loading = false }
        await app.sync()
        do {
            overview = try await client.studyOverview(profile.uuid)
            app.cache.write(overview, "overview-\(profile.uuid)")
            fromCache = false
        } catch {
            app.handle(error)
            overview = app.cache.read(StudyOverview.self, "overview-\(profile.uuid)")
            fromCache = overview != nil
        }
    }

    /// The session of the set of the batch: fetched (and kept for offline), else the one kept.
    public func session(_ batch: StudyBatch, _ set: StudySet) async -> StudySessionModel? {
        guard let client = app.client, let profile = app.profile else { return nil }
        let name = Cache.sessionName(profile: profile.uuid, deck: batch.deck, set: set)
        var data: StudySessionData?
        do {
            await app.sync()
            let fetched = try await client.studySession(profile.uuid, deck: batch.deck, set: set)
            app.cache.write(fetched, name)
            data = fetched
        } catch {
            app.handle(error)
            data = app.cache.read(StudySessionData.self, name)
            // the grades still waiting are not studied again
            let answered = Set(await app.outbox.pendingAnswers.filter { $0.profile == profile.uuid }.map(\.card))
            data?.cards.removeAll { answered.contains($0.id) }
        }
        guard let data, !data.cards.isEmpty else { return nil }
        return StudySessionModel(app: app, profile: profile.uuid, data: data)
    }
}

/// One study session as `StudyDialog` runs it: a card shows its question, **Show answer** the rest, then a grade; a grammar point
/// with example sentences is a typed review (a sentence with the grammar blanked; a wrong answer can be typed once more).
@MainActor
@Observable
public final class StudySessionModel: Identifiable {
    /// The hints of a typed review, one more each level: 1 the words of the blank, 2 the translation, 3 also the clue.
    public static let hintLevels = 4
    public static let defaultHintLevel = 2

    public enum TypedMessage: Equatable {
        case right, retry, wrong(String), nearMiss(String?)
    }

    public nonisolated let id = UUID()
    public let name: String
    public let kanaInput: Bool
    public private(set) var session: StudySession
    public private(set) var answerShown = false
    /// The last answer, for the line under the card.
    public private(set) var lastText: String?
    public private(set) var sentence: GrammarSentence?
    public var typed = ""
    public var kanaOn: Bool
    public private(set) var message: TypedMessage?
    /// The grade a checked typed answer suggests; FAIL is given without asking.
    public private(set) var typedGrade: StudyGrade?
    public private(set) var hintLevel = defaultHintLevel

    private let app: AppModel
    private let profile: String
    private let deck: String?
    private let set: StudySet?
    private let romaji: RomajiKana?
    private var lastWrong: String?
    private var wasWrong = false
    private let pickSentence: (Int) -> Int

    public init(app: AppModel, profile: String, data: StudySessionData, pick: @escaping @Sendable (ClosedRange<Int>) -> Int = { Int.random(in: $0) }) {
        self.app = app
        self.profile = profile
        deck = data.deck
        set = data.set
        name = data.set.map { "\(data.name) · \($0.title)" } ?? data.name
        kanaInput = data.kanaInput && data.kanaTable != nil
        kanaOn = kanaInput
        romaji = data.kanaTable.map(RomajiKana.init(table:))
        session = StudySession(cards: data.cards, repeatFailed: data.repeatFailed, pick: pick)
        pickSentence = { count in pick(0...(count - 1)) }
        showCard()
    }

    public var current: StudyCard? { session.current }

    /// The typed text as kana while it is typed (kana input on).
    public func typing(_ text: String) {
        typed = kanaOn ? (romaji?.toKana(text, typing: true) ?? text) : text
    }

    private func showCard() {
        answerShown = false
        message = nil
        typedGrade = nil
        typed = ""
        lastWrong = nil
        wasWrong = false
        hintLevel = Self.defaultHintLevel
        if let sentences = session.current?.grammar?.sentences, !sentences.isEmpty {
            sentence = sentences[pickSentence(sentences.count)]
        } else {
            sentence = nil
        }
    }

    public func showAnswer() {
        guard session.current != nil, sentence == nil else { return }
        answerShown = true
    }

    public func nextHint() {
        hintLevel = (hintLevel + 1) % Self.hintLevels
    }

    /// Checks a typed answer: right shows the answer and the grades; a near miss nudges; a wrong one can be corrected; the same
    /// wrong answer checked again fails the card.
    public func check() {
        guard let sentence, !answerShown else { return }
        let answer = typed.trimmingCharacters(in: .whitespaces)
        guard !answer.isEmpty else { return }
        // romaji left at the end (a trailing n) is turned into kana now
        let converted = kanaOn ? (romaji?.toKana(answer, typing: false) ?? answer) : answer
        var verdict = AnswerCheck.check(answer, sentence: sentence)
        if verdict == .wrong, converted != answer {
            verdict = AnswerCheck.check(converted, sentence: sentence)
        }
        switch verdict {
        case .right:
            typedGrade = wasWrong ? .hard : .normal
            message = .right
            typed = converted
            answerShown = true
        case .nearMiss(let nudge):
            message = .nearMiss(nudge)
            lastWrong = nil
        case .wrong:
            if converted != lastWrong {
                lastWrong = converted
                wasWrong = true
                message = .retry
            } else {
                typedGrade = .fail
                message = .wrong(answer)
                answerShown = true
            }
        }
    }

    /// Grades the current card (its answer must be shown) and shows the next one.
    public func answer(_ grade: StudyGrade) async {
        guard answerShown, let card = session.current else { return }
        let answer = session.answer(grade)
        if answer.graded, let id = answer.answerId {
            lastText = "\(card.name): \(grade.label)"
            app.cache.updateSession(profile: profile, deck: deck, set: set, removing: card)
            showCard()
            await app.record(PendingAnswer(id: id, profile: profile, card: card.id, grade: grade))
        } else {
            lastText = "\(card.name): \(grade.label)"
            showCard()
        }
    }

    /// A checked typed review graded as suggested (Next).
    public func next() async {
        if let typedGrade { await answer(typedGrade) }
    }

    /// Takes the newest answer back; a grade that moved the level is taken back on the server too.
    public func undo() async {
        guard let undone = session.undo() else { return }
        lastText = "\(undone.card.name): \(undone.grade.label) taken back"
        showCard()
        if undone.graded, let id = undone.answerId {
            app.cache.updateSession(profile: profile, deck: deck, set: set, back: undone.card)
            await app.takeBack(answerId: id, card: undone.card)
        }
    }
}
