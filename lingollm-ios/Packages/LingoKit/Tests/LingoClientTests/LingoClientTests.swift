import Foundation
import XCTest
@testable import LingoClient

/// A server that answers by a closure and records the calls.
final class FakeHTTP: HTTPTransport, @unchecked Sendable {
    private let lock = NSLock()
    private var recorded: [URLRequest] = []
    private let answer: @Sendable (URLRequest) throws -> (Int, String)

    init(_ answer: @escaping @Sendable (URLRequest) throws -> (Int, String)) {
        self.answer = answer
    }

    var requests: [URLRequest] { lock.withLock { recorded } }

    func send(_ request: URLRequest) async throws -> (Data, HTTPURLResponse) {
        lock.withLock { recorded.append(request) }
        let (status, body) = try answer(request)
        let response = HTTPURLResponse(url: request.url!, statusCode: status, httpVersion: nil, headerFields: nil)!
        return (Data(body.utf8), response)
    }
}

func bodyText(_ request: URLRequest) -> String {
    request.httpBody.map { String(decoding: $0, as: UTF8.self) } ?? ""
}

final class StudySessionTests: XCTestCase {
    private func cards(_ names: String...) -> [StudyCard] {
        names.map { StudyCard(id: $0, front: [$0], back: [$0 + "!"]) }
    }

    func testAFailedCardComesAgainAndOnlyTheFirstAnswerIsGraded() {
        var session = StudySession(cards: cards("a", "b", "c", "d"), repeatFailed: true, pick: { $0.lowerBound })
        let first = session.answer(.fail)
        XCTAssertTrue(first.graded)
        XCTAssertTrue(first.again)
        XCTAssertNotNil(first.answerId)
        XCTAssertEqual(session.queued.map(\.id), ["b", "c", "a", "d"])
        session.answer(.normal)
        session.answer(.normal)
        XCTAssertTrue(session.isRepeat)
        let again = session.answer(.normal)
        XCTAssertFalse(again.graded)
        XCTAssertNil(again.answerId)
        session.answer(.easy)
        XCTAssertTrue(session.isFinished)
        XCTAssertEqual(session.studied, 4)
        XCTAssertEqual(session.failed, 1)
        XCTAssertEqual(session.failedList.map(\.id), ["a"])
    }

    func testUndoPutsTheQueueAndCountsBack() {
        var session = StudySession(cards: cards("a", "b"), repeatFailed: false)
        session.answer(.fail)
        XCTAssertEqual(session.queued.map(\.id), ["b"])
        let undone = session.undo()
        XCTAssertEqual(undone?.card.id, "a")
        XCTAssertEqual(session.current?.id, "a")
        XCTAssertEqual(session.failed, 0)
        XCTAssertEqual(session.studied, 0)
        XCTAssertFalse(session.canUndo)
    }
}

