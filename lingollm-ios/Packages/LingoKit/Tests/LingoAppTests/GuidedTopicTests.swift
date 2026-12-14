import Foundation
import XCTest
@testable import LingoApp
@testable import LingoClient

/// A server with one topic of one lesson: a section, its two exercises (a choice and a written answer), a review, the end.
final class TopicServer: HTTPTransport, @unchecked Sendable {
    private let lock = NSLock()
    private var log: [String] = []
    private var step = 0
    private var judged = false

    var sent: [String] { lock.withLock { log } }

    static let steps = """
        [{"kind":"PART","lesson":0,"section":0,"finishesLesson":false,"progress":0},
         {"kind":"EXERCISES","lesson":0,"section":0,"finishesLesson":true,"progress":0.3},
         {"kind":"REVIEW","lesson":0,"section":0,"finishesLesson":false,"progress":0.8},
         {"kind":"DONE","lesson":1,"section":0,"finishesLesson":false,"progress":1}]
        """

    private func topic() -> String {
        """
        {"uuid":"t1","title":"Rain","lessons":1,"lesson":0,"finished":\(step == 3),"status":"LESSON","progress":0,
         "step":\(step),"steps":\(Self.steps),
         "parts":[{"title":"Why it rains","goal":"g","lesson":"l1","finished":\(judged),"reviews":2,
                   "sections":[{"title":"Weil","text":"Weil sends the verb to the end of the sentence, always.\\n\\nShort one.","questions":["q1","q2"]}]}],
         "report":{"summary":"Good work.","strengths":["weil"],"weaknesses":[],"repeat":["Katze"],"nextTopic":"Snow"}}
        """
    }

    private func lesson() -> String {
        let result1 = judged ? #","result":{"verdict":"CORRECT","gradedBy":"SERVER"}"# : ""
        let result2 = judged ? #","result":{"verdict":"PARTIAL","feedback":"Almost.","correct":"Es regnet.","yours":"Es regen.","gradedBy":"LLM"}"# : ""
        return """
        {"uuid":"l1","title":"Why it rains","kind":"TOPIC","finished":\(judged),"itemList":[],
         "exercises":{"groups":[],"questions":[
           {"uuid":"q1","kind":"SINGLE","choices":[{"index":0,"text":{"text":"a","annotations":[]}},{"index":1,"text":{"text":"b","annotations":[]}}],
            "segments":[],"answer":\(judged ? "\"1\"" : "null"),"dontKnow":false\(result1)},
           {"uuid":"q2","kind":"WRITING","choices":[],"segments":[],"answer":\(judged ? "\"Es regen.\"" : "null"),"dontKnow":false\(result2)}]},
         "attempt":{"finished":\(judged),"judged":\(judged),"score":\(judged ? "3" : "null"),"maxScore":\(judged ? "4" : "null")}}
        """
    }

