import LingoClient
import SwiftUI

/// The topics of the profile and planning a new one.
struct TopicsView: View {
    let app: AppModel
    @State private var model: TopicsModel?
    @State private var open: GuidedTopicModel?

    var body: some View {
        NavigationStack {
            List {
                if let error = app.error {
                    Note(text: error, color: .red)
                }
                if let model {
                    PlanSection(model: model)
                    if let list = model.list {
                        Section("Topics") {
                            ForEach(list.topics) { topic in
                                Button {
                                    open = GuidedTopicModel(app: app, topic: topic.uuid)
                                } label: {
                                    TopicRow(topic: topic)
                                }
                                .buttonStyle(.plain)
                            }
                            if list.topics.isEmpty {
                                Text("No topics yet.").foregroundStyle(.secondary)
                            }
                        }
                    } else if model.loading {
                        ProgressView()
                    }
                }
            }
            .scrollDismissesKeyboard(.interactively)
            .navigationTitle("Topics")
            .toolbar {
                ToolbarItem(placement: .principal) { ProfileMenu(app: app) }
            }
            .refreshable { await model?.load() }
            .task(id: app.profile?.uuid) {
                let model = TopicsModel(app: app)
                self.model = model
                await model.load()
            }
            .onChange(of: model?.planned) { _, planned in
                if let planned {
                    model?.planned = nil
                    open = GuidedTopicModel(app: app, topic: planned)
                }
            }
            #if os(iOS)
            .fullScreenCover(item: $open, onDismiss: dismissed) { topic in
                GuidedTopicView(model: topic, onPlanNext: { model?.focus = $0 })
            }
            #else
            .sheet(item: $open, onDismiss: dismissed) { topic in
                GuidedTopicView(model: topic, onPlanNext: { model?.focus = $0 })
            }
            #endif
        }
    }

    private func dismissed() {
        Task { await model?.load() }
    }
}

struct PlanSection: View {
    @Bindable var model: TopicsModel

    var body: some View {
        Section {
            if let job = model.planning {
                VStack(alignment: .leading, spacing: 8) {
                    Text("The model is planning the topic…").font(.headline)
                    if job.total > 0 {
                        ProgressView(value: Double(job.done), total: Double(job.total))
                    } else {
                        ProgressView().frame(maxWidth: .infinity, alignment: .leading)
                    }
                    Button("Stop", role: .destructive) { Task { await model.stopPlanning() } }
                }
            } else if let list = model.list {
                TextField("What to learn", text: $model.focus, axis: .vertical)
                Stepper("Lessons: \(model.lessons)", value: $model.lessons, in: 1...max(1, list.maxLessons))
                Button {
                    hideKeyboard()
                    Task { await model.plan() }
                } label: {
                    Label("New topic", systemImage: "sparkles")
                }
                .disabled(model.focus.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            }
        } footer: {
            if model.planning == nil, model.list != nil {
                Text("The model plans the lessons and writes the first; the others are written one after another.")
            }
        }
    }
}

struct TopicRow: View {
    let topic: TopicSummary

    var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 4) {
                Text(topic.title ?? topic.focus ?? "Topic").font(.headline)
                Text(status).font(.footnote).foregroundStyle(topic.status == "FAILED" ? .red : .secondary)
                ProgressView(value: topic.progress)
            }
            if topic.finished {
                Image(systemName: "checkmark.circle.fill").foregroundStyle(.green)
            }
        }
        .contentShape(Rectangle())
    }

    private var status: String {
        let n = min(topic.lesson + 1, topic.lessons)
        switch topic.status {
        case "FINISHED": return "Finished"
        case "WAITING": return "Lesson \(n) of \(topic.lessons) not written yet"
        case "FAILED": return "Lesson \(n) of \(topic.lessons) failed"
        default: return "Lesson \(n) of \(topic.lessons)"
        }
    }
}

