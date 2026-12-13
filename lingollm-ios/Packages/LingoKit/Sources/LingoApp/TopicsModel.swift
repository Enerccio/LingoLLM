import Foundation
import LingoClient
import Observation

/// The Topics screen: the topics of the profile and planning a new one (the model plans it and writes the first lesson).
@MainActor
@Observable
public final class TopicsModel {
    public private(set) var list: TopicList?
    public private(set) var loading = false
    /// The topic being planned, nil when none.
    public private(set) var planning: Job?
    public var focus = ""
    public var lessons = 3
    /// A topic planned just now, to open.
    public var planned: String?
    private let app: AppModel
    private var poll: Task<Void, Never>?
    let interval: Duration

    public init(app: AppModel, interval: Duration = .seconds(2)) {
        self.app = app
        self.interval = interval
    }

    public func load() async {
        guard let client = app.client, let profile = app.profile else { return }
        loading = true
        defer { loading = false }
        do {
            list = try await client.topics(profile.uuid)
            app.cache.write(list, "topics-\(profile.uuid)")
        } catch {
            app.handle(error)
            list = list ?? app.cache.read(TopicList.self, "topics-\(profile.uuid)")
        }
    }

    public func plan() async {
        guard let client = app.client, let profile = app.profile, planning == nil else { return }
        let focus = self.focus.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !focus.isEmpty else { return }
        do {
            let job = try await client.planTopic(profile.uuid, focus: focus, lessons: lessons)
            planning = job
            poll?.cancel()
            poll = Task {
                let job = await JobFollower.follow(job, client: client, profile: profile.uuid, interval: interval) { self.planning = $0 }
                planning = nil
                if job.state == "done" {
                    self.focus = ""
                    planned = job.subject
                } else if job.state == "failed" {
                    app.error = job.error ?? "The topic could not be planned."
                }
                await load()
            }
        } catch {
            app.handle(error)
        }
    }

    public func stopPlanning() async {
        guard let client = app.client, let profile = app.profile, let job = planning else { return }
        poll?.cancel()
        _ = try? await client.cancelJob(profile.uuid, job.id)
        planning = nil
    }
}

/// Asks for a job until it ends (an offline moment is waited out).
enum JobFollower {
    @MainActor
    static func follow(_ job: Job, client: LingoClient, profile: String, interval: Duration,
                       update: (Job) -> Void) async -> Job {
        var job = job
        while !job.isOver && !Task.isCancelled {
            try? await Task.sleep(for: interval)
            do {
                job = try await client.job(profile, job.id)
                update(job)
            } catch {
                if !error.isOffline {
                    return Job(id: job.id, type: job.type, state: "failed", error: AppModel.message(error))
                }
            }
        }
        if Task.isCancelled && !job.isOver {
            return Job(id: job.id, type: job.type, state: "cancelled")
        }
        return job
    }
}

/// A topic one step at a time with the tutor, as the web's guided view (`GuidedTopicDialog`): she says a section bubble by
/// bubble, the exercises of a section come one per screen and **Check** records the answer and says at once whether a
/// choice or word order is right; at the end of a lesson the answers are judged (written ones by the model) and each
/// answer the model judged gets a screen; then the review, the translation, and at the end of the topic the report.
@MainActor
@Observable
public final class GuidedTopicModel: Identifiable {
    /// What the screen shows besides the tutor's bubble.
    public enum Phase: Equatable {
        case loading
        /// A section said bubble by bubble.
        case reading
        /// A question to answer.
        case question
        /// A question answered and checked.
        case checked
        /// The lesson's answers are judged.
        case judging
        /// The answers were given but are not judged.
        case notJudged
        /// The score of the lesson.
        case lessonResult
        /// An answer the model judged (index into `written`).
        case written(Int)
        case review
        case translate
        /// The next lesson is not written.
        case waiting
        /// The model writes the next lesson or the report.
        case writing
        /// The report of the topic said bubble by bubble.
        case report
        /// The topic is finished and has no report.
        case noReport
        case failed
    }

    /// The sheet above the buttons: right (green), wrong (red) or plain.
    public struct Feedback: Equatable {
        public enum Tone { case right, wrong, plain }
        public var tone: Tone
        public var text: String
    }

