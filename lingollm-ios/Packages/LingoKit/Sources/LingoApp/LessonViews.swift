import LingoClient
import SwiftUI

/// The lessons of the profile and writing a new one.
struct LessonsView: View {
    let app: AppModel
    @State private var model: LessonsModel?
    @State private var path: [String] = []

    var body: some View {
        NavigationStack(path: $path) {
            List {
                if let error = app.error {
                    Note(text: error, color: .red)
                }
                if let model {
                    WriteSection(model: model, app: app)
                    if let list = model.list {
                        Section("Lessons") {
                            ForEach(list.lessons) { lesson in
                                NavigationLink(value: lesson.uuid) {
                                    LessonRow(lesson: lesson, today: lesson.uuid == list.today)
                                }
                            }
                            if list.lessons.isEmpty {
                                Text("No lessons yet.").foregroundStyle(.secondary)
                            }
                        }
                    } else if model.loading {
                        ProgressView()
                    }
                }
            }
            .scrollDismissesKeyboard(.interactively)
            .navigationTitle("Lessons")
            .toolbar {
                ToolbarItem(placement: .principal) { ProfileMenu(app: app) }
            }
            .navigationDestination(for: String.self) { uuid in
                LessonView(app: app, lesson: uuid, onChange: { Task { await model?.load() } })
            }
            .refreshable { await model?.load() }
            .task(id: app.profile?.uuid) {
                let model = LessonsModel(app: app)
                self.model = model
                path = []
                await model.load()
            }
            .onChange(of: model?.written) { _, written in
                if let written {
                    path.append(written)
                    model?.written = nil
                }
            }
        }
    }
}

struct WriteSection: View {
    @Bindable var model: LessonsModel
    let app: AppModel

    var body: some View {
        Section {
            if let job = model.writing {
                VStack(alignment: .leading, spacing: 8) {
                    Text("The model is writing the lesson…").font(.headline)
                    if job.total > 0 {
                        ProgressView(value: Double(job.done), total: Double(job.total)) {
                            Text("\(job.done) of \(job.total) exercises")
                        }
                    } else {
                        ProgressView().frame(maxWidth: .infinity, alignment: .leading)
                    }
                    Button("Stop", role: .destructive) { Task { await model.stopWriting() } }
                }
            } else if let list = model.list {
                TextField("What to focus on (optional)", text: $model.focus, axis: .vertical)
                Button {
                    hideKeyboard()
                    Task { await model.write() }
                } label: {
                    Label(list.today == nil ? "Write today's lesson" : "Write an extra lesson", systemImage: "sparkles")
                }
                if list.mistakes > 0 {
                    Button {
                        Task { await model.write(kind: "MISTAKES") }
                    } label: {
                        Label("Practise \(list.mistakes) mistakes", systemImage: "arrow.counterclockwise")
                    }
                }
            }
        } footer: {
            if model.writing == nil, model.list != nil {
                Text("Writing takes the model a minute or two. You can keep studying meanwhile.")
            }
        }
    }
}

struct LessonRow: View {
    let lesson: LessonSummary
    let today: Bool

    var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(lesson.title ?? "Lesson").font(.headline)
                Text([today ? "Today" : lesson.day, lesson.kindLabel].compactMap { $0 }.joined(separator: " · "))
                    .font(.footnote).foregroundStyle(.secondary)
            }
            Spacer()
            if lesson.finished {
                Image(systemName: "checkmark.circle.fill").foregroundStyle(.green)
            }
        }
    }
}

/// A lesson: the explanation and what it is about, then the exercises or their results.
struct LessonView: View {
    let app: AppModel
    @State private var model: LessonModel
    let onChange: () -> Void
    @State private var exercising = false

    init(app: AppModel, lesson: String, onChange: @escaping () -> Void) {
        self.app = app
        _model = State(initialValue: LessonModel(app: app, lesson: lesson))
        self.onChange = onChange
    }

