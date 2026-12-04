import Foundation
import Security

/// One HTTP call, so that tests have none of the network.
public protocol HTTPTransport: Sendable {
    func send(_ request: URLRequest) async throws -> (Data, HTTPURLResponse)
}

public struct URLSessionTransport: HTTPTransport {
    private let session: URLSession

    public init(session: URLSession = URLSession(configuration: .ephemeral)) {
        self.session = session
    }

    public func send(_ request: URLRequest) async throws -> (Data, HTTPURLResponse) {
        let (data, response) = try await session.data(for: request, delegate: SameServerRedirects(original: request))
        guard let http = response as? HTTPURLResponse else { throw URLError(.badServerResponse) }
        return (data, http)
    }
}

/// A server behind a proxy often sends `http://` to `https://` with a 301, which URLSession follows as a GET without the body: a
/// POST would get "Use POST". A redirect to the same host (http to https, or the same scheme) repeats the call as it was, with its
/// method, body and headers; one to another host is followed as URLSession does, without the credentials.
final class SameServerRedirects: NSObject, URLSessionTaskDelegate, Sendable {
    private let original: URLRequest

    init(original: URLRequest) {
        self.original = original
    }

    static func redirect(_ original: URLRequest, to proposed: URLRequest) -> URLRequest {
        guard let from = original.url, let to = proposed.url, let host = from.host?.lowercased(), to.host?.lowercased() == host,
              to.scheme == from.scheme || (from.scheme == "http" && to.scheme == "https") else {
            var other = proposed
            other.setValue(nil, forHTTPHeaderField: "Authorization")
            return other
        }
        var again = original
        again.url = to
        return again
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest) async -> URLRequest? {
        Self.redirect(original, to: request)
    }
}

/// The server answered with an error: `code` is OAuth's (`authorization_pending`...) or `http_<status>`; `message` the server's text.
public struct ServerError: Error, Equatable, CustomStringConvertible, LocalizedError, Sendable {
    public let status: Int
    public let code: String
    public let message: String

    public init(status: Int, code: String, message: String) {
        self.status = status
        self.code = code
        self.message = message
    }

    public var description: String { "\(status) \(code): \(message)" }
    public var errorDescription: String? { message }
}

extension Error {
    /// Whether the error is the network's (no connection, a timeout), not an answer of the server: the call may be made again later.
    public var isOffline: Bool {
        if let error = self as? URLError {
            return [.notConnectedToInternet, .networkConnectionLost, .timedOut, .cannotConnectToHost, .cannotFindHost,
                    .dnsLookupFailed, .internationalRoamingOff, .dataNotAllowed, .secureConnectionFailed]
                .contains(error.code)
        }
        return false
    }
}

/// What the app has to call the server: an API key the user pasted, or the OAuth pair of the device login.
public struct Credentials: Codable, Hashable, Sendable {
    public var token: String?
    public var accessToken: String?
    public var refreshToken: String?
    public var accessExpires: Date?
    /// The server the credentials belong to: no other server gets them.
    public var server: String?

    public init(token: String? = nil, accessToken: String? = nil, refreshToken: String? = nil, accessExpires: Date? = nil,
                server: String? = nil) {
        self.token = token
        self.accessToken = accessToken
        self.refreshToken = refreshToken
        self.accessExpires = accessExpires
        self.server = server
    }

    public var authorization: String? {
        if let token { return "Bearer " + token }
        if let accessToken { return "Bearer " + accessToken }
        return nil
    }
}

/// Where the credentials are kept: the Keychain on the phone, memory in tests.
public protocol CredentialStore: Sendable {
    func load() -> Credentials
    func save(_ credentials: Credentials)
}

public final class MemoryCredentialStore: CredentialStore, @unchecked Sendable {
    private let lock = NSLock()
    private var credentials: Credentials

    public init(_ credentials: Credentials = Credentials()) {
        self.credentials = credentials
    }

    public func load() -> Credentials { lock.withLock { credentials } }
    public func save(_ credentials: Credentials) { lock.withLock { self.credentials = credentials } }
}

/// The credentials as one generic password of the Keychain, JSON in it, only on this device.
public final class KeychainCredentialStore: CredentialStore, @unchecked Sendable {
    private let service: String
    private let account: String

    public init(service: String = "lingollm", account: String = "credentials") {
        self.service = service
        self.account = account
    }

    private var query: [String: Any] {
        [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service, kSecAttrAccount as String: account]
    }

    public func load() -> Credentials {
        var search = query
        search[kSecReturnData as String] = true
        search[kSecMatchLimit as String] = kSecMatchLimitOne
        var item: CFTypeRef?
        guard SecItemCopyMatching(search as CFDictionary, &item) == errSecSuccess, let data = item as? Data,
              let credentials = try? JSONDecoder().decode(Credentials.self, from: data) else {
            return Credentials()
        }
        return credentials
    }

    public func save(_ credentials: Credentials) {
        SecItemDelete(query as CFDictionary)
        guard credentials.authorization != nil, let data = try? JSONEncoder().encode(credentials) else { return }
        var add = query
        add[kSecValueData as String] = data
        add[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        SecItemAdd(add as CFDictionary, nil)
    }
}
