import Foundation
import MetalKit
import Observation
import RiveRuntime
import SwiftUI

// The tutor of the guided topics: the Rive character of the web app (avatars/tutor.riv, made by tools/tutor_avatar.py)
// drawn with Rive's low-level runtime. As the web's <lingo-avatar> (lingo-avatar.js), the app plays her animations
// itself every frame instead of a state machine in the file:
//   - the file's own loops: idle (breathing, blinking, arms) always, speeking (lips) while she talks, big-smile in the
//     happy reactions;
//   - timelines set to a point as the file's joysticks would ((value + 1) / 2 of the second each lasts): head-LR / -TB,
//     eyebrows-LR / -TB and puplis-LR / -TB, eased towards their targets.
// The iOS runtime applies an animation only fully (it has no mix), so a loop plays while its eased mix is over a half.

/// What the tutor does: the screens set it, `TutorView` draws it.
@MainActor
@Observable
public final class Tutor {
    public enum State: String, Sendable { case idle, talking, thinking }
    public enum Reaction: String, Sendable { case correct, wrong, celebrate }

    /// What she does until told otherwise.
    public var state: State = .idle
    /// Where she looks, -1...1 (left/right, up/down); 0, 0 at the learner.
    public var look: (x: Double, y: Double) = (0, 0)
    /// The motion's own clock (seconds), advanced by the view while it draws.
    @ObservationIgnored var motion = TutorMotion()

    public init() {}

    /// Plays a reaction once.
    public func react(_ reaction: Reaction) {
        motion.reaction = (reaction, motion.clock)
    }

    /// Talks for that long, then goes on with the state.
    public func talk(seconds: Double) {
        motion.talkUntil = motion.clock + max(0, seconds)
    }

    /// How long saying a bubble takes: about 14 characters a second, 1.2 to 8 seconds.
    public static func talkingTime(_ text: String) -> Double {
        min(8, max(1.2, Double(text.count) / 14))
    }
}

/// The targets of the tutor's loops and poses at a moment: lingo-avatar.js's `_targets`, without Rive.
struct TutorMotion {
    static let loops = ["idle", "speeking", "big-smile"]
    static let poses = ["head-LR", "head-TB", "eyebrows-LR", "eyebrows-TB", "puplis-LR", "puplis-TB"]
    /// How long each reaction lasts.
    static let lengths: [Tutor.Reaction: Double] = [.correct: 1.6, .wrong: 1.4, .celebrate: 2.6]

    var clock: Double = 0
    var reaction: (Tutor.Reaction, start: Double)?
    var talkUntil: Double = 0
    var seed = Double.random(in: 0..<100)
    var reduced = false

    /// Smooth noise in -1...1, for her looking around while idle.
    static func wander(_ t: Double, _ seed: Double) -> Double {
        0.6 * sin(t * 0.37 + seed) + 0.4 * sin(t * 0.91 + seed * 2.3)
    }

    mutating func targets(state: Tutor.State, look: (x: Double, y: Double)) -> (mix: [String: Double], pose: [String: Double]) {
        let t = clock
        let calm = reduced ? 0.3 : 1
        let talking = state == .talking || t < talkUntil
        var mix = ["idle": 1.0, "speeking": talking ? 1 : 0, "big-smile": 0]
        var pose = [
            "head-LR": 0.12 * calm * Self.wander(t, seed) + 0.3 * look.x,
            "head-TB": 0.08 * calm * Self.wander(t * 0.8, seed + 5) - 0.2 * look.y,
            "eyebrows-LR": 0,
            "eyebrows-TB": 0,
            "puplis-LR": 0.15 * calm * Self.wander(t * 1.3, seed + 9) + 0.5 * look.x,
            "puplis-TB": -0.4 * look.y,
        ]
        if state == .thinking {
            // looking down at the phone, brows raised
            pose["head-TB"] = 0.35 + 0.05 * calm * Self.wander(t, seed)
            pose["puplis-TB"] = 0.45
            pose["puplis-LR"] = 0.2 * calm * Self.wander(t * 2, seed)
            pose["eyebrows-TB"] = -0.3
        } else if talking {
            pose["eyebrows-TB"] = -0.25 * max(0, sin(t * 2.1))
        }
        if let (name, start) = reaction {
            let since = t - start
            if since > Self.lengths[name] ?? 0 {
                reaction = nil
            } else {
                switch name {
                case .correct:
                    mix["big-smile"] = 1
                    pose["eyebrows-TB"] = -0.5
                    // two nods
                    pose["head-TB"] = since < 1.2 ? 0.45 * sin(since * .pi * 2 / 0.6) : 0
                case .wrong:
                    pose["eyebrows-LR"] = -0.6
                    pose["eyebrows-TB"] = 0.4
                    // shaking the head, slower at the end
                    pose["head-LR"] = since < 1.1 ? 0.35 * sin(since * .pi * 2 / 0.55) * (1.1 - since) : 0
                    pose["puplis-TB"] = 0.25
                case .celebrate:
                    mix["big-smile"] = 1
                    pose["eyebrows-TB"] = -0.8
                    pose["head-LR"] = 0.3 * sin(since * .pi * 2 / 1.2)
                    pose["head-TB"] = -0.25
                }
            }
        }
        return (mix, pose)
    }
}

