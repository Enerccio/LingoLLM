import LingoClient
import SwiftUI

/// All due cards and the decks of the profile, each with what a session of each set takes now: **Learn new items** (never
/// reviewed) and **Review** (reviewed before, due).
struct StudyListView: View {
    let app: AppModel
    @State private var model: StudyListModel?
    @State private var session: StudySessionModel?
    @State private var opening: Opening?

    struct Opening: Equatable {
        let batch: String
        let set: StudySet
    }
    @State private var nothing = false

    var body: some View {
        NavigationStack {
            List {
                if let error = app.error {
                    Note(text: error, color: .red)
                }
                if let overview = model?.overview {
                    if model?.fromCache == true {
                        Text("Offline: the cards as they were read last.").font(.footnote).foregroundStyle(.secondary)
                    }
                    ForEach(overview.decks) { batch in
                        BatchRow(batch: batch, opening: opening?.batch == batch.id ? opening?.set : nil,
                                 offline: model?.fromCache == true) { set in
                            open(batch, set)
                        }
                    }
                } else if model?.loading == true {
                    ProgressView()
                } else {
                    Text("Nothing to study yet.").foregroundStyle(.secondary)
                }
            }
            .navigationTitle("Study")
            .toolbar {
                ToolbarItem(placement: .principal) { ProfileMenu(app: app) }
            }
            .safeAreaInset(edge: .bottom) { SyncStatus(app: app).padding(.bottom, 4) }
            .refreshable { await model?.load() }
            .task(id: app.profile?.uuid) {
                let model = StudyListModel(app: app)
                self.model = model
                await model.load()
            }
            .alert("Nothing to study now", isPresented: $nothing) {
                Button("OK", role: .cancel) {}
            }
            #if os(iOS)
            .fullScreenCover(item: $session, onDismiss: { Task { await model?.load() } }) { session in
                StudySessionView(model: session)
            }
            #else
            .sheet(item: $session, onDismiss: { Task { await model?.load() } }) { session in
                StudySessionView(model: session)
            }
            #endif
        }
    }

    private func open(_ batch: StudyBatch, _ set: StudySet) {
        guard opening == nil, let model else { return }
        opening = Opening(batch: batch.id, set: set)
        Task {
            let made = await model.session(batch, set)
            opening = nil
            if let made { session = made } else { nothing = true }
        }
    }
}

/// A batch with a button for each set: **Learn new items** with the count of items never reviewed, **Review** with the due ones.
struct BatchRow: View {
    let batch: StudyBatch
    /// The set whose session is being fetched.
    let opening: StudySet?
    let offline: Bool
    let open: (StudySet) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(batch.name).font(.headline).foregroundStyle(.primary)
                Spacer()
                Text("\(batch.cards) cards").font(.footnote).foregroundStyle(.secondary)
            }
            HStack(spacing: 12) {
                SetButton(set: .learn, value: batch.learn, color: .blue, opening: opening == .learn,
                          enabled: batch.learn > 0 || offline) { open(.learn) }
                SetButton(set: .review, value: batch.review, color: .orange, opening: opening == .review,
                          enabled: batch.review > 0 || offline) { open(.review) }
            }
        }
        .padding(.vertical, 4)
    }

    struct SetButton: View {
        let set: StudySet
        let value: Int
        let color: Color
        let opening: Bool
        let enabled: Bool
        let action: () -> Void

        var body: some View {
            Button(action: action) {
                HStack {
                    Text(set.title).font(.subheadline)
                    Spacer(minLength: 4)
                    if opening {
                        ProgressView()
                    } else {
                        Text("\(value)").font(.headline.monospacedDigit())
                            .foregroundStyle(value > 0 ? color : .secondary)
                    }
                }
                .frame(maxWidth: .infinity)
            }
            .buttonStyle(.bordered)
            .tint(color)
            .disabled(!enabled)
        }
    }
}