    var body: some View {
        ScrollView {
            if let lesson = model.lesson {
                VStack(alignment: .leading, spacing: 20) {
                    if let explanation = lesson.explanation {
                        MarkdownView(explanation)
                    }
                    ItemsView(items: lesson.itemList)
                    if model.showsResults {
                        ResultsView(model: model)
                    }
                }
                .padding()
            } else if model.loading {
                ProgressView().padding(.top, 60)
            }
        }
        .navigationTitle(model.lesson?.title ?? "Lesson")
        .inlineTitle()
        .safeAreaInset(edge: .bottom) {
            if let lesson = model.lesson, !model.questions.isEmpty {
                Button {
                    if model.showsResults { model.startOver() }
                    exercising = true
                } label: {
                    Text(model.showsResults ? "Repeat the exercises"
                         : lesson.attempt?.finished == false ? "Continue the exercises" : "Start the exercises")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .controlSize(.large)
                .padding()
                .background(.bar)
            }
        }
        .task { await model.load() }
        #if os(iOS)
        .fullScreenCover(isPresented: $exercising, onDismiss: onChange) {
            ExercisesView(model: model)
        }
        #else
        .sheet(isPresented: $exercising, onDismiss: onChange) {
            ExercisesView(model: model)
        }
        #endif
    }
}

struct ItemsView: View {
    let items: [LessonItem]

    var body: some View {
        if !items.isEmpty {
            VStack(alignment: .leading, spacing: 8) {
                ForEach(["NEW", "REVIEW"], id: \.self) { role in
                    let some = items.filter { $0.role == role }
                    if !some.isEmpty {
                        Text(role == "NEW" ? "New" : "Review").font(.headline)
                        ForEach(Array(some.enumerated()), id: \.offset) { _, item in
                            HStack(alignment: .firstTextBaseline) {
                                Text(item.name).font(.title3)
                                if let reading = item.reading, reading != item.name {
                                    Text(reading).foregroundStyle(.secondary)
                                }
                                Spacer()
                                if let meaning = item.meaning {
                                    Text(meaning).font(.callout).foregroundStyle(.secondary).multilineTextAlignment(.trailing)
                                }
                                if let outcome = item.outcome {
                                    Image(systemName: outcome.correct ? "checkmark.circle" : "xmark.circle")
                                        .foregroundStyle(outcome.correct ? .green : .red)
                                }
                            }
                        }
                    }
                }
            }
            .padding()
            .background(.background.secondary, in: RoundedRectangle(cornerRadius: 12))
        }
    }
}

/// The score and every question with its verdict, the right answer and the feedback.
struct ResultsView: View {
    let model: LessonModel

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            if let attempt = model.lesson?.attempt, let score = attempt.score {
                Text("Score: \(score) of \(attempt.maxScore ?? 0) points").font(.title3.bold())
                if let summary = attempt.summary { MarkdownView(summary) }
            }
            ForEach(Array(model.questions.enumerated()), id: \.offset) { index, question in
                VStack(alignment: .leading, spacing: 6) {
                    HStack(alignment: .firstTextBaseline) {
                        Text("\(index + 1).").bold()
                        if let instructions = question.instructions { RubyText(instructions, font: .callout) }
                        Spacer()
                        Verdict(value: question.result?.verdict)
                    }
                    if let passage = question.passage { RubyText(passage, font: .callout, color: .secondary) }
                    if let yours = question.result?.yours {
                        Text("Your answer: " + yours).font(.callout)
                    } else if question.dontKnow {
                        Text("You did not know.").font(.callout)
                    }
                    if question.result?.verdict != "CORRECT", let correct = question.result?.correct {
                        Text("Correct: " + correct).font(.callout).foregroundStyle(.green)
                    }
                    if let feedback = question.result?.feedback {
                        Text(feedback).font(.callout).foregroundStyle(.secondary)
                    }
                }
                .padding(12)
                .background(.background.secondary, in: RoundedRectangle(cornerRadius: 10))
            }
        }
    }

    struct Verdict: View {
        let value: String?

        var body: some View {
            switch value {
            case "CORRECT": Image(systemName: "checkmark.circle.fill").foregroundStyle(.green)
            case "PARTIAL": Image(systemName: "circle.lefthalf.filled").foregroundStyle(.orange)
            default: Image(systemName: "xmark.circle.fill").foregroundStyle(.red)
            }
        }
    }
}

