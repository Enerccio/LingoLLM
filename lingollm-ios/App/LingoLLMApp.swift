import LingoApp
import SwiftUI

/// The whole shell: the app's code is the LingoApp package (Packages/LingoKit), built and tested with `swift test`.
@main
struct LingoLLMApp: App {
    @State private var app = AppModel()

    var body: some Scene {
        WindowGroup {
            RootView(app: app)
        }
    }
}
