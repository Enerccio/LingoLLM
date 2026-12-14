import LingoClient
import SwiftUI
#if canImport(UIKit)
import UIKit
#endif

/// Markdown as the explanations of lessons and grammar points have it: headings, lists, quotes and paragraphs, with the inline
/// marks (bold, italics, code, links) of each block. Tables and HTML are shown as text.
public struct MarkdownView: View {
    let text: String

    public init(_ text: String) {
        self.text = text
    }

    enum Block: Hashable {
        case heading(Int, String)
        case bullet(String)
        case numbered(String, String)
        case quote(String)
        case code(String)
        case paragraph(String)
        case rule
    }

    static func blocks(_ text: String) -> [Block] {
        var blocks: [Block] = []
        var paragraph: [String] = []
        var code: [String]?
        func flush() {
            if !paragraph.isEmpty {
                blocks.append(.paragraph(paragraph.joined(separator: " ")))
                paragraph = []
            }
        }
        for raw in text.components(separatedBy: .newlines) {
            let line = raw.trimmingCharacters(in: .whitespaces)
            if line.hasPrefix("```") {
                if let lines = code {
                    blocks.append(.code(lines.joined(separator: "\n")))
                    code = nil
                } else {
                    flush()
                    code = []
                }
                continue
            }
            if code != nil {
                code?.append(raw)
                continue
            }
            if line.isEmpty {
                flush()
            } else if line.hasPrefix("#") {
                flush()
                let level = line.prefix { $0 == "#" }.count
                blocks.append(.heading(level, line.dropFirst(level).trimmingCharacters(in: .whitespaces)))
            } else if line == "---" || line == "***" {
                flush()
                blocks.append(.rule)
            } else if line.hasPrefix("- ") || line.hasPrefix("* ") || line.hasPrefix("+ ") {
                flush()
                blocks.append(.bullet(String(line.dropFirst(2))))
            } else if let dot = line.firstIndex(of: "."), line[..<dot].allSatisfy(\.isNumber), !line[..<dot].isEmpty,
                      line[line.index(after: dot)...].hasPrefix(" ") {
                flush()
                blocks.append(.numbered(String(line[..<dot]), line[line.index(after: dot)...].trimmingCharacters(in: .whitespaces)))
            } else if line.hasPrefix(">") {
                flush()
                blocks.append(.quote(line.dropFirst().trimmingCharacters(in: .whitespaces)))
            } else {
                paragraph.append(line)
            }
        }
        if let code { blocks.append(.code(code.joined(separator: "\n"))) }
        flush()
        return blocks
    }

    static func inline(_ text: String) -> AttributedString {
        (try? AttributedString(markdown: text, options: .init(interpretedSyntax: .inlineOnlyPreservingWhitespace)))
            ?? AttributedString(text)
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            ForEach(Array(Self.blocks(text).enumerated()), id: \.offset) { _, block in
                switch block {
                case .heading(let level, let text):
                    InlineText(text, style: level <= 2 ? (level <= 1 ? .title2 : .title3) : .headline, bold: level <= 2)
                case .bullet(let text):
                    HStack(alignment: .firstTextBaseline, spacing: 6) {
                        Text("•")
                        InlineText(text)
                    }
                case .numbered(let number, let text):
                    HStack(alignment: .firstTextBaseline, spacing: 6) {
                        Text(number + ".").monospacedDigit()
                        InlineText(text)
                    }
                case .quote(let text):
                    InlineText(text, italic: true, color: .secondary).padding(.leading, 10)
                        .overlay(alignment: .leading) { Rectangle().fill(.tint).frame(width: 3) }
                case .code(let text):
                    Text(text).font(.callout.monospaced()).padding(8).frame(maxWidth: .infinity, alignment: .leading)
                        .background(.quaternary, in: RoundedRectangle(cornerRadius: 6))
                case .paragraph(let text):
                    InlineText(text)
                case .rule:
                    Divider()
                }
            }
        }
        .textSelection(.enabled)
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// The colour of a text that may carry furigana (a `UILabel` draws those, which takes no SwiftUI style).
public enum TextColor: Sendable {
    case primary, secondary, accent

    var color: Color {
        switch self {
        case .primary: .primary
        case .secondary: .secondary
        case .accent: .accentColor
        }
    }
}

/// A text of an exercise with its furigana over the words (on a Mac in brackets after them).
public struct RubyText: View {
    let text: RichText
    let style: Font.TextStyle
    let color: TextColor

    public init(_ text: RichText, font style: Font.TextStyle = .body, color: TextColor = .primary) {
        self.text = text
        self.style = style
        self.color = color
    }