/// The exercises one question after another, then Finish (the answers are judged).
struct ExercisesView: View {
    @Bindable var model: LessonModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                if let judging = model.judging {
                    Spacer()
                    ProgressView(judging.state == "working" ? "Judging your answers…" : "")
                    Spacer()
                } else if model.questions.indices.contains(model.index) {
                    ProgressView(value: Double(model.index + 1), total: Double(model.questions.count)).padding(.horizontal)
                    ScrollView {
                        QuestionView(model: model, question: model.questions[model.index],
                                     group: group(of: model.questions[model.index]))
                            .padding()
                            .id(model.questions[model.index].uuid)
                    }
                    .dismissesKeyboard()
                    if let error = model.error { Note(text: error, color: .red).padding(.horizontal) }
                    buttons.padding().background(.bar)
                }
            }
            .navigationTitle("Question \(min(model.index + 1, model.questions.count)) of \(model.questions.count)")
            .inlineTitle()
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Close") {
                        Task { await model.save() }
                        dismiss()
                    }
                }
            }
            .onChange(of: model.showsResults) { _, results in
                if results { dismiss() }
            }
        }
    }

    private func group(of question: Question) -> ExerciseGroup? {
        guard let index = question.group, let groups = model.lesson?.exercises?.groups, groups.indices.contains(index) else { return nil }
        return groups[index]
    }

    private var buttons: some View {
        HStack {
            Button("Back") { move(-1) }.disabled(model.index == 0)
            Spacer()
            if model.index == model.questions.count - 1 {
                Button("Finish") {
                    hideKeyboard()
                    Task { await model.finish() }
                }
                    .buttonStyle(.borderedProminent)
                    .disabled(!model.answeredAll)
            } else {
                Button("Next") { move(1) }.buttonStyle(.borderedProminent)
            }
        }
        .controlSize(.large)
    }

    private func move(_ by: Int) {
        hideKeyboard()
        model.index = max(0, min(model.questions.count - 1, model.index + by))
        Task { await model.save() }
    }
}

/// One question: what it is about, then the inputs of its kind and "I don't know".
struct QuestionView: View {
    let model: LessonModel
    let question: Question
    let group: ExerciseGroup?
    /// The guided topics have a button for it instead.
    var showsDontKnow = true
    @State private var writing = ""

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            if let instructions = group?.instructions { RubyText(instructions, font: .callout, color: .secondary) }
            if let text = group?.text { passage(text) }
            if let instructions = question.instructions { RubyText(instructions, font: .headline) }
            if let passage = question.passage { self.passage(passage) }
            if let target = question.target {
                HStack {
                    Text("Reading of:").foregroundStyle(.secondary)
                    Text(target).font(.title.bold())
                }
            }
            inputs
            if showsDontKnow {
            Toggle("I don't know", isOn: Binding(
                get: { model.answer(of: question)?.dontKnow == true },
                set: { model.setAnswer(question, $0 ? nil : model.answer(of: question)?.answer, dontKnow: $0) }))
                .font(.callout)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .onAppear { writing = model.answer(of: question)?.answer ?? "" }
    }

    private func passage(_ text: RichText) -> some View {
        RubyText(text, font: .title3)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(12)
            .background(.background.secondary, in: RoundedRectangle(cornerRadius: 10))
            .textSelection(.enabled)
    }

    private var dontKnow: Bool { model.answer(of: question)?.dontKnow == true }