    public nonisolated let id: String
    public let tutor = Tutor()
    public private(set) var topic: TopicDetail?
    public private(set) var phase: Phase = .loading
    /// What the tutor says.
    public private(set) var bubble = ""
    public private(set) var feedback: Feedback?
    /// The index of the step shown.
    public private(set) var shown = 0
    /// The lesson of the step (its questions and answers).
    public private(set) var lesson: LessonModel?
    /// The questions of the section shown.
    public private(set) var questions: [Question] = []
    public private(set) var questionIndex = 0
    /// The answers of the lesson the model judged.
    public private(set) var written: [Question] = []
    /// The cards to review, the translation of the step.
    public private(set) var review: StudySessionData?
    public private(set) var translation: TranslationDetail?
    /// The job the model works on (writing a lesson, the report).
    public private(set) var job: Job?
    public private(set) var busy = false
    /// The progress of the topic, 0 to 1.
    public private(set) var progress = 0.0

    private var bubbles: [String] = []
    private var bubbleIndex = 0
    private let app: AppModel
    let interval: Duration

    var appModel: AppModel { app }

    static let shortParagraph = 60
    static let celebrate = 0.8

    public init(app: AppModel, topic: String, interval: Duration = .seconds(2)) {
        self.app = app
        id = topic
        self.interval = interval
    }

    public var step: TopicStep? {
        guard let topic, topic.steps.indices.contains(shown) else { return nil }
        return topic.steps[shown]
    }

    public var question: Question? { questions.indices.contains(questionIndex) ? questions[questionIndex] : nil }

    public var part: TopicPart? {
        guard let topic, let step, topic.parts.indices.contains(step.lesson) else { return nil }
        return topic.parts[step.lesson]
    }

    // MARK: loading

    public func start() async {
        guard let client = app.client, let profile = app.profile else { return }
        do {
            let topic = try await client.topic(profile.uuid, id)
            take(topic)
            await showStep()
        } catch {
            fail(error)
        }
    }

    private func take(_ topic: TopicDetail) {
        self.topic = topic
        shown = min(topic.step, max(0, topic.steps.count - 1))
    }

    private func fail(_ error: Error) {
        fail(AppModel.message(error))
    }

    private func fail(_ message: String) {
        busy = false
        tutor.state = .idle
        phase = .failed
        say(message)
    }

    private func say(_ text: String) {
        bubble = text
        tutor.talk(seconds: Tutor.talkingTime(text))
    }

    /// The progress with `within` (0 to 1) of the step shown done.
    private func showProgress(_ within: Double) {
        guard let topic, let step else { return }
        let to = shown + 1 < topic.steps.count ? topic.steps[shown + 1].progress : 1
        progress = max(0, min(1, step.progress + (to - step.progress) * within))
    }

    // MARK: the steps

    func showStep() async {
        guard let step else { return }
        feedback = nil
        tutor.state = .idle
        tutor.look = (0, 0)
        showProgress(0)
        switch step.kind {
        case "PART": startSection(step)
        case "EXERCISES": await startExercises(step)
        case "REVIEW": await showReview(step)
        case "TRANSLATE": await showTranslate(step)
        case "WAITING": showWaiting(step)
        default: showDone()
        }
    }

    private func startSection(_ step: TopicStep) {
        let sections = part?.sections ?? []
        let section = sections.indices.contains(step.section) ? sections[step.section] : nil
        bubbles = Self.bubbles(title: section?.title, text: section?.text)
        bubbleIndex = 0
        phase = .reading
        showBubble()
    }

    private func showBubble() {
        say(bubbles[bubbleIndex])
        showProgress(Double(bubbleIndex) / Double(bubbles.count))
    }

    /// The text of a section as bubbles: a paragraph each (split at empty lines), a heading or a short paragraph together with
    /// the next one, the title of the section in bold in the first.
    static func bubbles(title: String?, text: String?) -> [String] {
        var result: [String] = []
        var pending = ""
        if let title = title?.trimmingCharacters(in: .whitespacesAndNewlines), !title.isEmpty {
            pending = "**\(title)**"
        }
        let paragraphs = (text ?? "").replacingOccurrences(of: "\r\n", with: "\n")
            .components(separatedBy: "\n").split { $0.trimmingCharacters(in: .whitespaces).isEmpty }
            .map { $0.joined(separator: "\n").trimmingCharacters(in: .whitespacesAndNewlines) }
        for part in paragraphs where !part.isEmpty {
            if !pending.isEmpty { pending += "\n\n" }
            pending += part
            let heading = part.hasPrefix("#") && !part.contains("\n")
            if !heading && pending.count >= shortParagraph {
                result.append(pending)
                pending = ""
            }
        }
        if !pending.isEmpty {
            if result.isEmpty || pending.count >= shortParagraph {
                result.append(pending)
            } else {
                result[result.count - 1] += "\n\n" + pending
            }
        }
        return result.isEmpty ? [""] : result
    }

