import Foundation

// The JSON of LingoLLM's HTTP API (`manual/developer/api.md`), as the phone reads it. Fields the server may leave out are optional.

/// A language profile (`GET /api/v1/languages`).
public struct Profile: Codable, Hashable, Identifiable, Sendable {
    public var uuid: String
    public var template: String
    public var name: String?
    public var level: String?
    public var kanaInput: Bool?
    public var lastUsed: Bool?

    public var id: String { uuid }

    public init(uuid: String, template: String, name: String? = nil, level: String? = nil, kanaInput: Bool? = nil,
                lastUsed: Bool? = nil) {
        self.uuid = uuid
        self.template = template
        self.name = name
        self.level = level
        self.kanaInput = kanaInput
        self.lastUsed = lastUsed
    }

    /// What the profile is called on the screen.
    public var title: String { (name?.isEmpty == false ? name : nil) ?? template.capitalized }

    public var flag: String {
        switch template {
        case "JAPANESE": "🇯🇵"
        case "GERMAN": "🇩🇪"
        case "CZECH": "🇨🇿"
        default: "🌐"
        }
    }
}

// MARK: study

/// What can be studied now (`GET .../study`).
public struct StudyOverview: Codable, Hashable, Sendable {
    public var newCards: Int
    public var decks: [StudyBatch]
}

/// Which cards a session takes: `learn` the items never reviewed, `review` those reviewed before that are due.
public enum StudySet: String, Codable, Hashable, Sendable, CaseIterable {
    case learn, review

    public var title: String {
        switch self {
        case .learn: "Learn new items"
        case .review: "Review"
        }
    }
}

/// All due cards (`deck` nil) or a deck, with what a session of each set takes now.
public struct StudyBatch: Codable, Hashable, Identifiable, Sendable {
    public var deck: String?
    public var name: String
    public var cards: Int
    /// The cards reviewed before that are due.
    public var review: Int
    /// The cards never reviewed (at most the new cards of a session).
    public var learn: Int

    public var id: String { deck ?? "all" }
    public var total: Int { review + learn }

    public func count(_ set: StudySet) -> Int {
        set == .review ? review : learn
    }

    public init(deck: String?, name: String, cards: Int, review: Int, learn: Int) {
        self.deck = deck
        self.name = name
        self.cards = cards
        self.review = review
        self.learn = learn
    }

    private enum CodingKeys: String, CodingKey {
        case deck, name, cards, review, learn, due, new
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        deck = try container.decodeIfPresent(String.self, forKey: .deck)
        name = try container.decode(String.self, forKey: .name)
        cards = try container.decode(Int.self, forKey: .cards)
        // `due` and `new`: the names of an older server (and of an overview kept before)
        review = try container.decodeIfPresent(Int.self, forKey: .review)
            ?? container.decodeIfPresent(Int.self, forKey: .due) ?? 0
        learn = try container.decodeIfPresent(Int.self, forKey: .learn)
            ?? container.decodeIfPresent(Int.self, forKey: .new) ?? 0
    }

    public func encode(to encoder: Encoder) throws {
        var container = encoder.container(keyedBy: CodingKeys.self)
        try container.encode(deck, forKey: .deck)
        try container.encode(name, forKey: .name)
        try container.encode(cards, forKey: .cards)
        try container.encode(review, forKey: .review)
        try container.encode(learn, forKey: .learn)
    }
}

/// A study session as the server made it (`GET .../study/session`): the phone runs it by itself.
public struct StudySessionData: Codable, Hashable, Sendable {
    public var deck: String?
    /// The set of the session, nil for both.
    public var set: StudySet?
    public var name: String
    public var repeatFailed: Bool
    public var kanaInput: Bool
    public var kanaTable: [String: String]?
    public var created: String?
    public var cards: [StudyCard]

    public init(deck: String? = nil, set: StudySet? = nil, name: String, repeatFailed: Bool, kanaInput: Bool = false,
                kanaTable: [String: String]? = nil, created: String? = nil, cards: [StudyCard]) {
        self.deck = deck
        self.set = set
        self.name = name
        self.repeatFailed = repeatFailed
        self.kanaInput = kanaInput
        self.kanaTable = kanaTable
        self.created = created
        self.cards = cards
    }
}

