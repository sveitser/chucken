import AuthenticationServices
import CryptoKit
import Foundation
import Observation
import UIKit

/// Keeps this phone the same as your other devices, if you want. The rules are shared with the other apps.
@MainActor @Observable final class PhoneSync {
    /// Nil when it is off.
    private(set) var state: SyncState?
    private(set) var signInFailed = false
    @ObservationIgnored private var syncing: Syncing?
    @ObservationIgnored private let store: SyncStore
    @ObservationIgnored private let google = GoogleAccount()
    @ObservationIgnored private var open = false
    @ObservationIgnored private var finishing = UIBackgroundTaskIdentifier.invalid

    static var isOffered: Bool { !GoogleClients.shared.IOS.isEmpty }

    /// Only an app that keeps what it stores can be one of your devices, not one that runs a test.
    init(_ store: SyncStore, enabled: Bool) {
        self.store = store
        if enabled { begin() }
    }

    private func begin() {
        guard let device = Keychain.device.text, Keychain.refresh.text != nil else { return }
        state = SyncState(working: false, doneAt: nil, problem: nil)
        syncing = IosSyncKt.startSyncing(google: google, device: device, cache: Files(), store: store) { [weak self] new in
            // Kotlin calls this on the main thread.
            MainActor.assumeIsolated { if self?.syncing != nil { self?.state = new } }
        }
        if open { syncing?.start() }
    }

    func signIn() async {
        signInFailed = false
        do {
            guard try await google.signIn() else { return }
            if Keychain.device.text == nil { Keychain.device.text = UUID().uuidString }
            if syncing == nil { begin() } else { syncing?.changed() }
        } catch {
            signInFailed = true
        }
    }

    /// What is in Drive stays there, for your other devices.
    func turnOff() {
        syncing?.stop()
        syncing = nil
        state = nil
        Keychain.device.text = nil
        Keychain.refresh.text = nil
        Files().keep(md5s: [])
    }

    /// Something was stored on this phone.
    func changed() { syncing?.changed() }

    func start() {
        open = true
        syncing?.start()
    }

    /// The app leaves the screen: iOS gives it half a minute to send what is new.
    func stop() {
        open = false
        guard let syncing else { return }
        syncing.stop()
        finishing = UIApplication.shared.beginBackgroundTask { self.finish() }
        Task {
            _ = try? await syncing.once()
            finish()
        }
    }

    private func finish() {
        UIApplication.shared.endBackgroundTask(finishing)
        finishing = .invalid
    }
}

/// What was read from Drive. iOS may delete it, and then it is read again.
private final class Files: NSObject, SyncCache {
    private let folder = URL.cachesDirectory.appending(path: "sync")

    func get(md5: String) -> String? {
        guard let text = try? String(contentsOf: folder.appending(path: md5), encoding: .utf8), Md5Kt.md5(text: text) == md5 else { return nil }
        return text
    }

    func put(md5: String, text: String) {
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        try? text.write(to: folder.appending(path: md5), atomically: true, encoding: .utf8)
    }

    func keep(md5s: Set<String>) {
        for file in (try? FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)) ?? [] where !md5s.contains(file.lastPathComponent) {
            try? FileManager.default.removeItem(at: file)
        }
    }
}

/// Never in a backup or on another phone: one set up from a backup of this one is another device.
private enum Keychain: String {
    case device, refresh

    private var query: [CFString: Any] { [kSecClass: kSecClassGenericPassword, kSecAttrService: "dev.canto.sync", kSecAttrAccount: rawValue] }

    var text: String? {
        get {
            var found: CFTypeRef?
            guard SecItemCopyMatching(query.merging([kSecReturnData: true]) { $1 } as CFDictionary, &found) == errSecSuccess, let data = found as? Data else { return nil }
            return String(decoding: data, as: UTF8.self)
        }
        nonmutating set {
            SecItemDelete(query as CFDictionary)
            guard let newValue else { return }
            SecItemAdd(query.merging([kSecValueData: Data(newValue.utf8), kSecAttrAccessible: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly]) { $1 } as CFDictionary, nil)
        }
    }
}

/// Signs in with Google in the browser, once, as RFC 8252 says. No secret is needed.
private final class GoogleAccount: NSObject, Google, ASWebAuthenticationPresentationContextProviding, @unchecked Sendable {
    private struct Tokens: Decodable {
        let access_token: String
        let expires_in: Double
        let refresh_token: String?
        let scope: String?
    }

    private let lock = NSLock()
    private var current: (token: String, until: Date)?
    private let client = GoogleClients.shared.IOS
    /// The client's name backwards, which Info.plist does not need as only this sign-in listens for it.
    private var scheme: String { client.split(separator: ".").reversed().joined(separator: ".") }
    private var redirect: String { "\(scheme):/oauth2redirect" }