    /// The lesson of the part, loaded again.
    private func loadLesson() async -> LessonModel? {
        guard let uuid = part?.lesson else { return nil }
        let model = lesson?.id == uuid ? lesson! : LessonModel(app: app, lesson: uuid, interval: interval)
        await model.load()
        lesson = model
        return model.lesson == nil ? nil : model
    }

    private func startExercises(_ step: TopicStep) async {
        phase = .loading
        guard let model = await loadLesson(), let detail = model.lesson else {
            fail("The lesson could not be loaded.")
            return
        }
        if detail.finished {
            showLessonResult()
            return
        }
        if step.finishesLesson, detail.attempt?.finished == true {
            // the answers were given, judging them did not finish the lesson
            phase = .notJudged
            say("Your answers are not judged yet.")
            return
        }
        let uuids = part?.sections?.indices.contains(step.section) == true ? part!.sections![step.section].questions : []
        let byId = Dictionary(model.questions.map { ($0.uuid, $0) }, uniquingKeysWith: { first, _ in first })
        questions = uuids.compactMap { byId[$0] }
        questionIndex = questions.firstIndex { model.answer(of: $0) == nil } ?? questions.count
        if questionIndex >= questions.count {
            await sectionDone()
        } else {
            showQuestion()
        }
    }

    private func showQuestion() {
        phase = .question
        feedback = nil
        tutor.state = .idle
        tutor.look = (0, -0.5)
        showProgress(Double(questionIndex) / Double(max(1, questions.count)))
        say(questionIndex == 0 && questions.count > 1 ? "\(questions.count) exercises about this section."
            : "Question \(questionIndex + 1) of \(questions.count)")
    }

    /// Records the answer of the question shown (or that the learner doesn't know it) and says whether it is right, when the
    /// server can tell.
    public func check(dontKnow: Bool = false) async {
        guard let client = app.client, let profile = app.profile, let lesson, let question, phase == .question, !busy else { return }
        if !dontKnow && !lesson.isAnswered(question) {
            feedback = Feedback(tone: .plain, text: "Answer first, or tap \"I don't know\".")
            return
        }
        let given = dontKnow ? nil : lesson.answer(of: question)?.answer
        busy = true
        defer { busy = false }
        do {
            let result = try await client.checkAnswer(profile.uuid, lesson.id,
                                                      ExerciseAnswer(question: question.uuid, answer: given, dontKnow: dontKnow))
            lesson.setAnswer(question, given, dontKnow: dontKnow)
            phase = .checked
            let expected = result.correct ?? ""
            switch result.verdict {
            case "CORRECT":
                tutor.react(.correct)
                feedback = Feedback(tone: .right, text: "Right")
            case nil:
                var text = "Saved. The model judges what you wrote when the lesson ends."
                if !expected.isEmpty { text += " A good answer: \(expected)" }
                feedback = Feedback(tone: .plain, text: text)
            case "WRONG" where !dontKnow && result.otherOrders:
                feedback = Feedback(tone: .plain,
                                    text: "Not the order I expected: \(expected). Yours may be right too: the model checks it when the lesson ends.")
            case "PARTIAL":
                feedback = Feedback(tone: .wrong, text: "Partly right. The answer: \(expected)")
            default:
                tutor.react(.wrong)
                feedback = Feedback(tone: .wrong, text: "Not quite. The answer: \(expected)")
            }
        } catch {
            app.handle(error)
            feedback = Feedback(tone: .plain, text: AppModel.message(error))
        }
    }

    /// The questions of the section are answered: on to the next step, or at the end of the lesson the judging.
    private func sectionDone() async {
        if step?.finishesLesson == true {
            await judge()
        } else {
            await advance()
        }
    }

