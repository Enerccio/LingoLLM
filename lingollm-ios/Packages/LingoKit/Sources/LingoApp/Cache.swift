import Foundation
import LingoClient

/// What the app read last, kept as JSON files in the caches folder, so studying works without a connection: the profiles, the
/// study overview of each profile and the sessions fetched (a card answered offline is taken out of its cached session).
public final class Cache: @unchecked Sendable {
    private let folder: URL
    private let lock = NSLock()

    public init(folder: URL) {
        self.folder = folder
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    }

    public static func standard() -> Cache {
        let caches = (try? FileManager.default.url(for: .cachesDirectory, in: .userDomainMask, appropriateFor: nil, create: true))
            ?? FileManager.default.temporaryDirectory
        return Cache(folder: caches.appendingPathComponent("lingollm"))
    }

    private func file(_ name: String) -> URL {
        let safe = name.map { $0.isLetter || $0.isNumber || $0 == "-" ? $0 : "_" }
        return folder.appendingPathComponent(String(safe) + ".json")
    }

    public func read<T: Decodable>(_ type: T.Type, _ name: String) -> T? {
        lock.withLock {
            guard let data = try? Data(contentsOf: file(name)) else { return nil }
            return try? JSONDecoder().decode(type, from: data)
        }
    }

    public func write<T: Encodable>(_ value: T, _ name: String) {
        lock.withLock {
            guard let data = try? JSONEncoder().encode(value) else { return }
            try? data.write(to: file(name), options: .atomic)
        }
    }

    public func clear() {
        lock.withLock {
            try? FileManager.default.removeItem(at: folder)
            try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        }
    }

    static func sessionName(profile: String, deck: String?, set: StudySet?) -> String {
        "session-\(profile)-\(deck ?? "all")" + (set.map { "-" + $0.rawValue } ?? "")
    }

    /// The card is answered: the cached session no longer has it (`back` puts it first again, after an undo).
    func updateSession(profile: String, deck: String?, set: StudySet?, removing card: StudyCard? = nil,
                       back: StudyCard? = nil) {
        let name = Self.sessionName(profile: profile, deck: deck, set: set)
        guard var session = read(StudySessionData.self, name) else { return }
        if let card { session.cards.removeAll { $0.id == card.id } }
        if let back, !session.cards.contains(where: { $0.id == back.id }) { session.cards.insert(back, at: 0) }
        write(session, name)
    }
}
