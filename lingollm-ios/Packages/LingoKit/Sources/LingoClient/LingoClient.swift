import Foundation

/// The HTTP API of a LingoLLM server (`/api/v1`) and the device login (OAuth device grant, RFC 8628), as Joi's client does them.
///
/// An access token that ends is made again from the refresh token before a call, and after a 401; there is **one refresh at a
/// time** (a second one would use the refresh token the first one replaced, which ends the pairing).
public actor LingoClient {
    public let server: URL
    private let store: CredentialStore
    private let transport: HTTPTransport
    private let clientName: String
    private let now: @Sendable () -> Date
    private let decoder = JSONDecoder()
    private let encoder = JSONEncoder()
    private var refreshing: Task<Void, Error>?

    public static let clientID = "lingollm-ios"
    static let api = "/api/v1"

    public init(server: URL, store: CredentialStore, transport: HTTPTransport = URLSessionTransport(),
                clientName: String = "LingoLLM iOS", now: @escaping @Sendable () -> Date = { Date() }) {
        self.server = server
        self.store = store
        self.transport = transport
        self.clientName = clientName
        self.now = now
    }

    /// The address a user typed: `example.com` is `https://example.com`, a path is kept, the slash at the end is not.
    public static func serverURL(_ text: String) -> URL? {
        var value = text.trimmingCharacters(in: .whitespacesAndNewlines)
        while value.hasSuffix("/") { value.removeLast() }
        if value.isEmpty { return nil }
        if !value.contains("://") { value = "https://" + value }
        guard let url = URL(string: value), let scheme = url.scheme?.lowercased(), scheme == "http" || scheme == "https",
              url.host?.isEmpty == false else { return nil }
        return url
    }

    // MARK: credentials

    public var signedIn: Bool {
        let credentials = store.load()
        return credentials.authorization != nil && credentials.server == server.absoluteString
    }

    /// Keeps an API key the user made in the server's settings.
    public func useKey(_ key: String) {
        store.save(Credentials(token: key.trimmingCharacters(in: .whitespacesAndNewlines), server: server.absoluteString))
    }

    public func signOut() {
        store.save(Credentials())
    }

    /// The `Authorization` header now, after making an access token that ends again; nil for none.
    func authorization() async throws -> String? {
        let credentials = store.load()
        guard credentials.server == server.absoluteString else { return nil }
        if credentials.token == nil, credentials.refreshToken != nil,
           credentials.accessToken == nil || now() > (credentials.accessExpires ?? .distantPast).addingTimeInterval(-60) {
            try await refresh()
        }
        return store.load().authorization
    }

    // MARK: the device login

    /// Asks for a code the user approves on the server (the link opens the approval there). `offer` is the pairing offer of a QR code.
    public func startPairing(offer: String? = nil) async throws -> PairingCode {
        var form = ["client_id": Self.clientID, "client_name": clientName]
        if let offer { form["pairing_offer"] = offer }
        let (data, response) = try await post("/oauth/device_authorization", form)
        guard response.statusCode == 200 else {
            if response.statusCode == 404 {
                throw ServerError(status: 404, code: "device_login_off",
                                  message: "The server does not offer the device login. Turn it on in Administration → API access, or use an API key.")
            }
            throw oauthError(data, response)
        }
        let grant = try decoder.decode(DeviceAuthorization.self, from: data)
        return PairingCode(userCode: grant.userCode, link: grant.verificationUriComplete, deviceCode: grant.deviceCode,
                           expiresIn: grant.expiresIn, interval: grant.interval)
    }

    /// Asks once whether the code was approved: true when the tokens are kept, false while it waits; a refused or expired code throws.
    public func pollPairing(_ code: PairingCode) async throws -> Bool {
        let (data, response) = try await post("/oauth/token", [
            "grant_type": "urn:ietf:params:oauth:grant-type:device_code", "device_code": code.deviceCode,
            "client_id": Self.clientID,
        ])
        if response.statusCode == 200 {
            keep(try decoder.decode(TokenResponse.self, from: data))
            return true
        }
        let error = oauthError(data, response)
        if error.code == "authorization_pending" || error.code == "slow_down" { return false }
        throw error
    }

    /// Polls as often as the server wants until the code is approved or ends. Cancel the task to stop.
    public func waitForApproval(_ code: PairingCode, askAtOnce: Bool = false) async throws {
        var interval = max(1, code.interval)
        let end = now().addingTimeInterval(TimeInterval(code.expiresIn))
        var first = askAtOnce
        while now() < end {
            if first { first = false } else { try await Task.sleep(for: .seconds(interval)) }
            do {
                if try await pollPairing(code) { return }
            } catch let error as ServerError where error.code == "slow_down" {
                interval += 5
            }
        }
        throw ServerError(status: 400, code: "expired_token", message: "The code was not approved in time.")
    }

    // MARK: the calls

    public func profiles() async throws -> [Profile] {
        try await call("GET", Self.api + "/languages")
    }

    public func studyOverview(_ profile: String) async throws -> StudyOverview {
        try await call("GET", profilePath(profile) + "/study")
    }

    /// A session of the set of the deck (of All due cards without one); both sets without `set`.
    public func studySession(_ profile: String, deck: String?, set: StudySet? = nil) async throws -> StudySessionData {
        var parameters: [String] = []
        if let deck { parameters.append("deck=" + escaped(deck)) }
        if let set { parameters.append("set=" + set.rawValue) }
        let query = parameters.isEmpty ? "" : "?" + parameters.joined(separator: "&")
        return try await call("GET", profilePath(profile) + "/study/session" + query)
    }

    /// Sends graded answers (`id`, `card`, `grade`, `answered`); the server says what it did with each.
    public func sendAnswers(_ profile: String, _ answers: [PendingAnswer]) async throws -> [AnswerResult] {
        struct Body: Encodable {
            struct Answer: Encodable { let id, card, grade, answered: String }
            let answers: [Answer]
        }
        let body = Body(answers: answers.map {
            .init(id: $0.id, card: $0.card, grade: $0.grade.rawValue, answered: ISO8601DateFormatter().string(from: $0.answered))
        })
        let results: AnswerResults = try await call("POST", profilePath(profile) + "/study/answers", body: body)
        return results.answers
    }

    /// Takes a grade back: the card's level and schedule are put back to `before`.
    public func undo(_ profile: String, card: String, before: CardState) async throws {
        struct Body: Encodable { let card: String; let before: CardState }
        struct Reply: Decodable { let level: String }
        let _: Reply = try await call("POST", profilePath(profile) + "/study/undo", body: Body(card: card, before: before))
    }

    public func lessons(_ profile: String) async throws -> LessonList {
        try await call("GET", profilePath(profile) + "/lessons")
    }

    public func lesson(_ profile: String, _ lesson: String) async throws -> LessonDetail {
        try await call("GET", profilePath(profile) + "/lessons/" + escaped(lesson))
    }

    /// Starts writing a lesson: `NEXT` (today's, else an extra one), `MISTAKES` or `PRACTICE` of `source`.
    public func writeLesson(_ profile: String, kind: String = "NEXT", source: String? = nil, focus: String? = nil) async throws -> Job {
        struct Body: Encodable { let kind: String; let source: String?; let focus: String? }
        return try await call("POST", profilePath(profile) + "/lessons", body: Body(kind: kind, source: source, focus: focus))
    }

    /// Records answers of the exercises; answers the lesson as it is now.
    public func recordAnswers(_ profile: String, _ lesson: String, _ answers: [ExerciseAnswer]) async throws -> LessonDetail {
        struct Body: Encodable { let answers: [ExerciseAnswer] }
        return try await call("PUT", profilePath(profile) + "/lessons/" + escaped(lesson) + "/answers", body: Body(answers: answers))
    }

    /// Finishes the exercises and has them judged.
    public func finishLesson(_ profile: String, _ lesson: String) async throws -> Job {
        struct Body: Encodable {}
        return try await call("POST", profilePath(profile) + "/lessons/" + escaped(lesson) + "/finish", body: Body())
    }

    public func job(_ profile: String, _ job: String) async throws -> Job {
        try await call("GET", profilePath(profile) + "/lesson-jobs/" + escaped(job))
    }

    public func cancelJob(_ profile: String, _ job: String) async throws -> Job {
        try await call("DELETE", profilePath(profile) + "/lesson-jobs/" + escaped(job))
    }

    // MARK: the machinery

    private func profilePath(_ profile: String) -> String {
        Self.api + "/languages/" + escaped(profile)
    }

    private func escaped(_ part: String) -> String {
        part.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed.subtracting(CharacterSet(charactersIn: "/?&=#+"))) ?? part
    }

    private func url(_ path: String) -> URL {
        var base = server.absoluteString
        while base.hasSuffix("/") { base.removeLast() }
        return URL(string: base + path)!
    }

    private func call<T: Decodable>(_ method: String, _ path: String) async throws -> T {
        try await call(method, path, body: Optional<EmptyBody>.none)
    }

    private func call<T: Decodable, B: Encodable>(_ method: String, _ path: String, body: B?) async throws -> T {
        let used = try await authorization()
        guard used != nil else {
            throw ServerError(status: 401, code: "not_signed_in", message: "The app is not signed in to this server.")
        }
        var (data, response) = try await exchange(method, path, body: body, authorization: used)
        if response.statusCode == 401, try await refreshAfter(used) {
            (data, response) = try await exchange(method, path, body: body, authorization: store.load().authorization)
        }
        guard (200..<300).contains(response.statusCode) else { throw apiError(data, response) }
        return try decoder.decode(T.self, from: data)
    }

    private func exchange<B: Encodable>(_ method: String, _ path: String, body: B?, authorization: String?) async throws
        -> (Data, HTTPURLResponse) {
        var request = URLRequest(url: url(path), timeoutInterval: 30)
        request.httpMethod = method
        if let authorization { request.setValue(authorization, forHTTPHeaderField: "Authorization") }
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        if let body {
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
            request.httpBody = try encoder.encode(body)
        }
        return try await transport.send(request)
    }

    private func post(_ path: String, _ form: [String: String]) async throws -> (Data, HTTPURLResponse) {
        var request = URLRequest(url: url(path), timeoutInterval: 30)
        request.httpMethod = "POST"
        request.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        let unreserved = CharacterSet.alphanumerics.union(CharacterSet(charactersIn: "-._~"))
        request.httpBody = Data(form.sorted { $0.key < $1.key }.map {
            $0.key.addingPercentEncoding(withAllowedCharacters: unreserved)! + "="
                + $0.value.addingPercentEncoding(withAllowedCharacters: unreserved)!
        }.joined(separator: "&").utf8)
        return try await transport.send(request)
    }

    /// After a 401 to a call made with `used`: refreshes, unless another call did meanwhile. Returns whether to call again.
    private func refreshAfter(_ used: String?) async throws -> Bool {
        guard store.load().refreshToken != nil else { return false }
        if store.load().authorization == used {
            try await refresh()
        }
        return true
    }

    private func refresh() async throws {
        if let running = refreshing {
            return try await running.value
        }
        let task = Task { try await self.refreshNow() }
        refreshing = task
        defer { refreshing = nil }
        try await task.value
    }

    private func refreshNow() async throws {
        let credentials = store.load()
        guard let refreshToken = credentials.refreshToken else { return }
        let (data, response) = try await post("/oauth/token", [
            "grant_type": "refresh_token", "refresh_token": refreshToken, "client_id": Self.clientID,
        ])
        guard response.statusCode == 200 else {
            if response.statusCode == 400 || response.statusCode == 401 {
                // the pair is no longer good: the user pairs the app again
                store.save(Credentials())
            }
            throw oauthError(data, response)
        }
        keep(try decoder.decode(TokenResponse.self, from: data))
    }

    private func keep(_ tokens: TokenResponse) {
        store.save(Credentials(accessToken: tokens.accessToken, refreshToken: tokens.refreshToken,
                               accessExpires: now().addingTimeInterval(TimeInterval(tokens.expiresIn)),
                               server: server.absoluteString))
    }

    private func apiError(_ data: Data, _ response: HTTPURLResponse) -> ServerError {
        let message = (try? decoder.decode(ApiErrorBody.self, from: data))?.error ?? "HTTP \(response.statusCode)"
        return ServerError(status: response.statusCode, code: "http_\(response.statusCode)", message: message)
    }

    private func oauthError(_ data: Data, _ response: HTTPURLResponse) -> ServerError {
        if let error = try? decoder.decode(OAuthError.self, from: data) {
            return ServerError(status: response.statusCode, code: error.error,
                               message: error.errorDescription ?? error.error.replacingOccurrences(of: "_", with: " "))
        }
        return ServerError(status: response.statusCode, code: "http_\(response.statusCode)", message: "HTTP \(response.statusCode)")
    }
}

private struct EmptyBody: Encodable {}