    /// Has the lesson's answers judged; the tutor thinks meanwhile.
    public func judge() async {
        guard let lesson else { return }
        phase = .judging
        feedback = nil
        showProgress(1)
        tutor.state = .thinking
        say("Let me look at your answers...")
        await lesson.finish()
        tutor.state = .idle
        if let error = lesson.error {
            phase = .notJudged
            say(error)
            return
        }
        if lesson.lesson?.finished == true {
            await reloadTopic()
            showLessonResult()
        } else {
            phase = .notJudged
            say("Your answers are not judged yet.")
        }
    }

    public func stopJudging() async {
        await lesson?.stopJudging()
    }

    /// The lesson is finished: the score, then a screen for each answer the model judged.
    private func showLessonResult() {
        guard let lesson, let detail = lesson.lesson else { return }
        phase = .lessonResult
        showProgress(1)
        var text = "Lesson finished."
        if let attempt = detail.attempt, let score = attempt.score, let max = attempt.maxScore {
            text += " Score: \(score) of \(max) points"
            let share = max <= 0 ? 0 : Double(score) / Double(max)
            tutor.react(share >= Self.celebrate ? .celebrate : .correct)
            if let summary = attempt.summary, !summary.isEmpty { text += "\n\n" + summary }
        }
        written = lesson.questions.filter {
            $0.result?.gradedBy == "LLM" && !$0.dontKnow && $0.answer != nil
        }
        if !written.isEmpty {
            text += "\n\nLet's look at what you wrote: \(written.count) answers."
        }
        say(text)
    }

    /// Continue on the score of a lesson: the answers the model judged, else the next step.
    public func afterLessonResult() async {
        if written.isEmpty {
            await advance()
        } else {
            showWritten(0)
        }
    }

    private func showWritten(_ index: Int) {
        phase = .written(index)
        let question = written[index]
        let verdict = question.result?.verdict ?? "WRONG"
        var text = "**Question \(index + 1) of \(written.count) · \(Self.label(verdict))**"
        text += "\n\n**Your answer:** " + (question.result?.yours ?? question.answer ?? "")
        if verdict != "CORRECT", let correct = question.result?.correct, !correct.isEmpty {
            text += "\n\n**Correct answer:** " + correct
        }
        say(text)
        let comment = question.result?.feedback ?? ""
        feedback = Feedback(tone: verdict == "CORRECT" ? .right : verdict == "PARTIAL" ? .plain : .wrong,
                            text: comment.isEmpty ? Self.label(verdict) : comment)
        tutor.react(verdict == "CORRECT" ? .correct : .wrong)
    }

    static func label(_ verdict: String) -> String {
        switch verdict {
        case "CORRECT": "Right"
        case "PARTIAL": "Partly right"
        default: "Wrong"
        }
    }

    // MARK: after the lesson

    private func showReview(_ step: TopicStep) async {
        guard let client = app.client, let profile = app.profile else { return }
        phase = .loading
        do {
            let data = try await client.topicReview(profile.uuid, id, lesson: step.lesson)
            review = data
            phase = .review
            say(data.cards.isEmpty ? "Nothing from earlier lessons and topics is due for review now."
                : "Review \(data.cards.count) cards from earlier lessons and topics: what you learned before, mixed in.")
        } catch {
            fail(error)
        }
    }

    /// The study session of the review.
    public func reviewSession() -> StudySessionModel? {
        guard let review, !review.cards.isEmpty, let profile = app.profile else { return nil }
        return StudySessionModel(app: app, profile: profile.uuid, data: review)
    }

    private func showTranslate(_ step: TopicStep) async {
        guard let client = app.client, let profile = app.profile else { return }
        guard let uuid = part?.translation else {
            phase = .translate
            translation = nil
            say("The sentences to translate were deleted.")
            return
        }
        phase = .loading
        do {
            let translation = try await client.translation(profile.uuid, uuid)
            self.translation = translation
            phase = .translate
            if translation.graded {
                say("\(translation.score ?? 0) of \(translation.maxScore ?? 0) points")
            } else {
                say("Translate \(translation.sentences.count) sentences about the lesson.")
            }
        } catch {
            fail(error)
        }
    }

    /// The translation was worked on: the step shown again.
    public func translationClosed() async {
        if case .translate = phase { await showStep() }
    }

    private func showWaiting(_ step: TopicStep) {
        phase = .waiting
        let title = topic?.parts.indices.contains(step.lesson) == true ? topic!.parts[step.lesson].title ?? "" : ""
        var text = "Lesson \(step.lesson + 1), \"\(title)\", is not written yet."
        if let error = topic?.error, !error.isEmpty {
            text += "\n\nThe last attempt to write it failed: \(error)"
        }
        say(text)
    }

