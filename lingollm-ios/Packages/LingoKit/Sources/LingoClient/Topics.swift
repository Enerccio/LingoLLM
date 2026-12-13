import Foundation

// The topics of a profile and their translations, as the guided view goes through them (`/topics`, `/translations`,
// and the lesson's `check`).

/// A topic in the list (`GET .../topics`).
public struct TopicSummary: Codable, Hashable, Identifiable, Sendable {
    public var uuid: String
    public var title: String?
    public var focus: String?
    /// How many lessons the plan has.
    public var lessons: Int
    /// The index of the lesson the learner is at.
    public var lesson: Int
    public var finished: Bool
    /// `LESSON`, `WAITING`, `FAILED` or `FINISHED`.
    public var status: String
    public var progress: Double
    public var created: String?

    public var id: String { uuid }
}

public struct TopicList: Codable, Hashable, Sendable {
    public var maxLessons: Int
    public var topics: [TopicSummary]
}

/// One step of a topic.
public struct TopicStep: Codable, Hashable, Sendable {
    /// `PART`, `EXERCISES`, `REVIEW`, `TRANSLATE`, `WAITING` or `DONE`.
    public var kind: String
    public var lesson: Int
    public var section: Int
    /// The last exercises of a lesson: doing them judges and finishes the lesson.
    public var finishesLesson: Bool
    /// How far the topic is at the start of the step, 0 to 1.
    public var progress: Double

    public init(kind: String, lesson: Int, section: Int = 0, finishesLesson: Bool = false, progress: Double = 0) {
        self.kind = kind
        self.lesson = lesson
        self.section = section
        self.finishesLesson = finishesLesson
        self.progress = progress
    }
}

/// A section of a lesson of a topic: its text and the uuids of its questions.
public struct TopicSection: Codable, Hashable, Sendable {
    public var title: String?
    public var text: String?
    public var questions: [String]

    public init(title: String?, text: String?, questions: [String] = []) {
        self.title = title
        self.text = text
        self.questions = questions
    }
}

/// A lesson of the plan; the fields after `goal` once it is written.
public struct TopicPart: Codable, Hashable, Sendable {
    public var title: String?
    public var goal: String?
    public var lesson: String?
    public var lessonTitle: String?
    public var finished: Bool?
    public var score: Int?
    public var maxScore: Int?
    public var reviews: Int?
    public var translation: String?
    public var sections: [TopicSection]?

    public init(title: String?, goal: String? = nil, lesson: String? = nil, lessonTitle: String? = nil,
                finished: Bool? = nil, score: Int? = nil, maxScore: Int? = nil, reviews: Int? = nil,
                translation: String? = nil, sections: [TopicSection]? = nil) {
        self.title = title
        self.goal = goal
        self.lesson = lesson
        self.lessonTitle = lessonTitle
        self.finished = finished
        self.score = score
        self.maxScore = maxScore
        self.reviews = reviews
        self.translation = translation
        self.sections = sections
    }
}

/// What the model wrote about a finished topic.
public struct TopicReport: Codable, Hashable, Sendable {
    public var summary: String?
    public var strengths: [String]
    public var weaknesses: [String]
    public var `repeat`: [String]
    public var nextTopic: String?

    public init(summary: String?, strengths: [String] = [], weaknesses: [String] = [], `repeat`: [String] = [],
                nextTopic: String? = nil) {
        self.summary = summary
        self.strengths = strengths
        self.weaknesses = weaknesses
        self.`repeat` = `repeat`
        self.nextTopic = nextTopic
    }
}

/// One topic (`GET .../topics/{topic}`).
public struct TopicDetail: Codable, Hashable, Identifiable, Sendable {
    public var uuid: String
    public var title: String?
    public var focus: String?
    public var lessons: Int
    public var lesson: Int
    public var finished: Bool
    public var status: String
    public var progress: Double
    /// The index of the current step in `steps`.
    public var step: Int
    public var error: String?
    public var overnight: Bool?
    public var steps: [TopicStep]
    public var parts: [TopicPart]
    public var report: TopicReport?

    public var id: String { uuid }

    public init(uuid: String, title: String?, focus: String? = nil, lessons: Int, lesson: Int = 0, finished: Bool = false,
                status: String = "LESSON", progress: Double = 0, step: Int = 0, error: String? = nil,
                overnight: Bool? = true, steps: [TopicStep], parts: [TopicPart], report: TopicReport? = nil) {
        self.uuid = uuid
        self.title = title
        self.focus = focus
        self.lessons = lessons
        self.lesson = lesson
        self.finished = finished
        self.status = status
        self.progress = progress
        self.step = step
        self.error = error
        self.overnight = overnight
        self.steps = steps
        self.parts = parts
        self.report = report
    }

    /// The current step.
    public var currentStep: TopicStep? { steps.indices.contains(step) ? steps[step] : steps.last }
}

