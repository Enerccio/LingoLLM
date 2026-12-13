import Foundation
import XCTest
@testable import LingoClient

/// The readings in brackets as furigana, the cases of the server's `FuriganaTest`.
final class FuriganaTests: XCTestCase {
    /// The pieces as text: a word with its reading as `[word|reading]`.
    private func ruby(_ text: String) -> String {
        let units = Array(text.utf16)
        return Furigana.pieces(text).map { piece in
            let part = String(decoding: units[piece.range.location..<NSMaxRange(piece.range)], as: UTF16.self)
            return piece.reading.map { "[\(part)|\($0)]" } ?? part
        }.joined()
    }

    func testReadingsAfterWords() {
        XCTAssertEqual(ruby("普段（ふだん）、朝は何時（なんじ）に起（お）きますか？"), "[普段|ふだん]、朝は[何時|なんじ]に[起|お]きますか？")
        XCTAssertEqual(ruby("猫(ねこ)と珈琲（コーヒー）"), "[猫|ねこ]と[珈琲|コーヒー]")
        XCTAssertEqual(ruby("よかったら、一杯（いっぱい）おごらせてください。"), "よかったら、[一杯|いっぱい]おごらせてください。")
    }

    func testReadingSplitOverTheKanjiOfAWord() {
        XCTAssertEqual(ruby("食べ物（たべもの）が好き"), "[食|た]べ[物|もの]が好き")
        XCTAssertEqual(ruby("起きる（おきる）"), "[起|お]きる")
        XCTAssertEqual(ruby("今日はいい天気（てんき）"), "今日はいい[天気|てんき]")
    }

    func testOtherBracketsStay() {
        XCTAssertEqual(ruby("Japanese (日本語) is fun"), "Japanese (日本語) is fun")
        XCTAssertEqual(ruby("ねこ（cat）と（ねこ）"), "ねこ（cat）と（ねこ）")
        XCTAssertEqual(ruby("German text (ohne Kanji)"), "German text (ohne Kanji)")
        XCTAssertFalse(Furigana.hasReadings("German text (ohne Kanji)"))
        XCTAssertTrue(Furigana.hasReadings("お酒（さけ）"))
        XCTAssertEqual(Furigana.withoutReadings("どっちのお酒（さけ）がいいか"), "どっちのお酒がいいか")
    }
}
