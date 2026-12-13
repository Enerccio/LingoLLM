import Foundation

/// The readings a model writes in brackets after a word, `普段（ふだん）` or `起（お）きる`: a port of the server's
/// `Furigana.bracketsToRuby`. The reading covers the word from a kanji up to the bracket, as long as it fits the word:
/// its kana must be in the reading at their places (`食べ物（たべもの）` gets たべ... over 食 and もの over 物, the べ
/// stays in the text). The longest such word wins. Brackets with anything else than kana and brackets after no kanji
/// stay as they are.
public enum Furigana {
    /// A part of the text (UTF-16 offsets): plain text, or kanji with the reading over them.
    public struct Piece: Equatable, Sendable {
        public let range: NSRange
        public let reading: String?

        public init(range: NSRange, reading: String?) {
            self.range = range
            self.reading = reading
        }
    }

    /// How far back a word with kanji before a reading in brackets may reach (kanji and okurigana).
    private static let maxWord = 10

    /// The parts of the text to show, in order; the brackets of the readings are left out. Text without a reading in
    /// brackets is one plain piece.
    public static func pieces(_ text: String) -> [Piece] {
        let units = Array(text.utf16)
        var out: [Piece] = []
        func plain(_ from: Int, _ to: Int) {
            if to > from { out.append(Piece(range: NSRange(location: from, length: to - from), reading: nil)) }
        }
        var copied = 0
        var i = 0
        while i < units.count {
            let open = units[i]
            let close: UInt16 = open == 0xFF08 ? 0xFF09 : open == 0x28 ? 0x29 : 0
            guard close != 0, let end = units[(i + 1)...].firstIndex(of: close) else {
                i += 1
                continue
            }
            let reading = Array(units[(i + 1)..<end])
            guard isKana(reading), let ruby = ruby(units, from: copied, bracket: i, reading: reading) else {
                i += 1
                continue
            }
            plain(copied, ruby.start)
            out += ruby.pieces
            i = end + 1
            copied = i
        }
        plain(copied, units.count)
        return out
    }

    /// Whether the text has a reading in brackets that `pieces` turns into furigana.
    public static func hasReadings(_ text: String) -> Bool {
        (text.contains("（") || text.contains("(")) && pieces(text).contains { $0.reading != nil }
    }

    /// The text without its readings in brackets.
    public static func withoutReadings(_ text: String) -> String {
        let units = Array(text.utf16)
        return pieces(text).map { String(decoding: units[$0.range.location..<NSMaxRange($0.range)], as: UTF16.self) }
            .joined()
    }

    private static func ruby(_ units: [UInt16], from: Int, bracket: Int, reading: [UInt16])
        -> (start: Int, pieces: [Piece])? {
        let limit = max(from, bracket - maxWord)
        var start = bracket
        while start > limit && isWordChar(units[start - 1]) {
            start -= 1
        }
        let normalized = hiragana(reading)
        // the longest word first: from the first kanji that starts a run of kanji
        for s in start..<bracket {
            if !isKanji(units[s]) || s > start && isKanji(units[s - 1]) {
                continue
            }
            if let pieces = fit(units, from: s, to: bracket, reading: reading, normalized: normalized) {
                return (s, pieces)
            }
        }
        return nil
    }

    /// The word as pieces with the reading split over its runs of kanji, nil when the reading does not fit it.
    private static func fit(_ units: [UInt16], from: Int, to: Int, reading: [UInt16], normalized: [UInt16]) -> [Piece]? {
        var runs: [Range<Int>] = []
        var pattern = "^"
        var i = from
        while i < to {
            let kanji = isKanji(units[i])
            var j = i
            while j < to && isKanji(units[j]) == kanji {
                j += 1
            }
            runs.append(i..<j)
            pattern += kanji ? "(.+?)"
                : "(" + NSRegularExpression.escapedPattern(for: String(decoding: hiragana(Array(units[i..<j])), as: UTF16.self)) + ")"
            i = j
        }
        pattern += "$"
        let subject = String(decoding: normalized, as: UTF16.self)
        guard let regex = try? NSRegularExpression(pattern: pattern),
              let match = regex.firstMatch(in: subject, range: NSRange(location: 0, length: normalized.count)) else {
            return nil
        }
        return runs.enumerated().map { index, run in
            let group = match.range(at: index + 1)
            let text = isKanji(units[run.lowerBound])
                ? String(decoding: reading[group.location..<NSMaxRange(group)], as: UTF16.self) : nil
            return Piece(range: NSRange(location: run.lowerBound, length: run.count), reading: text)
        }
    }

    private static func hiragana(_ units: [UInt16]) -> [UInt16] {
        units.map { $0 >= 0x30A1 && $0 <= 0x30F6 ? $0 - 0x60 : $0 }
    }

    private static func isKana(_ units: [UInt16]) -> Bool {
        !units.isEmpty && units.allSatisfy(isKanaUnit)
    }

    private static func isKanaUnit(_ c: UInt16) -> Bool {
        c >= 0x3041 && c <= 0x3096 || c >= 0x30A1 && c <= 0x30FA || c == 0x30FC
    }

    static func isKanji(_ c: UInt16) -> Bool {
        c >= 0x4E00 && c <= 0x9FFF || c >= 0x3400 && c <= 0x4DBF || c >= 0xF900 && c <= 0xFAFF
            || c >= 0x3005 && c <= 0x3007 || c == 0x303B
    }

    private static func isWordChar(_ c: UInt16) -> Bool {
        isKanji(c) || isKanaUnit(c)
    }
}