    func send(_ request: URLRequest) async throws -> (Data, HTTPURLResponse) {
        let path = request.url!.path
        let body = request.httpBody.map { String(decoding: $0, as: UTF8.self) } ?? ""
        let text: String = lock.withLock {
            log.append(request.httpMethod! + " " + path + (request.url!.query.map { "?" + $0 } ?? "") + " " + body)
            if path.hasSuffix("/languages") { return #"[{"uuid":"p1","template":"GERMAN"}]"# }
            if path.hasSuffix("/advance") {
                let wanted = (try? JSONDecoder().decode([String: Int].self, from: request.httpBody!))?["step"] ?? 0
                step = max(step, wanted)
                return topic()
            }
            if path.hasSuffix("/topics/t1") { return topic() }
            if path.hasSuffix("/review") {
                let data = StudySessionData(name: "Rain", repeatFailed: true, cards: [StudyCard(id: "c1", front: ["Katze"], back: ["cat"])])
                return String(decoding: try! JSONEncoder().encode(data), as: UTF8.self)
            }
            if path.hasSuffix("/check") {
                return body.contains("q1") ? #"{"question":"q1","verdict":"WRONG","correct":"b","otherOrders":false}"#
                    : #"{"question":"q2","verdict":null,"correct":"Es regnet.","otherOrders":false}"#
            }
            if path.hasSuffix("/finish") { return #"{"id":"j1","type":"JUDGE","state":"working","done":0,"total":0}"# }
            if path.hasSuffix("/lesson-jobs/j1") {
                judged = true
                return #"{"id":"j1","type":"JUDGE","state":"done","done":1,"total":1}"#
            }
            if path.hasSuffix("/answers") { return lesson() }
            if path.hasSuffix("/lessons/l1") { return lesson() }
            return "{}"
        }
        return (Data(text.utf8), HTTPURLResponse(url: request.url!, statusCode: 200, httpVersion: nil, headerFields: nil)!)
    }
}

@MainActor
final class GuidedTopicTests: XCTestCase {
    private func app(_ http: HTTPTransport) async -> AppModel {
        let server = "https://lingo.example.com"
        let defaults = UserDefaults(suiteName: "lingollm-tests-\(UUID().uuidString)")!
        defaults.set(server, forKey: AppModel.serverKey)
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let app = AppModel(store: MemoryCredentialStore(Credentials(token: "k", server: server)), transport: http,
                           defaults: defaults, cache: Cache(folder: folder), outbox: Outbox(storage: MemoryOutboxStorage()))
        await app.launch()
        return app
    }

    func testAGradedTranslationIsNotChangedOrGradedAgain() async throws {
        let server = TopicServer()
        let graded = TranslationDetail(uuid: "x1", graded: true, score: 2, maxScore: 4, summary: "Mind the verbs.",
                                       sentences: [TranslationSentence(sentence: "It rains.", answer: "Es regen.",
                                                                       verdict: "PARTIAL", correction: "Es regnet.")])
        let model = TranslationModel(app: await app(server), translation: graded, interval: .milliseconds(1))
        let before = server.sent.count
        model.answers = ["Es regnet."]
        await model.save()
        await model.grade()
        XCTAssertEqual(server.sent.count, before)
        XCTAssertNil(model.grading)
        XCTAssertEqual(model.translation.sentences[0].answer, "Es regen.")
    }

    func testATopicIsGoneThroughStepByStep() async throws {
        let server = TopicServer()
        let model = GuidedTopicModel(app: await app(server), topic: "t1", interval: .milliseconds(1))
        await model.start()

        // the section, bubble by bubble: the title with the first paragraph, the short one alone at the end joins it
        XCTAssertEqual(model.phase, .reading)
        XCTAssertTrue(model.bubble.hasPrefix("**Weil**"))
        XCTAssertTrue(model.lastBubble)
        await model.next()

        // the exercises: answer first, a wrong choice says the right one, a written answer waits for the model
        XCTAssertEqual(model.phase, .question)
        XCTAssertTrue(server.sent.contains { $0.contains("/advance") && $0.contains("\"step\":1") })
        XCTAssertEqual(model.question?.uuid, "q1")
        await model.check()
        XCTAssertEqual(model.feedback?.text, "Answer first, or tap \"I don't know\".")
        model.lesson!.setAnswer(model.question!, "0")
        await model.check()
        XCTAssertEqual(model.phase, .checked)
        XCTAssertEqual(model.feedback, .init(tone: .wrong, text: "Not quite. The answer: b"))
        await model.next()
        XCTAssertEqual(model.question?.uuid, "q2")
        model.lesson!.setAnswer(model.question!, "Es regen.")
        await model.check()
        XCTAssertEqual(model.feedback?.tone, .plain)
        XCTAssertTrue(model.feedback!.text.contains("A good answer: Es regnet."))

        // the last exercises of the lesson: judged, the score, then the written answer the model judged
        await model.next()
        XCTAssertEqual(model.phase, .lessonResult)
        XCTAssertTrue(model.bubble.contains("Score: 3 of 4 points"))
        XCTAssertTrue(model.bubble.contains("1 answers"))
        XCTAssertTrue(server.sent.contains { $0.contains("/lessons/l1/finish") })
        await model.next()
        XCTAssertEqual(model.phase, .written(0))
        XCTAssertTrue(model.bubble.contains("Partly right"))
        XCTAssertTrue(model.bubble.contains("**Correct answer:** Es regnet."))
        XCTAssertEqual(model.feedback?.text, "Almost.")

        // the review, then the end with the report
        await model.next()
        XCTAssertEqual(model.phase, .review, model.bubble)
        XCTAssertTrue(server.sent.contains { $0.contains("/topics/t1/review?lesson=0") })
        XCTAssertNotNil(model.reviewSession())
        await model.advance()
        XCTAssertEqual(model.phase, .report)
        XCTAssertTrue(model.bubble.contains("Good work."))
        XCTAssertEqual(model.progress, 1)
        await model.next()
        await model.next()
        await model.next()
        XCTAssertTrue(model.lastBubble)
        XCTAssertEqual(model.bubble, "**Next:** Snow")
    }

    func testASectionIsCutIntoBubbles() {
        let long = String(repeating: "a", count: 70)
        XCTAssertEqual(GuidedTopicModel.bubbles(title: "T", text: "# Head\n\n\(long)\n\n\(long)\n\nshort"),
                       ["**T**\n\n# Head\n\n\(long)", "\(long)\n\nshort"])
        XCTAssertEqual(GuidedTopicModel.bubbles(title: nil, text: nil), [""])
    }

    func testTheReportIsSaidInParts() {
        let report = TopicReport(summary: "Fine.", strengths: ["a", "b"], weaknesses: [], repeat: ["x", "y"], nextTopic: "Snow")
        XCTAssertEqual(GuidedTopicModel.reportBubbles("**Done**", report),
                       ["**Done**\n\nFine.", "**What went well**\n\n- a\n- b", "**To repeat:** x, y", "**Next:** Snow"])
    }

    func testTheTutorNodsAndTalks() {
        var motion = TutorMotion()
        motion.seed = 0
        motion.clock = 10
        motion.talkUntil = 11
        let talking = motion.targets(state: .idle, look: (0, 0))
        XCTAssertEqual(talking.mix["speeking"], 1)
        motion.reaction = (.correct, 10)
        motion.clock = 10.15
        let nod = motion.targets(state: .idle, look: (0, 0))
        XCTAssertEqual(nod.mix["big-smile"], 1)
        XCTAssertEqual(nod.pose["head-TB"]!, 0.45, accuracy: 0.01)
        motion.clock = 12
        let after = motion.targets(state: .thinking, look: (0, 0))
        XCTAssertNil(motion.reaction)
        XCTAssertEqual(after.mix["speeking"], 0)
        XCTAssertEqual(after.pose["puplis-TB"], 0.45)
    }
}
