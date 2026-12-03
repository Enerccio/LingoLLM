import Foundation

/// Romaji to kana as WaniKani and Bunpro (and LingoLLM's `RomajiKana`) do it while the learner types: lower case to hiragana, a
/// word from a capital on stays Latin, a doubled consonant to a small っ, `nn` or `n'` (or `n` before a consonant) to ん. The table
/// is the server's (`kanaTable` of a session), so the phone converts as the browser does.
public struct RomajiKana: Sendable {
    private let table: [String: String]
    private let maxKey: Int

    public init(table: [String: String]) {
        self.table = table
        maxKey = table.keys.map(\.count).max() ?? 1
    }

    private static func isVowel(_ c: Character) -> Bool { "aiueo".contains(c) }
    private static func isLetter(_ c: Character) -> Bool { c.isASCII && c.isLetter }
    private static func isLower(_ c: Character) -> Bool { c.isASCII && c.isLowercase }

    /// Converts the romaji of the text; what is not romaji stays. While `typing`, a romaji at the end that may still grow stays.
    public func toKana(_ text: String, typing: Bool) -> String {
        let chars = Array(text)
        var out = ""
        var i = 0
        let length = chars.count
        func at(_ index: Int) -> Character? { index < length ? chars[index] : nil }
        while i < length {
            let c = chars[i]
            if c.isASCII && c.isUppercase {
                // a word from a capital on stays Latin
                var end = i + 1
                while end < length, Self.isLetter(chars[end]) || chars[end] == "'" { end += 1 }
                out += String(chars[i..<end])
                i = end
                continue
            }
            if !Self.isLetter(c), let last = out.last, Self.isLetter(last) {
                out.append(c)
                i += 1
                continue
            }
            let next = at(i + 1)
            if c == "n", !(next.map(Self.isVowel) ?? false), next != "y" {
                if next == "'" {
                    out += "ん"
                    i += 2
                } else if next == "n" {
                    let after = at(i + 2)
                    if after == nil && typing {
                        out += String(chars[i...])
                        break
                    }
                    out += "ん"
                    i += (after.map(Self.isVowel) ?? false) || after == "y" ? 1 : 2
                } else if next == nil {
                    out += typing ? "n" : "ん"
                    i += 1
                } else {
                    out += "ん"
                    i += 1
                }
                continue
            }
            let tch = c == "t" && next == "c" && at(i + 2) == "h"
            if tch || (Self.isLower(c) && !Self.isVowel(c) && c == next) {
                out += "っ"
                i += 1
                continue
            }
            var matched = 0
            var kana: String?
            var size = min(maxKey, length - i)
            while size > 0 {
                if let value = table[String(chars[i..<(i + size)])] {
                    kana = value
                    matched = size
                    break
                }
                size -= 1
            }
            if let kana {
                out += kana
                i += matched
            } else {
                out.append(c)
                i += 1
            }
        }
        return out
    }
}