    /// Has the model write the next lesson now; she thinks meanwhile.
    public func writeLesson() async {
        guard let client = app.client, let profile = app.profile else { return }
        await work("Writing lesson \((step?.lesson ?? 0) + 1) of \(topic?.lessons ?? 0)") {
            try await client.writeTopicLesson(profile.uuid, self.id)
        }
    }

    /// Has the model write the report (again).
    public func writeReport() async {
        guard let client = app.client, let profile = app.profile else { return }
        await work("Writing the report of the topic") {
            try await client.writeTopicReport(profile.uuid, self.id)
        }
    }

    private func work(_ text: String, start: () async throws -> Job) async {
        guard let client = app.client, let profile = app.profile else { return }
        phase = .writing
        feedback = nil
        tutor.state = .thinking
        say(text + "...")
        do {
            let started = try await start()
            job = started
            let ended = await JobFollower.follow(started, client: client, profile: profile.uuid, interval: interval) { self.job = $0 }
            job = nil
            tutor.state = .idle
            if ended.state == "failed" {
                fail(ended.error ?? "The model could not write it.")
                return
            }
            await reloadTopic()
            await showStep()
        } catch {
            job = nil
            fail(error)
        }
    }

    public func stopWork() async {
        guard let client = app.client, let profile = app.profile, let job else { return }
        _ = try? await client.cancelJob(profile.uuid, job.id)
    }

    private func showDone() {
        showProgress(1)
        tutor.react(.celebrate)
        let finished = "**Topic finished**"
        guard let report = topic?.report else {
            phase = .noReport
            say(finished + "\n\nThe model can look at how all the lessons went (the exercises, what you knew and got wrong, the"
                + " translations) and write you a report: what went well, what to work on, what to repeat and a topic to learn next.")
            return
        }
        bubbles = Self.reportBubbles(finished, report)
        bubbleIndex = 0
        phase = .report
        say(bubbles[0])
    }

    static func reportBubbles(_ finished: String, _ report: TopicReport) -> [String] {
        var parts = [finished + ((report.summary ?? "").isEmpty ? "" : "\n\n" + report.summary!)]
        func list(_ title: String, _ points: [String]) {
            if !points.isEmpty { parts.append("**\(title)**\n" + points.map { "\n- " + $0 }.joined()) }
        }
        list("What went well", report.strengths)
        list("What to work on", report.weaknesses)
        if !report.repeat.isEmpty { parts.append("**To repeat:** " + report.repeat.joined(separator: ", ")) }
        if let next = report.nextTopic, !next.isEmpty { parts.append("**Next:** " + next) }
        return parts
    }

    /// Whether the bubble shown is the last of a section or the report.
    public var lastBubble: Bool { bubbleIndex >= bubbles.count - 1 }

    // MARK: moving on

    /// The main button: what it does depends on the screen.
    public func next() async {
        switch phase {
        case .reading:
            if lastBubble { await advance() } else { bubbleIndex += 1; showBubble() }
        case .report:
            if !lastBubble { bubbleIndex += 1; say(bubbles[bubbleIndex]) }
        case .checked:
            questionIndex += 1
            if questionIndex < questions.count { showQuestion() } else { await sectionDone() }
        case .lessonResult:
            await afterLessonResult()
        case .written(let index):
            feedback = nil
            if index < written.count - 1 { showWritten(index + 1) } else { await advance() }
        case .review, .translate:
            await advance()
        case .failed:
            phase = .loading
            await start()
        default:
            break
        }
    }

    /// The learner did the step shown: the next one.
    public func advance() async {
        guard let client = app.client, let profile = app.profile, let topic, !busy else { return }
        busy = true
        defer { busy = false }
        do {
            let next = min(shown + 1, topic.steps.count - 1)
            take(try await client.advanceTopic(profile.uuid, id, to: next))
            shown = max(shown, next)
            await showStep()
        } catch {
            fail(error)
        }
    }

    private func reloadTopic() async {
        guard let client = app.client, let profile = app.profile else { return }
        if let topic = try? await client.topic(profile.uuid, id) {
            let at = shown
            self.topic = topic
            shown = max(at, min(topic.step, topic.steps.count - 1))
            shown = min(shown, topic.steps.count - 1)
        }
    }
}
