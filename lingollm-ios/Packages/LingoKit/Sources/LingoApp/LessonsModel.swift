import Foundation
import LingoClient
import Observation

/// The Lessons screen: the lessons of the profile and writing a new one (a job of the model that takes a minute or two).
@MainActor
@Observable
public final class LessonsModel {
    public private(set) var list: LessonList?
    public private(set) var loading = false
    /// The lesson being written, nil when none.
    public private(set) var writing: Job?
    public var focus = ""
    /// A lesson written just now, to open.
    public var written: String?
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
            list = try await client.lessons(profile.uuid)
            app.cache.write(list, "lessons-\(profile.uuid)")
        } catch {
            app.handle(error)
            list = list ?? app.cache.read(LessonList.self, "lessons-\(profile.uuid)")
        }
    }

    /// Has the model write a lesson: `NEXT` (today's or an extra one), `MISTAKES` or `PRACTICE` of `source`.
    public func write(kind: String = "NEXT", source: String? = nil) async {
        guard let client = app.client, let profile = app.profile, writing == nil else { return }
        do {
            let focus = self.focus.trimmingCharacters(in: .whitespacesAndNewlines)
            let job = try await client.writeLesson(profile.uuid, kind: kind, source: source, focus: focus.isEmpty ? nil : focus)
            writing = job
            follow(job, client: client, profile: profile.uuid)
        } catch {
            app.handle(error)
        }
    }

    private func follow(_ job: Job, client: LingoClient, profile: String) {
        poll?.cancel()
        poll = Task {
            var job = job
            while !job.isOver && !Task.isCancelled {
                try? await Task.sleep(for: interval)
                do {
                    job = try await client.job(profile, job.id)
                    writing = job
                } catch {
                    if !error.isOffline {
                        app.handle(error)
                        break
                    }
                }
            }
            writing = nil
            if job.state == "done" {
                focus = ""
                written = job.lesson
            } else if job.state == "failed" {
                app.error = job.error ?? "The lesson could not be written."
            }
            await load()
        }
    }

    public func stopWriting() async {
        guard let client = app.client, let profile = app.profile, let job = writing else { return }
        poll?.cancel()
        _ = try? await client.cancelJob(profile.uuid, job.id)
        writing = nil
    }
}

/// One lesson: its explanation and items, its exercises one question after another, and the results once they are judged.
@MainActor
@Observable
public final class LessonModel: Identifiable {
    public nonisolated let id: String
    public private(set) var lesson: LessonDetail?
    public private(set) var loading = false
    /// The answers given in this attempt, by question.
    public private(set) var answers: [String: ExerciseAnswer] = [:]
    public var index = 0
    /// The exercises are being judged.
    public private(set) var judging: Job?
    public private(set) var error: String?
    private let app: AppModel
    private let interval: Duration
    /// The questions answered since the last save.
    private var unsaved: Set<String> = []

    public init(app: AppModel, lesson: String, interval: Duration = .seconds(2)) {
        self.app = app
        id = lesson
        self.interval = interval
    }

    public var questions: [Question] { lesson?.exercises?.questions ?? [] }

    /// Whether the exercises show their results (judged), not questions to answer.
    public var showsResults: Bool { lesson?.attempt?.judged == true && !startedOver }

    public func load() async {
        guard let client = app.client, let profile = app.profile else { return }
        loading = true
        defer { loading = false }
        do {
            let lesson = try await client.lesson(profile.uuid, id)
            take(lesson)
            app.cache.write(lesson, "lesson-\(id)")
        } catch {
            app.handle(error)
            if lesson == nil, let cached = app.cache.read(LessonDetail.self, "lesson-\(id)") { take(cached) }
        }
    }

    private func take(_ lesson: LessonDetail) {
        self.lesson = lesson
        answers = [:]
        // an attempt left unfinished goes on where it was
        if lesson.attempt?.finished == false {
            for question in lesson.exercises?.questions ?? [] where question.answer != nil || question.dontKnow {
                answers[question.uuid] = ExerciseAnswer(question: question.uuid, answer: question.answer, dontKnow: question.dontKnow)
            }
            index = questions.firstIndex { answers[$0.uuid] == nil } ?? max(0, questions.count - 1)
        }
    }

    /// Starts the exercises again (after a judged attempt the answers are empty).
    public func startOver() {
        answers = [:]
        index = 0
        startedOver = true
    }

    /// Whether the learner started a new attempt on the phone.
    public private(set) var startedOver = false


    public func setAnswer(_ question: Question, _ answer: String?, dontKnow: Bool = false) {
        answers[question.uuid] = ExerciseAnswer(question: question.uuid, answer: dontKnow ? nil : answer, dontKnow: dontKnow)
        unsaved.insert(question.uuid)
    }

    public func answer(of question: Question) -> ExerciseAnswer? { answers[question.uuid] }

    /// Forgets the answer of the question (a text cleared).
    public func clear(_ question: Question) {
        answers[question.uuid] = nil
        unsaved.insert(question.uuid)
    }

    /// Whether the question has an answer: "I don't know", or for a word order every piece placed.
    public func isAnswered(_ question: Question) -> Bool {
        guard let answer = answers[question.uuid] else { return false }
        if answer.dontKnow { return true }
        guard let text = answer.answer, !text.isEmpty else { return false }
        if question.kind == "ORDER" {
            let placed = (try? JSONDecoder().decode([Int].self, from: Data(text.utf8))) ?? []
            return placed.count == question.segments.count
        }
        return true
    }

    public var answeredAll: Bool { questions.allSatisfy(isAnswered) }

    /// Sends the answers given since the last time (quietly: they go again with Finish).
    public func save() async {
        guard let client = app.client, let profile = app.profile, !unsaved.isEmpty else { return }
        // a cleared answer is sent as none
        let batch = unsaved.map { answers[$0] ?? ExerciseAnswer(question: $0, answer: nil, dontKnow: false) }
        do {
            _ = try await client.recordAnswers(profile.uuid, id, batch)
            unsaved.subtract(batch.map(\.question))
        } catch {
            if !error.isOffline { app.handle(error) }
        }
    }

    /// Stops the model judging the answers (the attempt stays finished, not judged).
    public func stopJudging() async {
        guard let client = app.client, let profile = app.profile, let job = judging else { return }
        _ = try? await client.cancelJob(profile.uuid, job.id)
    }

    /// Sends every answer, finishes the attempt and waits for the judging; then the lesson is read again with its results.
    public func finish() async {
        guard let client = app.client, let profile = app.profile, judging == nil else { return }
        error = nil
        do {
            _ = try await client.recordAnswers(profile.uuid, id, questions.map {
                answers[$0.uuid] ?? ExerciseAnswer(question: $0.uuid, answer: nil, dontKnow: false)
            })
            unsaved = []
            var job = try await client.finishLesson(profile.uuid, id)
            judging = job
            while !job.isOver {
                try await Task.sleep(for: interval)
                job = try await client.job(profile.uuid, job.id)
                judging = job
            }
            judging = nil
            if job.state != "done" {
                error = job.error ?? "The answers could not be judged."
            }
            startedOver = false
            await load()
        } catch {
            judging = nil
            self.error = AppModel.message(error)
        }
    }
}
