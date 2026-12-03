import Foundation

/// The checks of a typed grammar answer, as the server's `GrammarSentence` makes them: the target, its reading or an alternative,
/// compared without case, width forms (NFKC), the punctuation around it and with runs of spaces as one; without the spaces
/// between the parts too.
public enum AnswerCheck {
    public static let partSeparator = "…"

    /// What a typed answer is.
    public enum Verdict: Equatable, Sendable {
        case right
        /// Good language but another grammar point: the learner is nudged and tries again.
        case nearMiss(nudge: String?)
        case wrong
    }

    public static func check(_ answer: String, sentence: GrammarSentence) -> Verdict {
        if matches(answer, sentence: sentence) { return .right }
        if let miss = sentence.nearMisses.first(where: { matchesParts(answer, split($0.answer)) }) {
            return .nearMiss(nudge: miss.nudge)
        }
        return .wrong
    }

    public static func matches(_ answer: String, sentence: GrammarSentence) -> Bool {
        if matchesParts(answer, split(sentence.answer.replacingOccurrences(of: " ", with: partSeparator))) { return true }
        if let reading = sentence.reading, matchesParts(answer, split(reading)) { return true }
        return sentence.alternatives.contains { matchesParts(answer, split($0)) }
    }

    static func split(_ value: String) -> [String] {
        value.replacingOccurrences(of: "...", with: partSeparator)
            .components(separatedBy: partSeparator)
            .map { $0.trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty }
    }

    private static func matchesParts(_ answer: String, _ parts: [String]) -> Bool {
        guard !parts.isEmpty else { return false }
        let expected = normalize(parts.joined(separator: " "))
        let typed = normalize(answer)
        return typed == expected || typed.replacingOccurrences(of: " ", with: "") == expected.replacingOccurrences(of: " ", with: "")
    }

    private static let edges: CharacterSet = {
        var set = CharacterSet.punctuationCharacters
        set.formUnion(.whitespacesAndNewlines)
        // what Java's \p{Punct} has besides the punctuation of Unicode
        set.formUnion(CharacterSet(charactersIn: "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~"))
        return set
    }()

    static func normalize(_ text: String) -> String {
        var value = text.precomposedStringWithCompatibilityMapping
            .replacingOccurrences(of: partSeparator, with: " ")
            .lowercased()
        value = value.components(separatedBy: .whitespacesAndNewlines).filter { !$0.isEmpty }.joined(separator: " ")
        return value.trimmingCharacters(in: edges)
    }
}
