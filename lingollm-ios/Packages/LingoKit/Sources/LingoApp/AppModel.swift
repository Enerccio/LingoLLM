import Foundation
import LingoClient
import Observation

/// The app as a whole: which server it talks to, the pairing, the profile studied and the grades waiting to be sent.
@MainActor
@Observable
public final class AppModel {
    public enum Phase: Equatable {
        /// Asking for the server.
        case setup
        /// Talking to the server.
        case working
        /// Showing a code the user approves on the server.
        case pairing(PairingCode)
        case ready
    }

    public private(set) var phase: Phase = .setup
    public var serverText = ""
    public var error: String?
    public private(set) var profiles: [Profile] = []
    public private(set) var profile: Profile?
    /// Grades given on the phone that the server has not got yet.
    public private(set) var pending = 0
    /// The last call could not reach the server.
    public private(set) var offline = false
    public private(set) var client: LingoClient?

    let store: CredentialStore
    let transport: HTTPTransport
    let defaults: UserDefaults
    public let cache: Cache
    public let outbox: Outbox
    private var pairingTask: Task<Void, Never>?

    static let serverKey = "lingollm.server"
    static let profileKey = "lingollm.profile"

    public init(store: CredentialStore = KeychainCredentialStore(), transport: HTTPTransport = URLSessionTransport(),
                defaults: UserDefaults = .standard, cache: Cache = .standard(),
                outbox: Outbox = Outbox(storage: FileOutboxStorage.standard())) {
        self.store = store
        self.transport = transport
        self.defaults = defaults
        self.cache = cache
        self.outbox = outbox
    }

    /// The app starts: straight to studying when it was signed in before.
    public func launch() async {
        guard let saved = defaults.string(forKey: Self.serverKey), let url = URL(string: saved) else { return }
        serverText = saved
        let client = makeClient(url)
        guard await client.signedIn else { return }
        self.client = client
        profiles = cache.read([Profile].self, "profiles") ?? []
        selectSaved()
        phase = .ready
        pending = await outbox.count
        await refreshProfiles()
        await sync()
    }

    private func makeClient(_ url: URL) -> LingoClient {
        LingoClient(server: url, store: store, transport: transport, clientName: Self.clientName)
    }

    static var clientName: String {
        #if os(iOS)
        "LingoLLM on iPhone"
        #else
        "LingoLLM on " + (Host.current().localizedName ?? "Mac")
        #endif
    }

    // MARK: signing in

    /// Pairs with the server the user typed (the device login).
    public func connect() async {
        guard let url = LingoClient.serverURL(serverText) else {
            error = "That is not a server address."
            return
        }
        await pair(url, offer: nil)
    }

    /// Signs in with an API key from the server's settings (Settings → API keys).
    public func useKey(_ key: String) async {
        guard let url = LingoClient.serverURL(serverText) else {
            error = "That is not a server address."
            return
        }
        guard !key.trimmingCharacters(in: .whitespaces).isEmpty else { return }
        error = nil
        phase = .working
        let client = makeClient(url)
        await client.useKey(key)
        await signedIn(client, url)
    }

    /// A pairing link of the server's QR code (`lingollm://pair?server=...&offer=...`): the screen that showed it approves the phone.
    public func open(_ link: URL) async {
        guard let (server, offer) = Self.pairing(from: link) else { return }
        serverText = server.absoluteString
        await pair(server, offer: offer)
    }

    static func pairing(from link: URL) -> (URL, String)? {
        guard link.scheme == "lingollm", link.host == "pair",
              let items = URLComponents(url: link, resolvingAgainstBaseURL: false)?.queryItems,
              let serverText = items.first(where: { $0.name == "server" })?.value,
              let server = LingoClient.serverURL(serverText), serverText.contains("://"),
              let offer = items.first(where: { $0.name == "offer" })?.value, !offer.isEmpty,
              offer.allSatisfy({ $0.isLetter || $0.isNumber || $0 == "-" || $0 == "_" }) else { return nil }
        return (server, offer)
    }

    private func pair(_ url: URL, offer: String?) async {
        pairingTask?.cancel()
        error = nil
        phase = .working
        let client = makeClient(url)
        await client.signOut()
        do {
            let code = try await client.startPairing(offer: offer)
            phase = .pairing(code)
            pairingTask = Task {
                do {
                    try await client.waitForApproval(code, askAtOnce: offer != nil)
                    await signedIn(client, url)
                } catch is CancellationError {
                } catch {
                    if !Task.isCancelled {
                        self.error = Self.message(error)
                        phase = .setup
                    }
                }
            }
        } catch {
            self.error = Self.message(error)
            phase = .setup
        }
    }

    public func cancelPairing() {
        pairingTask?.cancel()
        pairingTask = nil
        phase = .setup
    }

    private func signedIn(_ client: LingoClient, _ url: URL) async {
        do {
            let profiles = try await client.profiles()
            if defaults.string(forKey: Self.serverKey) != url.absoluteString {
                cache.clear()
                defaults.removeObject(forKey: Self.profileKey)
            }
            defaults.set(url.absoluteString, forKey: Self.serverKey)
            self.client = client
            self.profiles = profiles
            cache.write(profiles, "profiles")
            selectSaved()
            phase = .ready
        } catch {
            await client.signOut()
            self.error = Self.message(error)
            phase = .setup
        }
    }

    public func signOut() async {
        await client?.signOut()
        client = nil
        profiles = []
        profile = nil
        cache.clear()
        defaults.removeObject(forKey: Self.profileKey)
        phase = .setup
    }

    // MARK: profiles

    public func refreshProfiles() async {
        guard let client else { return }
        do {
            profiles = try await client.profiles()
            cache.write(profiles, "profiles")
            offline = false
            selectSaved()
        } catch {
            handle(error)
        }
    }

    public func select(_ profile: Profile) {
        self.profile = profile
        defaults.set(profile.uuid, forKey: Self.profileKey)
    }

    /// The profile chosen before, else the one the web opens, else the first.
    private func selectSaved() {
        let saved = defaults.string(forKey: Self.profileKey)
        profile = profiles.first { $0.uuid == saved } ?? profiles.first { $0.lastUsed == true } ?? profiles.first
    }

    // MARK: the grades

    /// Keeps a grade and sends what waits.
    public func record(_ answer: PendingAnswer) async {
        await outbox.add(answer)
        pending = await outbox.count
        await sync()
    }

    public func takeBack(answerId: String, card: StudyCard) async {
        guard let profile else { return }
        await outbox.takeBack(answerId: answerId, profile: profile.uuid, card: card.id, before: card.before)
        pending = await outbox.count
        await sync()
    }

    /// Sends the grades that wait; quiet when there is no connection.
    public func sync() async {
        guard let client else { return }
        do {
            try await outbox.flush(with: client)
            offline = false
        } catch {
            handle(error)
        }
        pending = await outbox.count
    }

    /// Notes a failure of a call: offline, or the pairing ended (back to the setup).
    func handle(_ error: Error) {
        if error.isOffline {
            offline = true
            return
        }
        if let error = error as? ServerError, error.status == 401 {
            Task { await signOut() }
            self.error = "The server no longer knows this phone. Sign in again."
            return
        }
        self.error = Self.message(error)
    }

    static func message(_ error: Error) -> String {
        if error.isOffline { return "The server can't be reached." }
        if let error = error as? ServerError { return error.message }
        return error.localizedDescription
    }
}