final class StudySetTests: XCTestCase {
    func testABatchReadsItsSetsAndTheNamesOfAnOlderServer() throws {
        let batch = try JSONDecoder().decode(StudyBatch.self, from: Data(
            #"{"deck":"d1","name":"Mine","cards":9,"review":3,"learn":2,"due":3,"new":2}"#.utf8))
        XCTAssertEqual(batch.count(.review), 3)
        XCTAssertEqual(batch.count(.learn), 2)
        XCTAssertEqual(batch.total, 5)
        let older = try JSONDecoder().decode(StudyBatch.self, from: Data(
            #"{"deck":null,"name":"All due cards","cards":4,"due":1,"new":3}"#.utf8))
        XCTAssertEqual(older.review, 1)
        XCTAssertEqual(older.learn, 3)
        let again = try JSONDecoder().decode(StudyBatch.self, from: JSONEncoder().encode(batch))
        XCTAssertEqual(again, batch)
    }

    func testASessionAsksForItsSet() async throws {
        let http = FakeHTTP { request in
            (200, #"{"deck":"d1","set":"learn","name":"Mine","repeatFailed":true,"kanaInput":false,"cards":[]}"#)
        }
        let store = MemoryCredentialStore()
        let server = URL(string: "https://lingo.example.com")!
        store.save(Credentials(token: "t", server: server.absoluteString))
        let client = LingoClient(server: server, store: store, transport: http)
        let session = try await client.studySession("p1", deck: "d1", set: .learn)
        XCTAssertEqual(session.set, .learn)
        XCTAssertEqual(http.requests.first?.url?.query, "deck=d1&set=learn")
    }
}

final class AnswerCheckTests: XCTestCase {
    private let raining = GrammarSentence(
        sentence: "雨が降っている。", segments: [.init(text: "雨が降っ", blank: false), .init(text: "ている", blank: true),
                                          .init(text: "。", blank: false)],
        answer: "ている", reading: nil, nearMisses: [.init(answer: "てる", nudge: "Not the casual one")])

    func testTheTargetIsRightWithWidthCaseAndPunctuationIgnored() {
        XCTAssertEqual(AnswerCheck.check(" ている。", sentence: raining), .right)
        XCTAssertEqual(AnswerCheck.check("てる", sentence: raining), .nearMiss(nudge: "Not the casual one"))
        XCTAssertEqual(AnswerCheck.check("た", sentence: raining), .wrong)
        let split = GrammarSentence(sentence: "Ich bleibe, weil ich krank bin.", segments: [], answer: "weil bin",
                                    alternatives: ["Weil … war"])
        XCTAssertEqual(AnswerCheck.check("Weil  BIN", sentence: split), .right)
        XCTAssertEqual(AnswerCheck.check("weilbin", sentence: split), .right)
        XCTAssertEqual(AnswerCheck.check("weil war", sentence: split), .right)
        XCTAssertEqual(AnswerCheck.check("ＷＥＩＬ　ｂｉｎ", sentence: split), .right)
    }
}

final class RomajiKanaTests: XCTestCase {
    private let kana = RomajiKana(table: [
        "a": "あ", "i": "い", "u": "う", "e": "え", "o": "お", "ka": "か", "ki": "き", "ko": "こ", "chi": "ち", "ni": "に",
        "ha": "は", "te": "て", "ru": "る", "to": "と", "kyo": "きょ", "-": "ー", ".": "。", "tsu": "つ", "ta": "た",
        "de": "で", "su": "す", "ma": "ま", "cha": "ちゃ",
    ])

    func testRomajiTurnsIntoKanaAsTheServerDoes() {
        XCTAssertEqual(kana.toKana("konnichiha", typing: false), "こんにちは")
        XCTAssertEqual(kana.toKana("kitte", typing: false), "きって")
        XCTAssertEqual(kana.toKana("kyoto", typing: false), "きょと")
        XCTAssertEqual(kana.toKana("Tokyo desu", typing: false), "Tokyo です")
        XCTAssertEqual(kana.toKana("kan", typing: true), "かn")
        XCTAssertEqual(kana.toKana("kan", typing: false), "かん")
        XCTAssertEqual(kana.toKana("matcha", typing: false), "まっちゃ")
    }
}

final class RichTextTests: XCTestCase {
    func testAnnotationsCutTheTextIntoRunsByUTF16() {
        let text = RichText(text: "🙂日本語です", annotations: [.init(start: 2, end: 4, value: "にほん")])
        let runs = text.runs
        XCTAssertEqual(runs.map(\.text), ["🙂", "日本", "語です"])
        XCTAssertEqual(runs.map(\.reading), [nil, "にほん", nil])
    }
}

final class ClientTests: XCTestCase {
    private let server = URL(string: "https://lingo.example.com")!

    func testPairingKeepsTheTokensAndRefreshesThemOnce() async throws {
        let refreshes = Counter()
        let http = FakeHTTP { request in
            switch request.url!.path {
            case "/oauth/device_authorization":
                return (200, #"{"device_code":"dc","user_code":"ABCD-EFGH","verification_uri":"https://x/","verification_uri_complete":"https://x/?device=ABCD","expires_in":600,"interval":1}"#)
            case "/oauth/token":
                if bodyText(request).contains("refresh_token=r1") {
                    refreshes.add()
                    return (200, #"{"access_token":"a2","token_type":"Bearer","expires_in":3600,"refresh_token":"r2"}"#)
                }
                return (200, #"{"access_token":"a1","token_type":"Bearer","expires_in":3600,"refresh_token":"r1"}"#)
            case "/api/v1/languages":
                if request.value(forHTTPHeaderField: "Authorization") == "Bearer a1" { return (401, #"{"error":"expired"}"#) }
                return (200, #"[{"uuid":"p1","template":"JAPANESE","name":"日本語"}]"#)
            default:
                return (404, #"{"error":"no"}"#)
            }
        }
        let store = MemoryCredentialStore()
        let client = LingoClient(server: server, store: store, transport: http)
        let code = try await client.startPairing()
        XCTAssertEqual(code.userCode, "ABCD-EFGH")
        let approved = try await client.pollPairing(code)
        XCTAssertTrue(approved)
        XCTAssertEqual(store.load().refreshToken, "r1")
        let signedIn = await client.signedIn
        XCTAssertTrue(signedIn)

        // a 401 makes a new pair, once
        let profiles = try await client.profiles()
        XCTAssertEqual(profiles.map(\.title), ["日本語"])
        XCTAssertEqual(refreshes.value, 1)
        XCTAssertEqual(store.load().accessToken, "a2")

        // another server never gets the credentials
        let other = LingoClient(server: URL(string: "https://other.example.com")!, store: store, transport: http)
        let otherSignedIn = await other.signedIn
        XCTAssertFalse(otherSignedIn)
    }

    func testTheOutboxSendsGradesInOrderAndKeepsThemOffline() async throws {
        let offline = Flag()
        let http = FakeHTTP { request in
            if offline.value { throw URLError(.notConnectedToInternet) }
            if request.url!.path.hasSuffix("/study/answers") {
                return (200, #"{"answers":[{"id":"x","status":"graded"}]}"#)
            }
            if request.url!.path.hasSuffix("/study/undo") {
                return (200, #"{"card":"c1","level":"NONE"}"#)
            }
            return (404, "{}")
        }
        let client = LingoClient(server: server, store: MemoryCredentialStore(Credentials(token: "k", server: server.absoluteString)),
                                 transport: http)
        let storage = MemoryOutboxStorage()
        let outbox = Outbox(storage: storage)
        await outbox.add(PendingAnswer(id: "a1", profile: "p1", card: "c1", grade: .normal))
        await outbox.add(PendingAnswer(id: "a2", profile: "p1", card: "c2", grade: .fail))
        // a grade still waiting is just dropped
        await outbox.takeBack(answerId: "a2", profile: "p1", card: "c2", before: CardState(level: "NONE"))
        offline.value = true
        do {
            try await outbox.flush(with: client)
            XCTFail("offline")
        } catch {
            XCTAssertTrue(error.isOffline)
        }
        let waiting = await outbox.count
        XCTAssertEqual(waiting, 1)
        XCTAssertEqual(storage.read().count, 1)

        offline.value = false
        let sent = try await outbox.flush(with: client)
        XCTAssertEqual(sent, 1)
        XCTAssertTrue(bodyText(http.requests.last!).contains("\"id\":\"a1\""))
        XCTAssertFalse(bodyText(http.requests.last!).contains("a2"))

        // a grade sent already is taken back by an undo
        await outbox.takeBack(answerId: "a1", profile: "p1", card: "c1", before: CardState(level: "NONE"))
        try await outbox.flush(with: client)
        XCTAssertTrue(http.requests.last!.url!.path.hasSuffix("/study/undo"))
        let left = await outbox.count
        XCTAssertEqual(left, 0)
    }

    func testAnAddressIsCompleted() {
        XCTAssertEqual(LingoClient.serverURL("lingo.example.com/")?.absoluteString, "https://lingo.example.com")
        XCTAssertEqual(LingoClient.serverURL("http://192.168.1.2:8080")?.absoluteString, "http://192.168.1.2:8080")
        XCTAssertNil(LingoClient.serverURL("ftp://x"))
        XCTAssertNil(LingoClient.serverURL("  "))
    }
}

final class Counter: @unchecked Sendable {
    private let lock = NSLock()
    private var count = 0
    func add() { lock.withLock { count += 1 } }
    var value: Int { lock.withLock { count } }
}

final class Flag: @unchecked Sendable {
    private let lock = NSLock()
    private var flag = false
    var value: Bool {
        get { lock.withLock { flag } }
        set { lock.withLock { flag = newValue } }
    }
}

final class RedirectTests: XCTestCase {
    func testARedirectToHttpsOfTheSameServerKeepsThePost() {
        var post = URLRequest(url: URL(string: "http://lingo.example.com/oauth/device_authorization")!)
        post.httpMethod = "POST"
        post.httpBody = Data("client_id=lingollm-ios".utf8)
        post.setValue("Bearer k", forHTTPHeaderField: "Authorization")
        let proposed = URLRequest(url: URL(string: "https://lingo.example.com/oauth/device_authorization")!)
        let again = SameServerRedirects.redirect(post, to: proposed)
        XCTAssertEqual(again.url, proposed.url)
        XCTAssertEqual(again.httpMethod, "POST")
        XCTAssertEqual(again.httpBody, post.httpBody)
        XCTAssertEqual(again.value(forHTTPHeaderField: "Authorization"), "Bearer k")

        var elsewhere = URLRequest(url: URL(string: "https://other.example.com/x")!)
        elsewhere.setValue("Bearer k", forHTTPHeaderField: "Authorization")
        XCTAssertNil(SameServerRedirects.redirect(post, to: elsewhere).value(forHTTPHeaderField: "Authorization"))
        let down = URLRequest(url: URL(string: "http://lingo.example.com/x")!)
        var secure = post
        secure.url = URL(string: "https://lingo.example.com/oauth/device_authorization")
        XCTAssertEqual(SameServerRedirects.redirect(secure, to: down).httpMethod, "GET")
    }
}