/// What the server says of one answer at once (`POST .../lessons/{lesson}/check`).
public struct CheckResult: Codable, Hashable, Sendable {
    public var question: String
    /// `CORRECT`, `PARTIAL`, `WRONG`, or nil for a written answer the model judges when the lesson ends.
    public var verdict: String?
    public var correct: String?
    public var yours: String?
    /// A wrong word order that may still be right: the model decides when the lesson ends.
    public var otherOrders: Bool

    public init(question: String, verdict: String?, correct: String? = nil, yours: String? = nil, otherOrders: Bool = false) {
        self.question = question
        self.verdict = verdict
        self.correct = correct
        self.yours = yours
        self.otherOrders = otherOrders
    }
}

/// A sentence of a translation exercise; the grading fields once graded.
public struct TranslationSentence: Codable, Hashable, Sendable {
    public var sentence: String
    public var answer: String?
    public var verdict: String?
    public var correction: String?
    public var explanation: String?
    public var sample: String?

    public init(sentence: String, answer: String? = nil, verdict: String? = nil, correction: String? = nil,
                explanation: String? = nil, sample: String? = nil) {
        self.sentence = sentence
        self.answer = answer
        self.verdict = verdict
        self.correction = correction
        self.explanation = explanation
        self.sample = sample
    }
}

/// A translation exercise (`GET .../translations/{translation}`).
public struct TranslationDetail: Codable, Hashable, Identifiable, Sendable {
    public var uuid: String
    public var topic: String?
    public var level: String?
    public var graded: Bool
    public var score: Int?
    public var maxScore: Int?
    public var summary: String?
    public var sentences: [TranslationSentence]

    public var id: String { uuid }

    public init(uuid: String, topic: String? = nil, level: String? = nil, graded: Bool = false, score: Int? = nil,
                maxScore: Int? = nil, summary: String? = nil, sentences: [TranslationSentence]) {
        self.uuid = uuid
        self.topic = topic
        self.level = level
        self.graded = graded
        self.score = score
        self.maxScore = maxScore
        self.summary = summary
        self.sentences = sentences
    }
}

extension LingoClient {
    public func topics(_ profile: String) async throws -> TopicList {
        try await call("GET", profilePath(profile) + "/topics")
    }

    public func topic(_ profile: String, _ topic: String) async throws -> TopicDetail {
        try await call("GET", profilePath(profile) + "/topics/" + escaped(topic))
    }

    /// Plans a topic: the model plans the lessons and writes the first; the job's `subject` is the topic.
    public func planTopic(_ profile: String, focus: String, lessons: Int) async throws -> Job {
        struct Body: Encodable { let focus: String; let lessons: Int }
        return try await call("POST", profilePath(profile) + "/topics", body: Body(focus: focus, lessons: lessons))
    }

    /// Moves on to the step (the one after the current); a step already reached changes nothing.
    public func advanceTopic(_ profile: String, _ topic: String, to step: Int) async throws -> TopicDetail {
        struct Body: Encodable { let step: Int }
        return try await call("POST", profilePath(profile) + "/topics/" + escaped(topic) + "/advance", body: Body(step: step))
    }

    /// The cards to review after the lesson of the topic at `lesson` (its index in the plan).
    public func topicReview(_ profile: String, _ topic: String, lesson: Int) async throws -> StudySessionData {
        try await call("GET", profilePath(profile) + "/topics/" + escaped(topic) + "/review?lesson=\(lesson)")
    }

    /// Writes the next lesson of the topic now instead of overnight.
    public func writeTopicLesson(_ profile: String, _ topic: String) async throws -> Job {
        try await call("POST", profilePath(profile) + "/topics/" + escaped(topic) + "/write", body: EmptyBody())
    }

    /// Writes the report of a finished topic (again).
    public func writeTopicReport(_ profile: String, _ topic: String) async throws -> Job {
        try await call("POST", profilePath(profile) + "/topics/" + escaped(topic) + "/report", body: EmptyBody())
    }

    /// Records one answer and gets at once what the server can judge of it.
    public func checkAnswer(_ profile: String, _ lesson: String, _ answer: ExerciseAnswer) async throws -> CheckResult {
        try await call("POST", profilePath(profile) + "/lessons/" + escaped(lesson) + "/check", body: answer)
    }

    public func translation(_ profile: String, _ translation: String) async throws -> TranslationDetail {
        try await call("GET", profilePath(profile) + "/translations/" + escaped(translation))
    }

    /// Keeps the translations in the order of the sentences (nil for one not answered).
    public func saveTranslation(_ profile: String, _ translation: String, answers: [String?]) async throws -> TranslationDetail {
        struct Body: Encodable { let answers: [String?] }
        return try await call("PUT", profilePath(profile) + "/translations/" + escaped(translation) + "/answers",
                              body: Body(answers: answers))
    }

    /// Has the model grade the translations.
    public func gradeTranslation(_ profile: String, _ translation: String) async throws -> Job {
        try await call("POST", profilePath(profile) + "/translations/" + escaped(translation) + "/grade", body: EmptyBody())
    }
}