    @MainActor func presentationAnchor(for session: ASWebAuthenticationSession) -> ASPresentationAnchor {
        UIApplication.shared.connectedScenes.compactMap { ($0 as? UIWindowScene)?.keyWindow }.first ?? ASPresentationAnchor()
    }

    /// False if you changed your mind.
    @MainActor func signIn() async throws -> Bool {
        let verifier = Self.random(), state = Self.random()
        let challenge = Data(SHA256.hash(data: Data(verifier.utf8))).urlSafe
        var address = URLComponents(string: "https://accounts.google.com/o/oauth2/v2/auth")!
        address.queryItems = [
            "client_id": client, "redirect_uri": redirect, "response_type": "code", "scope": GoogleDrive.companion.SCOPE,
            "code_challenge": challenge, "code_challenge_method": "S256", "state": state,
        ].map { URLQueryItem(name: $0.key, value: $0.value) }
        let answer: URL
        do {
            answer = try await withCheckedThrowingContinuation { waiting in
                let session = ASWebAuthenticationSession(url: address.url!, callback: .customScheme(scheme)) { url, error in
                    if let url { waiting.resume(returning: url) } else { waiting.resume(throwing: error ?? URLError(.badServerResponse)) }
                }
                session.presentationContextProvider = self
                session.start()
            }
        } catch ASWebAuthenticationSessionError.canceledLogin {
            return false
        }
        let said = Dictionary(uniqueKeysWithValues: (URLComponents(url: answer, resolvingAgainstBaseURL: false)?.queryItems ?? []).map { ($0.name, $0.value ?? "") })
        guard said["state"] == state, let code = said["code"] else { throw URLError(.userAuthenticationRequired) }
        let (tokens, _) = try await ask(["grant_type": "authorization_code", "code": code, "code_verifier": verifier, "redirect_uri": redirect])
        guard let tokens, let refresh = tokens.refresh_token, tokens.scope?.contains(GoogleDrive.companion.SCOPE) == true else { throw URLError(.userAuthenticationRequired) }
        Keychain.refresh.text = refresh
        return true
    }

    private static func random() -> String { Data((0..<32).map { _ in UInt8.random(in: 0...255) }).urlSafe }

    private func ask(_ values: [String: String]) async throws -> (Tokens?, status: Int) {
        var request = URLRequest(url: URL(string: "https://oauth2.googleapis.com/token")!)
        request.httpMethod = "POST"
        request.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        let safe = CharacterSet.alphanumerics.union(CharacterSet(charactersIn: "-._~"))
        request.httpBody = Data(values.merging(["client_id": client]) { $1 }.map { "\($0)=\($1.addingPercentEncoding(withAllowedCharacters: safe)!)" }.joined(separator: "&").utf8)
        let (data, response) = try await URLSession.shared.data(for: request)
        let tokens = try? JSONDecoder().decode(Tokens.self, from: data)
        if let tokens { lock.withLock { current = (tokens.access_token, Date.now + tokens.expires_in - 60) } }
        return (tokens, (response as! HTTPURLResponse).statusCode)
    }

    func token(refused: String?) async throws -> String? {
        let known = lock.withLock { current }
        if let known, known.token != refused, known.until > .now { return known.token }
        guard let refresh = Keychain.refresh.text else { return nil }
        do {
            let (tokens, status) = try await ask(["grant_type": "refresh_token", "refresh_token": refresh])
            // 400 is that you took your permission back, or did not use it for half a year.
            if tokens == nil && status != 400 && status != 401 { throw SyncException(problem: .other, message: "\(status)").asError() }
            return tokens?.access_token
        } catch is URLError {
            throw SyncException(problem: .offline, message: nil).asError()
        }
    }

    func send(request: Request, token: String) async throws -> Reply {
        var web = URLRequest(url: URL(string: request.url)!)
        web.httpMethod = request.method
        web.cachePolicy = .reloadIgnoringLocalCacheData
        web.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        if let type = request.type { web.setValue(type, forHTTPHeaderField: "Content-Type") }
        web.httpBody = request.body.map { Data($0.utf8) }
        guard let (data, response) = try? await URLSession.shared.data(for: web) else { return Reply(status: 0, text: "") }
        return Reply(status: Int32((response as! HTTPURLResponse).statusCode), text: String(decoding: data, as: UTF8.self))
    }
}

private extension Data {
    var urlSafe: String { base64EncodedString().replacing("+", with: "-").replacing("/", with: "_").replacing("=", with: "") }
}