    public var body: some View {
        #if canImport(UIKit)
        if text.runs.contains(where: { !($0.reading ?? "").isEmpty }) {
            let label = FuriganaText.ruby(text.runs.map { run in
                (NSAttributedString(string: run.text, attributes: FuriganaText.attributes(style: style, color: color)),
                 run.reading)
            })
            FuriganaLabel(text: label).furiganaBaseline(label)
        } else {
            Text(text.text).font(.system(style)).foregroundStyle(color.color)
        }
        #else
        text.runs.reduce(Text("")) { result, run in
            var piece = result + Text(run.text).font(.system(style))
            if let reading = run.reading, !reading.isEmpty {
                piece = piece + Text("(\(reading))").font(.caption).foregroundColor(.secondary)
            }
            return piece
        }
        .foregroundStyle(color.color)
        #endif
    }
}

/// A line of Markdown (bold, italics, code, links) whose readings in brackets (`一杯（いっぱい）`) become furigana over
/// the kanji, as `Furigana.bracketsToRuby` does on the web. Text without them is a plain `Text`.
struct InlineText: View {
    let text: String
    let style: Font.TextStyle
    let bold: Bool
    let italic: Bool
    let color: TextColor

    init(_ text: String, style: Font.TextStyle = .body, bold: Bool = false, italic: Bool = false,
         color: TextColor = .primary) {
        self.text = text
        self.style = style
        self.bold = bold
        self.italic = italic
        self.color = color
    }

    var body: some View {
        #if canImport(UIKit)
        if Furigana.hasReadings(text) {
            let label = FuriganaText.markdown(MarkdownView.inline(text), style: style, bold: bold, italic: italic,
                                              color: color)
            FuriganaLabel(text: label).furiganaBaseline(label)
        } else {
            plain
        }
        #else
        plain
        #endif
    }

    private var plain: some View {
        Text(MarkdownView.inline(text)).font(.system(style)).bold(bold).italic(italic).foregroundStyle(color.color)
    }
}

#if canImport(UIKit)
/// The attributed strings of `FuriganaLabel`: the fonts of a text style and the ruby of Core Text.
enum FuriganaText {
    static func uiStyle(_ style: Font.TextStyle) -> UIFont.TextStyle {
        switch style {
        case .largeTitle: .largeTitle
        case .title: .title1
        case .title2: .title2
        case .title3: .title3
        case .headline: .headline
        case .subheadline: .subheadline
        case .callout: .callout
        case .footnote: .footnote
        case .caption: .caption1
        case .caption2: .caption2
        default: .body
        }
    }

    static func font(_ style: Font.TextStyle, bold: Bool = false, italic: Bool = false, code: Bool = false) -> UIFont {
        var font = UIFont.preferredFont(forTextStyle: uiStyle(style))
        if code {
            font = UIFont.monospacedSystemFont(ofSize: font.pointSize, weight: .regular)
        }
        var traits = font.fontDescriptor.symbolicTraits
        if bold { traits.insert(.traitBold) }
        if italic { traits.insert(.traitItalic) }
        if let descriptor = font.fontDescriptor.withSymbolicTraits(traits) {
            font = UIFont(descriptor: descriptor, size: 0)
        }
        return font
    }

    static func uiColor(_ color: TextColor) -> UIColor {
        switch color {
        case .primary: .label
        case .secondary: .secondaryLabel
        case .accent: .tintColor
        }
    }

    static func attributes(style: Font.TextStyle, bold: Bool = false, italic: Bool = false, code: Bool = false,
                           color: TextColor) -> [NSAttributedString.Key: Any] {
        [.font: font(style, bold: bold, italic: italic, code: code), .foregroundColor: uiColor(color)]
    }

    /// Markdown parsed inline, with the readings in brackets as ruby.
    static func markdown(_ text: AttributedString, style: Font.TextStyle, bold: Bool, italic: Bool,
                         color: TextColor) -> NSAttributedString {
        let styled = NSMutableAttributedString()
        for run in text.runs {
            let intent = run.inlinePresentationIntent ?? []
            var attributes = attributes(style: style, bold: bold || intent.contains(.stronglyEmphasized),
                                        italic: italic || intent.contains(.emphasized), code: intent.contains(.code),
                                        color: color)
            if run.link != nil { attributes[.foregroundColor] = UIColor.link }
            styled.append(NSAttributedString(string: String(text[run.range].characters), attributes: attributes))
        }
        return ruby(Furigana.pieces(styled.string).map { piece in
            (styled.attributedSubstring(from: piece.range), piece.reading)
        })
    }

    /// The parts one after another, the reading of each as ruby over it.
    static func ruby(_ parts: [(NSAttributedString, String?)]) -> NSAttributedString {
        let out = NSMutableAttributedString()
        for (text, reading) in parts {
            let part = NSMutableAttributedString(attributedString: text)
            if let reading, !reading.isEmpty {
                let annotation = CTRubyAnnotationCreateWithAttributes(
                    .auto, .auto, .before, reading as CFString,
                    [kCTRubyAnnotationSizeFactorAttributeName: 0.5] as CFDictionary)
                part.addAttribute(NSAttributedString.Key(kCTRubyAnnotationAttributeName as String), value: annotation,
                                  range: NSRange(location: 0, length: part.length))
            }
            out.append(part)
        }
        if out.length > 0, let font = out.attribute(.font, at: 0, effectiveRange: nil) as? UIFont {
            let paragraph = NSMutableParagraphStyle()
            paragraph.minimumLineHeight = lineHeight(font)
            paragraph.lineBreakMode = .byWordWrapping
            out.addAttribute(.paragraphStyle, value: paragraph, range: NSRange(location: 0, length: out.length))
        }
        return out
    }