/// The level and schedule of a card's way before an answer: what an undo puts back.
public struct CardState: Codable, Hashable, Sendable {
    public var level: String
    public var nextReview: String?
    public var lastReviewed: String?

    public init(level: String, nextReview: String? = nil, lastReviewed: String? = nil) {
        self.level = level
        self.nextReview = nextReview
        self.lastReviewed = lastReviewed
    }
}

public struct StudyCard: Codable, Hashable, Identifiable, Sendable {
    public var id: String
    public var type: String
    public var script: String?
    public var direction: String
    public var copy: Bool
    public var item: String?
    public var kind: String
    public var prompt: String
    public var front: [String]
    public var back: [String]
    public var level: String
    public var levelLabel: String
    public var before: CardState
    public var grammar: GrammarInfo?

    public init(id: String, type: String = "WORD", script: String? = nil, direction: String = "FORWARD", copy: Bool = false,
                item: String? = nil, kind: String = "", prompt: String = "", front: [String], back: [String],
                level: String = "NONE", levelLabel: String = "", before: CardState? = nil, grammar: GrammarInfo? = nil) {
        self.id = id
        self.type = type
        self.script = script
        self.direction = direction
        self.copy = copy
        self.item = item
        self.kind = kind
        self.prompt = prompt
        self.front = front
        self.back = back
        self.level = level
        self.levelLabel = levelLabel
        self.before = before ?? CardState(level: level)
        self.grammar = grammar
    }

    /// The name on the card: the writing of the item.
    public var name: String {
        if let grammar { return grammar.name }
        return direction == "REVERSE" ? (back.first ?? "") : (front.first ?? "")
    }
}

public struct GrammarInfo: Codable, Hashable, Sendable {
    public var name: String
    public var reading: String?
    public var meaning: String?
    public var clue: String?
    public var explanation: String?
    public var sentences: [GrammarSentence]

    public init(name: String, reading: String? = nil, meaning: String? = nil, clue: String? = nil, explanation: String? = nil,
                sentences: [GrammarSentence] = []) {
        self.name = name
        self.reading = reading
        self.meaning = meaning
        self.clue = clue
        self.explanation = explanation
        self.sentences = sentences
    }
}

/// An example sentence of a grammar point, a fill-in-the-blank review (Bunpro's way).
public struct GrammarSentence: Codable, Hashable, Sendable {
    public struct Segment: Codable, Hashable, Sendable {
        public var text: String
        public var blank: Bool

        public init(text: String, blank: Bool) {
            self.text = text
            self.blank = blank
        }
    }

    public struct NearMiss: Codable, Hashable, Sendable {
        public var answer: String
        public var nudge: String?

        public init(answer: String, nudge: String? = nil) {
            self.answer = answer
            self.nudge = nudge
        }
    }

    public var sentence: String
    public var segments: [Segment]
    /// The target, its parts separated by a space: what is typed.
    public var answer: String
    /// The translation cut at its bold parts: the odd pieces are bold (they translate the blank).
    public var translation: [String]
    public var hint: String?
    public var reading: String?
    public var cue: String?
    public var alternatives: [String]
    public var nearMisses: [NearMiss]

    public init(sentence: String, segments: [Segment], answer: String, translation: [String] = [], hint: String? = nil,
                reading: String? = nil, cue: String? = nil, alternatives: [String] = [], nearMisses: [NearMiss] = []) {
        self.sentence = sentence
        self.segments = segments
        self.answer = answer
        self.translation = translation
        self.hint = hint
        self.reading = reading
        self.cue = cue
        self.alternatives = alternatives
        self.nearMisses = nearMisses
    }

    /// How many parts the blank has.
    public var parts: Int { segments.filter(\.blank).count }

    /// The translation without its bold marks.
    public var plainTranslation: String { translation.joined() }