/// A study session: the card, **Show answer**, the grades; a typed review for grammar with sentences.
struct StudySessionView: View {
    @Bindable var model: StudySessionModel
    @Environment(\.dismiss) private var dismiss
    @State private var definition: GrammarInfo?
    @FocusState private var typing: Bool

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 20) {
                    if let card = model.current {
                        Text("\(model.session.remaining) left").font(.footnote).foregroundStyle(.secondary)
                        CardView(model: model, card: card, definition: $definition, typing: $typing)
                    } else {
                        Done(model: model)
                    }
                    if let last = model.lastText {
                        Text(last).font(.footnote).foregroundStyle(.secondary)
                    }
                }
                .padding()
            }
            .safeAreaInset(edge: .bottom) {
                Controls(model: model, typing: $typing).padding().background(.bar)
            }
            .navigationTitle(model.name)
            .inlineTitle()
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Close") { dismiss() }
                }
                ToolbarItem(placement: .primaryAction) {
                    Button {
                        Task { await model.undo() }
                    } label: {
                        Label("Undo", systemImage: "arrow.uturn.backward")
                    }
                    .disabled(!model.session.canUndo)
                }
            }
            .sheet(item: $definition) { grammar in
                NavigationStack {
                    ScrollView {
                        MarkdownView(grammar.explanation ?? "").padding()
                    }
                    .navigationTitle(grammar.name)
                    .inlineTitle()
                    .toolbar {
                        ToolbarItem(placement: .confirmationAction) { Button("Done") { definition = nil } }
                    }
                }
                .presentationDetents([.medium, .large])
            }
        }
    }

    struct Done: View {
        let model: StudySessionModel
        @Environment(\.dismiss) private var dismiss

        var body: some View {
            VStack(spacing: 12) {
                Image(systemName: "checkmark.circle.fill").font(.system(size: 56)).foregroundStyle(.green)
                Text("Done").font(.title.bold())
                Text("\(model.session.studied) studied, \(model.session.failed) failed").foregroundStyle(.secondary)
                Button("Close") { dismiss() }.buttonStyle(.borderedProminent)
            }
            .padding(.top, 60)
        }
    }
}

extension GrammarInfo: Identifiable {
    public var id: String { name }
}

/// The card: what it is, the question, and once shown the answer.
struct CardView: View {
    @Bindable var model: StudySessionModel
    let card: StudyCard
    @Binding var definition: GrammarInfo?
    var typing: FocusState<Bool>.Binding