/// A topic one step at a time: the progress, the tutor with her bubble, what the step shows, the feedback and the buttons.
struct GuidedTopicView: View {
    @Bindable var model: GuidedTopicModel
    /// The next topic of the report chosen to be planned.
    var onPlanNext: (String) -> Void = { _ in }
    @Environment(\.dismiss) private var dismiss
    @State private var review: StudySessionModel?
    @State private var translating: TranslationModel?

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                ProgressView(value: model.progress).padding(.horizontal).padding(.top, 4)
                ScrollView {
                    VStack(alignment: .leading, spacing: 16) {
                        HStack(alignment: .top, spacing: 8) {
                            TutorView(tutor: model.tutor)
                                .frame(width: 96, height: 96)
                            if !model.bubble.isEmpty {
                                MarkdownView(model.bubble)
                                    .padding(12)
                                    .frame(maxWidth: .infinity, alignment: .leading)
                                    .background(.background.secondary, in: RoundedRectangle(cornerRadius: 14))
                                    .id(model.bubble)
                                    .transition(.opacity)
                            }
                        }
                        stage
                    }
                    .padding()
                    .animation(.easeOut(duration: 0.2), value: model.bubble)
                }
                .dismissesKeyboard()
                if let feedback = model.feedback {
                    MarkdownView(feedback.text)
                        .padding(12)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(tint(feedback.tone).opacity(0.15))
                }
                buttons.padding().background(.bar)
            }
            .navigationTitle(model.topic?.title ?? "Topic")
            .inlineTitle()
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Close") {
                        Task { await model.lesson?.save() }
                        dismiss()
                    }
                }
            }
            .task { if model.topic == nil { await model.start() } }
            #if os(iOS)
            .fullScreenCover(item: $review, onDismiss: { Task { await model.advance() } }) { session in
                StudySessionView(model: session)
            }
            #else
            .sheet(item: $review, onDismiss: { Task { await model.advance() } }) { session in
                StudySessionView(model: session)
            }
            #endif
            .sheet(item: $translating, onDismiss: { Task { await model.translationClosed() } }) { translation in
                TranslationView(model: translation)
            }
        }
    }

    private func tint(_ tone: GuidedTopicModel.Feedback.Tone) -> Color {
        switch tone {
        case .right: .green
        case .wrong: .red
        case .plain: .gray
        }
    }

    /// What the step shows under the bubble.
    @ViewBuilder private var stage: some View {
        switch model.phase {
        case .loading:
            ProgressView().frame(maxWidth: .infinity).padding(.top, 40)
        case .question, .checked:
            if let lesson = model.lesson, let question = model.question {
                QuestionView(model: lesson, question: question, group: group(of: question, in: lesson), showsDontKnow: false)
                    .disabled(model.phase == .checked)
                    .id(question.uuid)
            }
        case .written(let index):
            if model.written.indices.contains(index), let lesson = model.lesson {
                AnsweredQuestion(question: model.written[index], group: group(of: model.written[index], in: lesson))
            }
        case .translate:
            if let translation = model.translation, translation.graded, let summary = translation.summary {
                Text(summary)
            }
        case .report, .noReport:
            if let topic = model.topic {
                VStack(alignment: .leading, spacing: 6) {
                    ForEach(Array(topic.parts.enumerated()), id: \.offset) { index, part in
                        let score = part.score.map { " · \($0) of \(part.maxScore ?? 0) points" } ?? ""
                        Text("\(index + 1). \(part.lessonTitle ?? part.title ?? "")\(score)")
                    }
                }
                .font(.callout)
            }
        case .judging, .writing:
            ProgressView().frame(maxWidth: .infinity)
        default:
            EmptyView()
        }
    }

    private func group(of question: Question, in lesson: LessonModel) -> ExerciseGroup? {
        guard let index = question.group, let groups = lesson.lesson?.exercises?.groups, groups.indices.contains(index) else { return nil }
        return groups[index]
    }

    @ViewBuilder private var buttons: some View {
        HStack {
            second
            Spacer()
            main
        }
        .controlSize(.large)
        .disabled(model.busy)
    }

    @ViewBuilder private var second: some View {
        switch model.phase {
        case .question:
            Button("I don't know") {
                hideKeyboard()
                Task { await model.check(dontKnow: true) }
            }
        case .judging:
            Button("Stop", role: .destructive) { Task { await model.stopJudging() } }
        case .writing:
            Button("Stop", role: .destructive) { Task { await model.stopWork() } }
        case .translate where model.translation?.graded == true:
            Button("Open") { translating = model.translation.map { TranslationModel(app: model.appModel, translation: $0) } }
        case .report where model.lastBubble:
            Button("Write it again") { Task { await model.writeReport() } }
        case .noReport:
            Button("Close") { dismiss() }
        default:
            EmptyView()
        }
    }

    @ViewBuilder private var main: some View {
        switch model.phase {
        case .question:
            Button("Check") {
                hideKeyboard()
                Task { await model.check() }
            }.buttonStyle(.borderedProminent)
        case .notJudged:
            Button("Judge the answers") { Task { await model.judge() } }.buttonStyle(.borderedProminent)
        case .review where model.review?.cards.isEmpty == false:
            Button("Review") { review = model.reviewSession() }.buttonStyle(.borderedProminent)
        case .translate where model.translation != nil && model.translation?.graded == false:
            Button("Translate the sentences") {
                translating = model.translation.map { TranslationModel(app: model.appModel, translation: $0) }
            }
            .buttonStyle(.borderedProminent)
        case .waiting:
            Button("Write it now") { Task { await model.writeLesson() } }.buttonStyle(.borderedProminent)
        case .noReport:
            Button("Write the report") { Task { await model.writeReport() } }.buttonStyle(.borderedProminent)
        case .report where model.lastBubble:
            if let next = model.topic?.report?.nextTopic, !next.isEmpty {
                Button("Plan this topic") {
                    onPlanNext(next)
                    dismiss()
                }
                .buttonStyle(.borderedProminent)
            } else {
                Button("Close") { dismiss() }.buttonStyle(.borderedProminent)
            }
        case .judging, .writing, .loading:
            EmptyView()
        case .failed:
            Button("Try again") { Task { await model.next() } }.buttonStyle(.borderedProminent)
        default:
            Button("Continue") { Task { await model.next() } }.buttonStyle(.borderedProminent)
        }
    }
}

/// A question as the learner answered it, read only.
struct AnsweredQuestion: View {
    let question: Question
    let group: ExerciseGroup?

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            if let instructions = group?.instructions { RubyText(instructions, font: .callout, color: .secondary) }
            if let text = group?.text { RubyText(text, font: .body) }
            if let instructions = question.instructions { RubyText(instructions, font: .headline) }
            if let passage = question.passage {
                RubyText(passage, font: .title3)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(12)
                    .background(.background.secondary, in: RoundedRectangle(cornerRadius: 10))
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}