    /// The words of the translation that translate the blank (its bold pieces), nil when it has none.
    public var blankWords: String? {
        let bold = translation.enumerated().filter { $0.offset % 2 == 1 }.map(\.element).filter { !$0.isEmpty }
        return bold.isEmpty ? nil : bold.joined(separator: " … ")
    }
}

/// What the server did with an answer (`POST .../study/answers`).
public struct AnswerResult: Codable, Hashable, Sendable {
    public var id: String
    public var status: String
    public var before: String?
    public var after: String?
}

struct AnswerResults: Codable, Sendable {
    var answers: [AnswerResult]
}

// MARK: lessons

/// The lessons of a profile (`GET .../lessons`).
public struct LessonList: Codable, Hashable, Sendable {
    public var today: String?
    public var nextKind: String
    public var mistakes: Int
    public var lessons: [LessonSummary]
}

public struct LessonSummary: Codable, Hashable, Identifiable, Sendable {
    public var uuid: String
    public var title: String?
    public var kind: String
    public var kindLabel: String?
    public var day: String?
    public var finished: Bool
    public var items: Int
    public var created: String?

    public var id: String { uuid }
}

/// A text of an exercise with its annotations (furigana); `start` and `end` count UTF-16 code units.
public struct RichText: Codable, Hashable, Sendable {
    public struct Annotation: Codable, Hashable, Sendable {
        public var type: String?
        public var start: Int
        public var end: Int
        public var value: String?

        public init(type: String? = "furigana", start: Int, end: Int, value: String?) {
            self.type = type
            self.start = start
            self.end = end
            self.value = value
        }
    }

    public var text: String
    public var annotations: [Annotation]

    public init(text: String, annotations: [Annotation] = []) {
        self.text = text
        self.annotations = annotations
    }

    /// The text cut into runs, each with the reading over it (nil for none), in order.
    public var runs: [(text: String, reading: String?)] {
        let units = Array(text.utf16)
        var runs: [(String, String?)] = []
        var position = 0
        for annotation in annotations.filter({ $0.type == nil || $0.type == "furigana" }).sorted(by: { $0.start < $1.start }) {
            guard annotation.start >= position, annotation.end <= units.count, annotation.start < annotation.end else { continue }
            if annotation.start > position {
                runs.append((String(decoding: units[position..<annotation.start], as: UTF16.self), nil))
            }
            runs.append((String(decoding: units[annotation.start..<annotation.end], as: UTF16.self), annotation.value))
            position = annotation.end
        }
        if position < units.count {
            runs.append((String(decoding: units[position...], as: UTF16.self), nil))
        }
        return runs
    }
}

public struct LessonItem: Codable, Hashable, Sendable {
    public struct Outcome: Codable, Hashable, Sendable {
        public var correct: Bool
        public var before: String?
        public var after: String?
    }

    public var type: String
    public var role: String
    public var script: String?
    public var name: String
    public var reading: String?
    public var meaning: String?
    public var direction: String?
    public var outcome: Outcome?
}

public struct ExerciseGroup: Codable, Hashable, Sendable {
    public var instructions: RichText?
    public var text: RichText?
}

public struct IndexedText: Codable, Hashable, Sendable {
    public var index: Int
    public var text: RichText?

    public init(index: Int, text: RichText?) {
        self.index = index
        self.text = text
    }
}

public struct QuestionResult: Codable, Hashable, Sendable {
    public var verdict: String?
    public var feedback: String?
    public var correct: String?
    public var yours: String?
    /// `SERVER` (judged from the stored answer) or `LLM` (judged by the model: a written answer).
    public var gradedBy: String?

    public init(verdict: String?, feedback: String? = nil, correct: String? = nil, yours: String? = nil, gradedBy: String? = nil) {
        self.verdict = verdict
        self.feedback = feedback
        self.correct = correct
        self.yours = yours
        self.gradedBy = gradedBy
    }
}

