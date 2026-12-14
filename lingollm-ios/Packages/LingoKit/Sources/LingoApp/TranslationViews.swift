import Foundation
import LingoClient
import Observation
import SwiftUI

/// A translation exercise: the sentences to translate, the learner's translations (kept on the server), grading them by
/// the model, and once graded the verdict, correction, explanation and a sample translation of each. A graded exercise
/// is done: its translations are not changed or graded again.
@MainActor
@Observable
public final class TranslationModel: Identifiable {
    public nonisolated let id: String
    public private(set) var translation: TranslationDetail
    public var answers: [String]
    public private(set) var grading: Job?
    public private(set) var error: String?
    private let app: AppModel
    let interval: Duration

    public init(app: AppModel, translation: TranslationDetail, interval: Duration = .seconds(2)) {
        self.app = app
        id = translation.uuid
        self.translation = translation
        answers = translation.sentences.map { $0.answer ?? "" }
        self.interval = interval
    }

    public var answeredAll: Bool {
        answers.allSatisfy { !$0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
    }

    /// Keeps the translations on the server (not once graded).
    public func save() async {
        guard let client = app.client, let profile = app.profile, !translation.graded else { return }
        let given: [String?] = answers.map {
            let text = $0.trimmingCharacters(in: .whitespacesAndNewlines)
            return text.isEmpty ? nil : text
        }
        guard given != translation.sentences.map(\.answer) else { return }
        do {
            take(try await client.saveTranslation(profile.uuid, id, answers: given))
        } catch {
            self.error = AppModel.message(error)
        }
    }

    /// Saves the translations and has the model grade them.
    public func grade() async {
        guard let client = app.client, let profile = app.profile, grading == nil, !translation.graded else { return }
        error = nil
        await save()
        guard error == nil else { return }
        do {
            let job = try await client.gradeTranslation(profile.uuid, id)
            grading = job
            let ended = await JobFollower.follow(job, client: client, profile: profile.uuid, interval: interval) { self.grading = $0 }
            grading = nil
            if ended.state == "failed" {
                error = ended.error ?? "The translations could not be graded."
            }
            take(try await client.translation(profile.uuid, id))
        } catch {
            grading = nil
            self.error = AppModel.message(error)
        }
    }

    public func stopGrading() async {
        guard let client = app.client, let profile = app.profile, let job = grading else { return }
        _ = try? await client.cancelJob(profile.uuid, job.id)
    }

    private func take(_ translation: TranslationDetail) {
        self.translation = translation
        answers = translation.sentences.map { $0.answer ?? "" }
    }
}

struct TranslationView: View {
    @Bindable var model: TranslationModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            Form {
                if let summary = model.translation.summary {
                    Section {
                        if let score = model.translation.score, let max = model.translation.maxScore {
                            Text("\(score) of \(max) points").font(.headline)
                        }
                        Text(summary)
                    }
                }
                ForEach(Array(model.translation.sentences.enumerated()), id: \.offset) { index, sentence in
                    Section {
                        Text(sentence.sentence).font(.headline).textSelection(.enabled)
                        if model.translation.graded {
                            Text(sentence.answer ?? "").textSelection(.enabled)
                        } else {
                            TextField("Your translation", text: $model.answers[index], axis: .vertical)
                                .lineLimit(2...6)
                                .disabled(model.grading != nil)
                        }
                        if let verdict = sentence.verdict {
                            Label(GuidedTopicModel.label(verdict), systemImage: verdict == "CORRECT" ? "checkmark.circle.fill"
                                  : verdict == "PARTIAL" ? "circle.lefthalf.filled" : "xmark.circle.fill")
                                .foregroundStyle(verdict == "CORRECT" ? .green : verdict == "PARTIAL" ? .orange : .red)
                            if let correction = sentence.correction { Text(correction).bold() }
                            if let explanation = sentence.explanation { Text(explanation).foregroundStyle(.secondary) }
                            if let sample = sentence.sample { Text("Sample: \(sample)").font(.callout).foregroundStyle(.secondary) }
                        }
                    } header: {
                        Text("Sentence \(index + 1)")
                    }
                }
                if let error = model.error {
                    Note(text: error, color: .red)
                }
            }
            .dismissesKeyboard()
            .navigationTitle(model.translation.topic ?? "Translation")
            .inlineTitle()
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Close") {
                        hideKeyboard()
                        Task {
                            await model.save()
                            dismiss()
                        }
                    }
                }
            }
            .safeAreaInset(edge: .bottom) {
                Group {
                    if model.grading != nil {
                        HStack {
                            ProgressView("The model grades your translations…")
                            Spacer()
                            Button("Stop", role: .destructive) { Task { await model.stopGrading() } }
                        }
                    } else if model.translation.graded {
                        Button {
                            dismiss()
                        } label: {
                            Text("Close").frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.borderedProminent)
                    } else {
                        Button {
                            hideKeyboard()
                            Task { await model.grade() }
                        } label: {
                            Text("Grade").frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.borderedProminent)
                        .disabled(!model.answeredAll)
                    }
                }
                .controlSize(.large)
                .padding()
                .background(.bar)
            }
        }
    }
}