    @ViewBuilder private var inputs: some View {
        switch question.kind {
        case "SINGLE":
            let chosen = Int(model.answer(of: question)?.answer ?? "")
            ForEach(question.choices, id: \.index) { choice in
                ChoiceRow(text: choice.text, selected: chosen == choice.index, multiple: false) {
                    model.setAnswer(question, String(choice.index))
                }
            }
            .disabled(dontKnow)
        case "MULTIPLE":
            let chosen = Self.indexes(model.answer(of: question)?.answer)
            ForEach(question.choices, id: \.index) { choice in
                ChoiceRow(text: choice.text, selected: chosen.contains(choice.index), multiple: true) {
                    var set = Set(chosen)
                    if set.contains(choice.index) { set.remove(choice.index) } else { set.insert(choice.index) }
                    model.setAnswer(question, Self.json(set.sorted()))
                }
            }
            .disabled(dontKnow)
        case "ORDER":
            WordOrder(model: model, question: question).disabled(dontKnow)
        case "WRITING":
            TextField("Your answer", text: $writing, axis: .vertical)
                .lineLimit(3...8)
                .textFieldStyle(.roundedBorder)
                .disabled(dontKnow)
                .onChange(of: writing) { _, text in
                    let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
                    if trimmed.isEmpty {
                        model.clear(question)
                    } else {
                        model.setAnswer(question, text)
                    }
                }
        default:
            Text("This kind of question can only be answered on the web; mark it as not known to go on.")
                .foregroundStyle(.secondary)
        }
    }

    static func indexes(_ answer: String?) -> [Int] {
        guard let data = answer?.data(using: .utf8), let list = try? JSONDecoder().decode([Int].self, from: data) else { return [] }
        return list
    }

    static func json(_ indexes: [Int]) -> String {
        "[" + indexes.map(String.init).joined(separator: ",") + "]"
    }
}

struct ChoiceRow: View {
    let text: RichText?
    let selected: Bool
    let multiple: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(alignment: .firstTextBaseline, spacing: 10) {
                Image(systemName: selected ? (multiple ? "checkmark.square.fill" : "largecircle.fill.circle")
                      : (multiple ? "square" : "circle"))
                    .foregroundStyle(selected ? Color.accentColor : .secondary)
                if let text { RubyText(text) }
                Spacer()
            }
            .padding(12)
            .background(selected ? Color.accentColor.opacity(0.12) : Color.clear, in: RoundedRectangle(cornerRadius: 10))
            .overlay(RoundedRectangle(cornerRadius: 10).stroke(.quaternary))
        }
        .buttonStyle(.plain)
    }
}

/// The pieces of a sentence: a tap moves one from the pool to the end of the answer, a tap in the answer puts it back.
struct WordOrder: View {
    let model: LessonModel
    let question: Question

    var body: some View {
        let placed = QuestionView.indexes(model.answer(of: question)?.answer).filter { index in
            question.segments.contains { $0.index == index }
        }
        VStack(alignment: .leading, spacing: 12) {
            Text("Tap the pieces in the right order.").font(.footnote).foregroundStyle(.secondary)
            FlowLayout {
                ForEach(placed, id: \.self) { index in
                    piece(index) {
                        model.setAnswer(question, QuestionView.json(placed.filter { $0 != index }))
                    }
                }
            }
            .frame(minHeight: 44, alignment: .topLeading)
            .padding(8)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(.tint.opacity(0.08), in: RoundedRectangle(cornerRadius: 10))
            FlowLayout {
                ForEach(question.segments.filter { !placed.contains($0.index) }, id: \.index) { segment in
                    piece(segment.index) {
                        model.setAnswer(question, QuestionView.json(placed + [segment.index]))
                    }
                }
            }
        }
    }

    private func piece(_ index: Int, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            if let text = question.segments.first(where: { $0.index == index })?.text {
                RubyText(text, color: .accent)
            }
        }
        .buttonStyle(.bordered)
    }
}