/// A question of a lesson's exercises, without its correct answer.
public struct Question: Codable, Hashable, Identifiable, Sendable {
    public var uuid: String
    public var group: Int?
    /// `SINGLE`, `MULTIPLE`, `ORDER`, `WRITING` or `UNSUPPORTED`.
    public var kind: String
    public var instructions: RichText?
    public var passage: RichText?
    public var target: String?
    public var choices: [IndexedText]
    public var segments: [IndexedText]
    public var answer: String?
    public var dontKnow: Bool
    public var result: QuestionResult?

    public var id: String { uuid }

    public init(uuid: String, group: Int? = nil, kind: String, instructions: RichText? = nil, passage: RichText? = nil,
                target: String? = nil, choices: [IndexedText] = [], segments: [IndexedText] = [], answer: String? = nil,
                dontKnow: Bool = false, result: QuestionResult? = nil) {
        self.uuid = uuid
        self.group = group
        self.kind = kind
        self.instructions = instructions
        self.passage = passage
        self.target = target
        self.choices = choices
        self.segments = segments
        self.answer = answer
        self.dontKnow = dontKnow
        self.result = result
    }
}

public struct Exercises: Codable, Hashable, Sendable {
    public var groups: [ExerciseGroup]
    public var questions: [Question]
}

public struct Attempt: Codable, Hashable, Sendable {
    public var finished: Bool
    public var judged: Bool
    public var score: Int?
    public var maxScore: Int?
    public var correct: Int?
    public var partial: Int?
    public var summary: String?
}

/// One lesson (`GET .../lessons/{lesson}`).
public struct LessonDetail: Codable, Hashable, Identifiable, Sendable {
    public var uuid: String
    public var title: String?
    public var kind: String
    public var kindLabel: String?
    public var day: String?
    public var finished: Bool
    public var explanation: String?
    public var itemList: [LessonItem]
    public var exercises: Exercises?
    public var attempt: Attempt?

    public var id: String { uuid }
}

/// A lesson being written or exercises being judged.
public struct Job: Codable, Hashable, Sendable {
    public var id: String
    public var type: String
    public var state: String
    public var done: Int
    public var total: Int
    public var lesson: String?
    /// The topic or translation of a `TOPIC`, `REPORT` or `GRADE` job.
    public var subject: String?
    public var error: String?

    public var isOver: Bool { state != "working" }

    public init(id: String, type: String, state: String, done: Int = 0, total: Int = 0, lesson: String? = nil,
                subject: String? = nil, error: String? = nil) {
        self.id = id
        self.type = type
        self.state = state
        self.done = done
        self.total = total
        self.lesson = lesson
        self.subject = subject
        self.error = error
    }
}

/// One answer of an exercise for `PUT .../answers`.
public struct ExerciseAnswer: Codable, Hashable, Sendable {
    public var question: String
    public var answer: String?
    public var dontKnow: Bool

    public init(question: String, answer: String?, dontKnow: Bool) {
        self.question = question
        self.answer = answer
        self.dontKnow = dontKnow
    }
}

// MARK: the login

struct DeviceAuthorization: Codable, Sendable {
    var deviceCode: String
    var userCode: String
    var verificationUri: String
    var verificationUriComplete: String
    var expiresIn: Int
    var interval: Int

    enum CodingKeys: String, CodingKey {
        case deviceCode = "device_code", userCode = "user_code", verificationUri = "verification_uri",
             verificationUriComplete = "verification_uri_complete", expiresIn = "expires_in", interval
    }
}

/// The code the user approves on the server, and where.
public struct PairingCode: Sendable, Equatable {
    public let userCode: String
    public let link: String
    let deviceCode: String
    let expiresIn: Int
    let interval: Int
}

struct TokenResponse: Codable, Sendable {
    var accessToken: String
    var refreshToken: String
    var expiresIn: Int

    enum CodingKeys: String, CodingKey {
        case accessToken = "access_token", refreshToken = "refresh_token", expiresIn = "expires_in"
    }
}

struct OAuthError: Codable, Sendable {
    var error: String
    var errorDescription: String?

    enum CodingKeys: String, CodingKey {
        case error, errorDescription = "error_description"
    }
}

struct ApiErrorBody: Codable, Sendable {
    var error: String
}
