import Foundation
import XCTest
@testable import LingoApp
@testable import LingoClient

final class SilentHTTP: HTTPTransport, @unchecked Sendable {
    private let lock = NSLock()
    private var bodies: [String] = []

    var sent: [String] { lock.withLock { bodies } }

    func send(_ request: URLRequest) async throws -> (Data, HTTPURLResponse) {
        lock.withLock { bodies.append(request.url!.path + " " + (request.httpBody.map { String(decoding: $0, as: UTF8.self) } ?? "")) }
        let response = HTTPURLResponse(url: request.url!, statusCode: 200, httpVersion: nil, headerFields: nil)!
        if request.url!.path.hasSuffix("/study/answers") { return (Data(#"{"answers":[]}"#.utf8), response) }
        if request.url!.path.hasSuffix("/languages") { return (Data(#"[{"uuid":"p1","template":"JAPANESE"}]"#.utf8), response) }
        return (Data("{}".utf8), response)
    }
}

@MainActor
final class StudySessionModelTests: XCTestCase {
    private func app(_ http: SilentHTTP) async -> AppModel {
        let server = "https://lingo.example.com"
        let defaults = UserDefaults(suiteName: "lingollm-tests-\(UUID().uuidString)")!
        defaults.set(server, forKey: AppModel.serverKey)
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let app = AppModel(store: MemoryCredentialStore(Credentials(token: "k", server: server)), transport: http,
                           defaults: defaults, cache: Cache(folder: folder), outbox: Outbox(storage: MemoryOutboxStorage()))
        await app.launch()
        return app
    }

    private let sentence = GrammarSentence(
        sentence: "雨が降っている。",
        segments: [.init(text: "雨が降っ", blank: false), .init(text: "ている", blank: true), .init(text: "。", blank: false)],
        answer: "ている", translation: ["It is ", "raining", "."])

    func testATypedReviewForgivesOneWrongAnswerAndSendsTheGrade() async throws {
        let http = SilentHTTP()
        let app = await app(http)
        XCTAssertEqual(app.phase, .ready)
        XCTAssertEqual(app.profile?.uuid, "p1")
        let grammar = StudyCard(id: "g", type: "GRAMMAR", front: ["ている"], back: ["-ing"],
                                grammar: GrammarInfo(name: "ている", meaning: "-ing", sentences: [sentence]))
        let data = StudySessionData(name: "All due cards", repeatFailed: true, kanaInput: true,
                                    kanaTable: ["te": "て", "i": "い", "ru": "る", "ta": "た"], cards: [grammar])
        let model = StudySessionModel(app: app, profile: "p1", data: data, pick: { $0.lowerBound })
        XCTAssertEqual(model.sentence, sentence)
        XCTAssertEqual(model.hintLevel, StudySessionModel.defaultHintLevel)

        model.typing("ta")
        XCTAssertEqual(model.typed, "た")
        model.check()
        XCTAssertEqual(model.message, .retry)
        XCTAssertFalse(model.answerShown)

        model.typing("teiru")
        XCTAssertEqual(model.typed, "ている")
        model.check()
        XCTAssertEqual(model.message, .right)
        XCTAssertEqual(model.typedGrade, .hard)
        XCTAssertTrue(model.answerShown)

        await model.answer(.hard)
        XCTAssertTrue(model.session.isFinished)
        XCTAssertTrue(http.sent.contains { $0.contains("/study/answers") && $0.contains("\"grade\":\"HARD\"") })
        XCTAssertEqual(app.pending, 0)
    }

    func testTheSameWrongAnswerTwiceFails() async throws {
        let app = await app(SilentHTTP())
        let grammar = StudyCard(id: "g", type: "GRAMMAR", front: ["ている"], back: [],
                                grammar: GrammarInfo(name: "ている", sentences: [sentence]))
        let model = StudySessionModel(app: app, profile: "p1", data: StudySessionData(name: "x", repeatFailed: false, cards: [grammar]))
        model.typing("た")
        model.check()
        model.check()
        XCTAssertEqual(model.message, .wrong("た"))
        XCTAssertEqual(model.typedGrade, .fail)
    }

    func testAPairingLinkIsRead() {
        let link = URL(string: "lingollm://pair?server=https%3A%2F%2Flingo.example.com&offer=abc-1_2")!
        let pairing = AppModel.pairing(from: link)
        XCTAssertEqual(pairing?.0.absoluteString, "https://lingo.example.com")
        XCTAssertEqual(pairing?.1, "abc-1_2")
        XCTAssertNil(AppModel.pairing(from: URL(string: "lingollm://pair?server=lingo.example.com&offer=x")!))
        XCTAssertNil(AppModel.pairing(from: URL(string: "joi://pair?server=https%3A%2F%2Fx&offer=x")!))
    }

    func testMarkdownIsCutIntoBlocks() {
        let blocks = MarkdownView.blocks("# Title\n\nSome **bold**\ntext\n\n- one\n1. two\n> quote")
        XCTAssertEqual(blocks, [.heading(1, "Title"), .paragraph("Some **bold** text"), .bullet("one"),
                                .numbered("1", "two"), .quote("quote")])
    }
}
