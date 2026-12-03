import Foundation

/// The grade of a studied card, as the Study tab has them.
public enum StudyGrade: String, Codable, CaseIterable, Sendable {
    case fail = "FAIL", hard = "HARD", normal = "NORMAL", easy = "EASY"

    public var label: String {
        switch self {
        case .fail: "Fail"
        case .hard: "Hard"
        case .normal: "Normal"
        case .easy: "Easy"
        }
    }

    public var isFail: Bool { self == .fail }
}

/// A grade not sent yet. Its `id` is the phone's: the server grades an id once, so a batch sent again does no harm.
public struct PendingAnswer: Codable, Hashable, Sendable {
    public var id: String
    public var profile: String
    public var card: String
    public var grade: StudyGrade
    public var answered: Date

    public init(id: String = UUID().uuidString, profile: String, card: String, grade: StudyGrade, answered: Date = Date()) {
        self.id = id
        self.profile = profile
        self.card = card
        self.grade = grade
        self.answered = answered
    }
}

/// What waits to be sent, in order: grades, and the undo of a grade that was sent already.
public enum OutboxEntry: Codable, Hashable, Sendable {
    case answer(PendingAnswer)
    case undo(profile: String, card: String, before: CardState)

    var profile: String {
        switch self {
        case .answer(let answer): answer.profile
        case .undo(let profile, _, _): profile
        }
    }
}

/// Where the outbox is kept between launches.
public protocol OutboxStorage: Sendable {
    func read() -> [OutboxEntry]
    func write(_ entries: [OutboxEntry])
}

public final class MemoryOutboxStorage: OutboxStorage, @unchecked Sendable {
    private let lock = NSLock()
    private var entries: [OutboxEntry]

    public init(_ entries: [OutboxEntry] = []) { self.entries = entries }

    public func read() -> [OutboxEntry] { lock.withLock { entries } }
    public func write(_ entries: [OutboxEntry]) { lock.withLock { self.entries = entries } }
}

/// The outbox as a JSON file (in Application Support).
public final class FileOutboxStorage: OutboxStorage, @unchecked Sendable {
    private let file: URL

    public init(file: URL) { self.file = file }

    public static func standard() -> FileOutboxStorage {
        let folder = (try? FileManager.default.url(for: .applicationSupportDirectory, in: .userDomainMask, appropriateFor: nil,
                                                   create: true)) ?? FileManager.default.temporaryDirectory
        return FileOutboxStorage(file: folder.appendingPathComponent("outbox.json"))
    }

    public func read() -> [OutboxEntry] {
        guard let data = try? Data(contentsOf: file) else { return [] }
        return (try? JSONDecoder().decode([OutboxEntry].self, from: data)) ?? []
    }

    public func write(_ entries: [OutboxEntry]) {
        guard let data = try? JSONEncoder().encode(entries) else { return }
        try? data.write(to: file, options: .atomic)
    }
}

/// The answers given on the phone that the server has not got yet: kept on disk and sent in order when there is a connection,
/// so studying works offline (the schedule of a card starts when its grade arrives).
public actor Outbox {
    private let storage: OutboxStorage
    private var entries: [OutboxEntry]
    private var flushing = false

    public init(storage: OutboxStorage) {
        self.storage = storage
        entries = storage.read()
    }

    public var count: Int { entries.count }

    public var pendingAnswers: [PendingAnswer] {
        entries.compactMap { if case .answer(let answer) = $0 { answer } else { nil } }
    }

    public func add(_ answer: PendingAnswer) {
        entries.append(.answer(answer))
        storage.write(entries)
    }

    /// Takes a grade back: one still waiting is just dropped; one sent already gets an undo sent after it.
    public func takeBack(answerId: String, profile: String, card: String, before: CardState) {
        if let index = entries.firstIndex(where: { if case .answer(let answer) = $0 { answer.id == answerId } else { false } }) {
            entries.remove(at: index)
        } else {
            entries.append(.undo(profile: profile, card: card, before: before))
        }
        storage.write(entries)
    }

    /// Sends what waits, in order (grades in batches); stops at the first failure and keeps the rest. Returns how many entries went.
    @discardableResult
    public func flush(with client: LingoClient) async throws -> Int {
        guard !flushing else { return 0 }
        flushing = true
        defer { flushing = false }
        var sent = 0
        while let first = entries.first {
            switch first {
            case .answer(let answer):
                // the grades of one profile that come one after another, at most 200 in a call
                var batch: [PendingAnswer] = []
                for entry in entries {
                    guard case .answer(let next) = entry, next.profile == answer.profile, batch.count < 200 else { break }
                    batch.append(next)
                }
                do {
                    _ = try await client.sendAnswers(answer.profile, batch)
                } catch let error as ServerError where error.status == 404 {
                    // the profile is gone: its answers can never be graded
                }
                let ids = Set(batch.map(\.id))
                entries.removeAll { if case .answer(let a) = $0 { ids.contains(a.id) } else { false } }
                sent += batch.count
            case .undo(let profile, let card, let before):
                do {
                    try await client.undo(profile, card: card, before: before)
                } catch let error as ServerError where error.status == 404 || error.status == 400 {
                    // the card is gone or the state is not one: nothing to take back
                }
                entries.removeFirst()
                sent += 1
            }
            storage.write(entries)
        }
        return sent
    }
}