    /// The height of a line with room for the ruby over it (UIKit puts the room above the text).
    static func lineHeight(_ font: UIFont) -> CGFloat {
        ceil(font.lineHeight + font.pointSize * 0.55)
    }

    /// Where the first baseline is in a `FuriganaLabel` of this text, for the bullets beside it.
    static func firstBaseline(_ text: NSAttributedString) -> CGFloat? {
        guard text.length > 0, let font = text.attribute(.font, at: 0, effectiveRange: nil) as? UIFont else { return nil }
        return lineHeight(font) + font.descender
    }
}

/// A `UILabel` in SwiftUI, for text with ruby, which SwiftUI's `Text` does not draw. It wraps to the width it is
/// offered.
struct FuriganaLabel: UIViewRepresentable {
    let text: NSAttributedString

    func makeUIView(context: Context) -> UILabel {
        let label = UILabel()
        label.numberOfLines = 0
        label.lineBreakMode = .byWordWrapping
        label.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        label.setContentHuggingPriority(.defaultLow, for: .horizontal)
        return label
    }

    func updateUIView(_ label: UILabel, context: Context) {
        label.attributedText = text
    }

    func sizeThatFits(_ proposal: ProposedViewSize, uiView label: UILabel, context: Context) -> CGSize? {
        let offered = proposal.width.flatMap { $0.isFinite ? $0 : nil }
        label.preferredMaxLayoutWidth = offered ?? 0
        let size = label.sizeThatFits(CGSize(width: offered ?? .greatestFiniteMagnitude,
                                             height: .greatestFiniteMagnitude))
        return CGSize(width: min(ceil(size.width), offered ?? .greatestFiniteMagnitude), height: ceil(size.height))
    }
}

extension View {
    /// Aligns the first baseline of a `FuriganaLabel` with the text beside it.
    func furiganaBaseline(_ text: NSAttributedString) -> some View {
        alignmentGuide(.firstTextBaseline) { dimensions in
            FuriganaText.firstBaseline(text) ?? dimensions[.firstTextBaseline]
        }
    }
}
#endif

/// Lays its views out in lines, as words wrap: the pieces of a word order exercise.
public struct FlowLayout: Layout {
    var spacing: CGFloat = 8

    public init(spacing: CGFloat = 8) {
        self.spacing = spacing
    }

    public func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.width ?? .infinity
        var x: CGFloat = 0, y: CGFloat = 0, line: CGFloat = 0, widest: CGFloat = 0
        for view in subviews {
            let size = view.sizeThatFits(.unspecified)
            if x > 0 && x + size.width > width {
                y += line + spacing
                x = 0
                line = 0
            }
            x += size.width + spacing
            line = max(line, size.height)
            widest = max(widest, x - spacing)
        }
        return CGSize(width: proposal.width ?? widest, height: y + line)
    }

    public func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var x = bounds.minX, y = bounds.minY, line: CGFloat = 0
        for view in subviews {
            let size = view.sizeThatFits(.unspecified)
            if x > bounds.minX && x + size.width > bounds.maxX {
                y += line + spacing
                x = bounds.minX
                line = 0
            }
            view.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(size))
            x += size.width + spacing
            line = max(line, size.height)
        }
    }
}

/// A short line in a colour: what the app says after a check.
struct Note: View {
    let text: String
    let color: Color

    var body: some View {
        Text(text).font(.callout).foregroundStyle(color).frame(maxWidth: .infinity, alignment: .leading)
    }
}

extension View {
    /// A text field that types a language: no capitals, no corrections (romaji must stay as typed).
    func plainInput() -> some View {
        #if os(iOS)
        return self.textInputAutocapitalization(.never).autocorrectionDisabled()
        #else
        return self.autocorrectionDisabled()
        #endif
    }

    func inlineTitle() -> some View {
        #if os(iOS)
        return self.navigationBarTitleDisplayMode(.inline)
        #else
        return self
        #endif
    }

    /// The keyboard of the fields inside goes away when the content is scrolled, and Done above it hides it. Once per
    /// navigation stack (the Done would come twice). For a sheet or a full screen: iOS shows no keyboard toolbar on the
    /// root screen of a tab, which only uses `scrollDismissesKeyboard`.
    func dismissesKeyboard() -> some View {
        #if os(iOS)
        return self.scrollDismissesKeyboard(.interactively)
            .toolbar {
                ToolbarItemGroup(placement: .keyboard) {
                    Spacer()
                    Button("Done") { hideKeyboard() }
                }
            }
        #else
        return self
        #endif
    }
}

/// Hides the keyboard, whichever field has it: before a button sends what was typed.
@MainActor func hideKeyboard() {
    #if os(iOS)
    UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
    #endif
}