/// The Metal view that draws the tutor every frame.
final class TutorRiveView: RiveRendererView {
    static let artboardName = "Main_new 2"
    /// The file, read once.
    nonisolated(unsafe) private static var file: RiveFile?

    let tutor: Tutor
    private var artboard: RiveArtboard?
    private var instances: [String: RiveLinearAnimationInstance] = [:]
    private var mix: [String: Double] = ["idle": 1, "speeking": 0, "big-smile": 0]
    private var pose: [String: Double] = Dictionary(uniqueKeysWithValues: TutorMotion.poses.map { ($0, 0) })
    private var playing: [String: Bool] = [:]
    private var last: CFTimeInterval?

    init(tutor: Tutor) {
        self.tutor = tutor
        super.init(frame: CGRect(x: 0, y: 0, width: 100, height: 100))
        #if os(iOS)
        isOpaque = false
        backgroundColor = .clear
        tutor.motion.reduced = UIAccessibility.isReduceMotionEnabled
        #else
        tutor.motion.reduced = NSWorkspace.shared.accessibilityDisplayShouldReduceMotion
        #endif
        preferredFramesPerSecond = 60
        load()
    }

    required init(coder: NSCoder) {
        fatalError("init(coder:) is not used")
    }

    private func load() {
        if Self.file == nil, let url = Bundle.module.url(forResource: "tutor", withExtension: "riv"),
           let data = try? Data(contentsOf: url) {
            Self.file = try? RiveFile(data: data, loadCdn: false)
        }
        guard let file = Self.file, let artboard = try? file.artboard(fromName: Self.artboardName) else { return }
        self.artboard = artboard
        for name in TutorMotion.loops + TutorMotion.poses {
            instances[name] = try? artboard.animation(fromName: name)
        }
    }

    /// Draws all the time (MetalKit's own loop) while the view is on screen.
    override func isPaused() -> Bool { window == nil }

    override func drawRive(_ rect: CGRect, size: CGSize) {
        guard let artboard else { return }
        let now = CACurrentMediaTime()
        let elapsed = last.map { min(0.1, now - $0) } ?? 0
        last = now
        MainActor.assumeIsolated {
            step(elapsed, artboard)
        }
        artboard.resetArtboardSize()
        align(with: CGRect(origin: .zero, size: size), contentRect: artboard.bounds(), alignment: .center, fit: .contain,
              scaleFactor: 1)
        draw(with: artboard)
    }

    @MainActor private func step(_ elapsed: Double, _ artboard: RiveArtboard) {
        tutor.motion.clock += elapsed
        let (mixTargets, poseTargets) = tutor.motion.targets(state: tutor.state, look: tutor.look)
        let mixStep = 1 - exp(-5 * elapsed)
        let poseStep = 1 - exp(-8 * elapsed)
        for name in TutorMotion.loops {
            mix[name, default: 0] += ((mixTargets[name] ?? 0) - mix[name, default: 0]) * mixStep
            guard let instance = instances[name] else { continue }
            if mix[name, default: 0] > 0.5 {
                instance.advance(by: elapsed)
                playing[name] = true
            } else if playing[name] == true {
                // stopped: back to its first frame (lips closed, no smile)
                instance.setTime(0)
                instance.advance(by: 0)
                playing[name] = false
            }
        }
        for name in TutorMotion.poses {
            pose[name, default: 0] += ((poseTargets[name] ?? 0) - pose[name, default: 0]) * poseStep
            guard let instance = instances[name] else { continue }
            instance.setTime(Float((max(-1, min(1, pose[name, default: 0])) + 1) / 2))
            instance.advance(by: 0)
        }
        artboard.advance(by: elapsed)
    }
}

/// The tutor in SwiftUI.
public struct TutorView: View {
    let tutor: Tutor

    public init(tutor: Tutor) {
        self.tutor = tutor
    }

    public var body: some View {
        TutorRepresentable(tutor: tutor)
            .aspectRatio(1, contentMode: .fit)
            .accessibilityHidden(true)
    }
}

#if os(iOS)
private struct TutorRepresentable: UIViewRepresentable {
    let tutor: Tutor
    func makeUIView(context: Context) -> TutorRiveView { TutorRiveView(tutor: tutor) }
    func updateUIView(_ view: TutorRiveView, context: Context) {}
}
#else
private struct TutorRepresentable: NSViewRepresentable {
    let tutor: Tutor
    func makeNSView(context: Context) -> TutorRiveView { TutorRiveView(tutor: tutor) }
    func updateNSView(_ view: TutorRiveView, context: Context) {}
}
#endif