    var body: some View {
        VStack(spacing: 14) {
            Text(card.kind).font(.footnote).foregroundStyle(.secondary)
            if let sentence = model.sentence {
                TypedReview(model: model, card: card, sentence: sentence, typing: typing)
            } else {
                ForEach(Array(card.front.enumerated()), id: \.offset) { index, line in
                    Text(line).font(index == 0 ? .system(size: 44, weight: .medium) : .title3)
                        .multilineTextAlignment(.center).textSelection(.enabled)
                }
                Text(card.prompt).font(.footnote).foregroundStyle(.secondary)
                if model.session.isRepeat {
                    Text("Again: you failed it before.").font(.footnote).foregroundStyle(.red)
                }
                if model.answerShown {
                    Divider()
                    ForEach(Array(card.back.enumerated()), id: \.offset) { index, line in
                        Text(line).font(index == 0 ? .title2 : .body).multilineTextAlignment(.center).textSelection(.enabled)
                    }
                }
            }
            if model.answerShown, let grammar = card.grammar, grammar.explanation?.isEmpty == false {
                Button {
                    definition = grammar
                } label: {
                    Label("Definition", systemImage: "book.pages")
                }
                .buttonStyle(.bordered)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(20)
        .background(.background.secondary, in: RoundedRectangle(cornerRadius: 16))
    }
}

/// A sentence with the grammar blanked, the hints and the answer field; after the check the whole sentence.
struct TypedReview: View {
    @Bindable var model: StudySessionModel
    let card: StudyCard
    let sentence: GrammarSentence
    var typing: FocusState<Bool>.Binding

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            if let cue = sentence.cue {
                Text(cue).font(.caption).padding(.horizontal, 8).padding(.vertical, 2)
                    .background(.tint.opacity(0.15), in: Capsule())
            }
            sentenceText.font(.title2).textSelection(.enabled)
            if let hint = sentence.hint {
                Text("(\(hint))").font(.callout).foregroundStyle(.secondary)
            }
            hints
            if sentence.parts > 1 {
                Text("The grammar is in \(sentence.parts) parts: type them with a space between them.")
                    .font(.footnote).foregroundStyle(.secondary)
            }
            if model.session.isRepeat {
                Text("Again: you failed it before.").font(.footnote).foregroundStyle(.red)
            }
            HStack {
                TextField("Type the missing part", text: Binding(get: { model.typed }, set: { model.typing($0) }))
                    .plainInput()
                    .textFieldStyle(.roundedBorder)
                    .focused(typing)
                    .onSubmit { model.check() }
                    .disabled(model.answerShown)
                if model.kanaInput {
                    Toggle(isOn: $model.kanaOn) { Text("あ") }.toggleStyle(.button).disabled(model.answerShown)
                }
            }
            message
            if model.answerShown {
                Divider()
                Text(sentence.sentence).font(.title3).textSelection(.enabled)
                if let reading = sentence.reading { Text(reading).foregroundStyle(.secondary) }
                Text(sentence.plainTranslation).foregroundStyle(.secondary)
                if let grammar = card.grammar {
                    Text(grammar.name + (grammar.reading.map { " (\($0))" } ?? "")).font(.headline)
                    if let meaning = grammar.meaning { Text(meaning) }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .onAppear { typing.wrappedValue = true }
    }

    /// The sentence with the blank: the typed answer in it once checked, coloured by the verdict.
    private var sentenceText: Text {
        var filled = false
        return sentence.segments.reduce(Text("")) { text, segment in
            guard segment.blank else { return text + Text(segment.text) }
            if model.answerShown {
                return text + Text(segment.text).foregroundColor(model.message == .right ? .green : .red).bold().underline()
            }
            if !filled, !model.typed.isEmpty, model.message != nil {
                filled = true
                return text + Text(model.typed).foregroundColor(color).underline()
            }
            return text + Text(" ＿＿＿ ").foregroundColor(.accentColor)
        }
    }

    private var color: Color {
        switch model.message {
        case .right: .green
        case .nearMiss: .orange
        default: .red
        }
    }

    @ViewBuilder private var hints: some View {
        let level = model.hintLevel
        VStack(alignment: .leading, spacing: 4) {
            if level == 1 {
                Text(sentence.blankWords ?? sentence.plainTranslation).foregroundStyle(.secondary)
            } else if level >= 2, !sentence.plainTranslation.isEmpty {
                sentence.translation.enumerated().reduce(Text("")) { text, piece in
                    text + (piece.offset % 2 == 1 ? Text(piece.element).bold() : Text(piece.element))
                }
                .foregroundStyle(.secondary)
            }
            if level >= 3, let clue = card.grammar?.clue ?? card.grammar?.meaning {
                Label(clue, systemImage: "lightbulb").font(.callout).foregroundStyle(.secondary)
            }
            Button {
                model.nextHint()
            } label: {
                Label("Hint " + String(repeating: "●", count: level) + String(repeating: "○", count: StudySessionModel.hintLevels - 1 - level),
                      systemImage: "lightbulb")
            }
            .font(.footnote)
            .buttonStyle(.borderless)
        }
    }

    @ViewBuilder private var message: some View {
        switch model.message {
        case .right: Note(text: "Correct", color: .green)
        case .retry: Note(text: "Not quite: correct it and check again (the same answer again counts as wrong).", color: .red)
        case .wrong(let answer): Note(text: "Wrong · your answer: \(answer)", color: .red)
        case .nearMiss(let nudge): Note(text: nudge ?? "Good, but another grammar point is asked for.", color: .orange)
        case nil: EmptyView()
        }
    }
}

/// The buttons under the card: Show answer, Check, the grades or Next.
struct Controls: View {
    let model: StudySessionModel
    var typing: FocusState<Bool>.Binding

    var body: some View {
        if let card = model.current {
            if model.sentence != nil && !model.answerShown {
                Button {
                    model.check()
                } label: {
                    Text("Check").frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .controlSize(.large)
                .disabled(model.typed.trimmingCharacters(in: .whitespaces).isEmpty)
            } else if !model.answerShown {
                Button {
                    model.showAnswer()
                } label: {
                    Text("Show answer").frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .controlSize(.large)
            } else if model.typedGrade == .fail {
                Button {
                    Task { await model.next() }
                } label: {
                    Text("Next").frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .controlSize(.large)
            } else {
                HStack(spacing: 8) {
                    ForEach(StudyGrade.allCases, id: \.self) { grade in
                        if !(model.sentence != nil && grade == .fail) {
                            Button {
                                typing.wrappedValue = false
                                Task { await model.answer(grade) }
                            } label: {
                                Text(grade.label).frame(maxWidth: .infinity)
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(tint(grade, suggested: model.typedGrade))
                            .controlSize(.large)
                        }
                    }
                }
                .id(card.id)
            }
        }
    }

    private func tint(_ grade: StudyGrade, suggested: StudyGrade?) -> Color {
        if let suggested, suggested != grade { return .gray }
        switch grade {
        case .fail: return .red
        case .hard: return .gray
        case .normal: return .blue
        case .easy: return .green
        }
    }
}
