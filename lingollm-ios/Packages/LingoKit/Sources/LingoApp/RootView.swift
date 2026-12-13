import LingoClient
import SwiftUI

/// All the app shows: the setup until it is signed in, then the tabs.
public struct RootView: View {
    @State private var app: AppModel

    public init(app: AppModel) {
        _app = State(initialValue: app)
    }

    public var body: some View {
        Group {
            switch app.phase {
            case .setup, .working:
                SetupView(app: app)
            case .pairing(let code):
                PairingView(app: app, code: code)
            case .ready:
                MainView(app: app)
            }
        }
        .task { await app.launch() }
        .onOpenURL { url in Task { await app.open(url) } }
    }
}

/// The server's address, then the device login or an API key.
struct SetupView: View {
    @Bindable var app: AppModel
    @State private var key = ""
    @State private var withKey = false

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("lingo.example.com", text: $app.serverText)
                        .plainInput()
                        #if os(iOS)
                        .keyboardType(.URL)
                        #endif
                } header: {
                    Text("Server")
                } footer: {
                    Text("The address of your LingoLLM. Signing in pairs this phone with your account: you approve it on the server.")
                }
                if withKey {
                    Section {
                        SecureField("lingollm_…", text: $key).plainInput()
                        Button("Sign in with the key") { Task { await app.useKey(key) } }
                            .disabled(app.phase == .working)
                    } header: {
                        Text("API key")
                    } footer: {
                        Text("Make a key with read and write access in LingoLLM under Settings → API keys.")
                    }
                } else {
                    Section {
                        Button {
                            Task { await app.connect() }
                        } label: {
                            HStack {
                                Text("Sign in")
                                if app.phase == .working {
                                    Spacer()
                                    ProgressView()
                                }
                            }
                        }
                        .disabled(app.phase == .working || app.serverText.isEmpty)
                    }
                }
                Section {
                    Button(withKey ? "Sign in on the server instead" : "Use an API key instead") { withKey.toggle() }
                        .font(.footnote)
                }
                if let error = app.error {
                    Section { Note(text: error, color: .red) }
                }
            }
            .navigationTitle("LingoLLM")
        }
    }
}

/// The code to approve on the server, with the link that opens the approval.
struct PairingView: View {
    let app: AppModel
    let code: PairingCode
    @Environment(\.openURL) private var openURL

    var body: some View {
        VStack(spacing: 24) {
            Spacer()
            Text("Approve this phone").font(.title2.bold())
            Text("Open the link and approve the code while you are signed in to LingoLLM.")
                .multilineTextAlignment(.center).foregroundStyle(.secondary)
            Text(code.userCode).font(.system(size: 40, weight: .semibold, design: .monospaced)).textSelection(.enabled)
            if let link = URL(string: code.link) {
                Button("Open the server") { openURL(link) }.buttonStyle(.borderedProminent)
                ShareLink(item: link) { Label("Send the link", systemImage: "square.and.arrow.up") }
            }
            ProgressView("Waiting for the approval…")
            Spacer()
            Button("Cancel", role: .cancel) { app.cancelPairing() }
        }
        .padding()
    }
}

/// The tabs: Study, Lessons, Topics, Settings.
struct MainView: View {
    let app: AppModel
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        TabView {
            StudyListView(app: app)
                .tabItem { Label("Study", systemImage: "rectangle.on.rectangle.angled") }
            LessonsView(app: app)
                .tabItem { Label("Lessons", systemImage: "book") }
            TopicsView(app: app)
                .tabItem { Label("Topics", systemImage: "map") }
            SettingsView(app: app)
                .tabItem { Label("Settings", systemImage: "gear") }
        }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { Task { await app.sync() } }
        }
    }
}

/// The profile to study, at the top of the Study and Lessons screens.
struct ProfileMenu: View {
    let app: AppModel

    var body: some View {
        Menu {
            ForEach(app.profiles) { profile in
                Button {
                    app.select(profile)
                } label: {
                    if profile.uuid == app.profile?.uuid {
                        Label(profile.flag + " " + profile.title, systemImage: "checkmark")
                    } else {
                        Text(profile.flag + " " + profile.title)
                    }
                }
            }
        } label: {
            Text((app.profile?.flag ?? "🌐") + " " + (app.profile?.title ?? "No profile")).font(.headline)
        }
    }
}

/// What waits to be sent and whether the server can be reached.
struct SyncStatus: View {
    let app: AppModel

    var body: some View {
        if app.offline || app.pending > 0 {
            HStack(spacing: 6) {
                Image(systemName: app.offline ? "wifi.slash" : "arrow.triangle.2.circlepath")
                Text(app.offline
                     ? (app.pending > 0 ? "Offline · \(app.pending) answers to send" : "Offline")
                     : "\(app.pending) answers to send")
            }
            .font(.footnote)
            .foregroundStyle(.secondary)
        }
    }
}

struct SettingsView: View {
    let app: AppModel

    var body: some View {
        NavigationStack {
            Form {
                Section("Profile") {
                    ForEach(app.profiles) { profile in
                        Button {
                            app.select(profile)
                        } label: {
                            HStack {
                                Text(profile.flag + " " + profile.title).foregroundStyle(.primary)
                                if let level = profile.level { Text(level).foregroundStyle(.secondary) }
                                Spacer()
                                if profile.uuid == app.profile?.uuid { Image(systemName: "checkmark") }
                            }
                        }
                    }
                    if app.profiles.isEmpty {
                        Text("Make a language profile in LingoLLM on the web first.").foregroundStyle(.secondary)
                    }
                }
                Section("Server") {
                    Text(app.client?.server.absoluteString ?? "")
                    LabeledContent("Answers to send", value: "\(app.pending)")
                    Button("Send now") { Task { await app.sync() } }
                }
                Section {
                    Button("Sign out", role: .destructive) { Task { await app.signOut() } }
                } footer: {
                    Text("Decks, word lists, definitions and the settings of a profile are on the web.")
                }
            }
            .navigationTitle("Settings")
            .refreshable { await app.refreshProfiles() }
        }
    }
}
