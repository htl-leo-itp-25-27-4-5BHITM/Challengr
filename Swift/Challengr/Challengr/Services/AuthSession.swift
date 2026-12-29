import Foundation

extension Notification.Name {
    /// Login abgelaufen und nicht erneuerbar → zurück zum Login-Screen.
    static let authExpired = Notification.Name("challengr.authExpired")
    /// Der Server hat das Konto gesperrt (`object`: `BanInfo`).
    static let accountBanned = Notification.Name("challengr.accountBanned")
}

/// Ergebnis der Token-Erneuerung. `unreachable`: kein Netz oder Störung, der Login gilt vermutlich noch.
nonisolated enum TokenRefresh: Sendable {
    case ok, rejected, unreachable

    /// Nur 400 und 401 heißen bei Keycloak „Token abgelaufen oder widerrufen“; 404, 429 oder 5xx sind Störungen.
    init(status: Int) {
        switch status {
        case 200: self = .ok
        case 400, 401: self = .rejected
        default: self = .unreachable
        }
    }
}

/// Gesperrtes Konto: bis wann und warum.
nonisolated struct BanInfo: Equatable, Sendable {
    let until: Date?
    let reason: String

    /// `{"error":"banned","banUntil":"2026-12-30T10:00:00Z","banReason":"…"}`, sonst nil
    init?(body: Data) {
        guard let json = try? JSONSerialization.jsonObject(with: body) as? [String: Any],
              json["error"] as? String == "banned" else { return nil }
        reason = json["banReason"] as? String ?? ""
        let text = json["banUntil"] as? String ?? ""
        // Der Server schickt mal mit, mal ohne Sekundenbruchteile (bis zu 9 Stellen)
        let plain = text.replacingOccurrences(of: #"\.\d+"#, with: "", options: .regularExpression)
        until = ISO8601DateFormatter().date(from: plain)
    }
}

/// Zentrale Stelle für das Keycloak-Token: jede Anfrage ans Backend bekommt
/// `Authorization: Bearer …`, abgelaufene Tokens werden mit dem Refresh-Token erneuert.
/// `nonisolated` + Lock, weil Services und der WebSocket von verschiedenen Threads aus fragen.
nonisolated final class AuthSession: @unchecked Sendable {
    static let shared = AuthSession()

    private let lock = NSLock()
    private var accessToken: String?
    private var expiresAt: Date?
    private var refreshing: Task<TokenRefresh, Never>?
    /// Erneuert das Token (gesetzt von `KeycloakAuthService`); `.ok` = neues Token liegt bereit.
    private var refresher: (@Sendable () async -> TokenRefresh)?

    /// Nur Debug-Builds im Test-Harness: dort gibt es kein Keycloak und das lokale Test-Backend
    /// akzeptiert stattdessen den Header X-Player-Id. Der echte Server ignoriert ihn.
    private let devPlayerId: String? = {
        #if DEBUG
        return ProcessInfo.processInfo.environment["AUDIT_PLAYER_ID"]
        #else
        return nil
        #endif
    }()

    /// Token gilt als abgelaufen, wenn es in weniger als 30 s abläuft.
    static let refreshMargin: TimeInterval = 30

    func update(accessToken: String?, expiresIn: TimeInterval?, now: Date = Date()) {
        lock.lock(); defer { lock.unlock() }
        self.accessToken = accessToken
        self.expiresAt = expiresIn.map { now.addingTimeInterval($0) }
    }

    func setRefresher(_ refresher: (@Sendable () async -> TokenRefresh)?) {
        lock.lock(); defer { lock.unlock() }
        self.refresher = refresher
    }

    func clear() {
        update(accessToken: nil, expiresIn: nil)
        setRefresher(nil)
    }

    var currentToken: String? {
        lock.lock(); defer { lock.unlock() }
        return accessToken
    }

    func needsRefresh(now: Date = Date()) -> Bool {
        lock.lock(); defer { lock.unlock() }
        guard accessToken != nil, let expiresAt else { return false }
        return expiresAt.timeIntervalSince(now) < Self.refreshMargin
    }

    /// Erneuert das Token, falls es bald abläuft. Gleichzeitige Aufrufe teilen sich eine Erneuerung.
    @discardableResult
    func refreshIfNeeded(force: Bool = false) async -> TokenRefresh {
        guard force || needsRefresh() else { return currentToken != nil ? .ok : .rejected }
        let task: Task<TokenRefresh, Never>? = {
            lock.lock(); defer { lock.unlock() }
            if let refreshing { return refreshing }
            guard let refresher else { return nil }
            let t = Task { await refresher() }
            refreshing = t
            return t
        }()
        guard let task else { return .rejected }
        let result = await task.value
        lock.lock(); refreshing = nil; lock.unlock()
        return result
    }

    /// Login-Header an eine Anfrage hängen.
    func authorize(_ request: inout URLRequest) {
        if let token = currentToken {
            request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        }
        if let devPlayerId {
            request.setValue(devPlayerId, forHTTPHeaderField: "X-Player-Id")
        }
        // Backend lost Challenges passend zu Plattform und Build aus (Android kann nicht alle)
        request.setValue("ios", forHTTPHeaderField: "X-App-Platform")
        request.setValue(Self.appVersion, forHTTPHeaderField: "X-App-Version")
        request.setValue(AppFeatures.header, forHTTPHeaderField: "X-App-Features")
    }

    private static let appVersion = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "?"
}

/// Alle Backend-Anfragen der App: mit Login, Token-Erneuerung und Rückfall zum Login bei 401.
nonisolated enum API {
    static func data(from url: URL) async throws -> (Data, URLResponse) {
        try await data(for: URLRequest(url: url))
    }

    static func data(for request: URLRequest) async throws -> (Data, URLResponse) {
        let session = AuthSession.shared
        await session.refreshIfNeeded()
        var authorized = request
        session.authorize(&authorized)
        let (data, response) = try await URLSession.shared.data(for: authorized)

        if (response as? HTTPURLResponse)?.statusCode == 403, let ban = BanInfo(body: data) {
            await MainActor.run { NotificationCenter.default.post(name: .accountBanned, object: ban) }
        }
        guard (response as? HTTPURLResponse)?.statusCode == 401, session.currentToken != nil else {
            return (data, response)
        }
        // Token abgelaufen oder widerrufen: einmal erneuern und wiederholen
        switch await session.refreshIfNeeded(force: true) {
        case .unreachable:
            return (data, response) // angemeldet bleiben, der nächste Versuch klappt vielleicht
        case .rejected:
            break
        case .ok:
            var retry = request
            session.authorize(&retry)
            let (retryData, retryResponse) = try await URLSession.shared.data(for: retry)
            if (retryResponse as? HTTPURLResponse)?.statusCode != 401 {
                return (retryData, retryResponse)
            }
        }
        await MainActor.run { NotificationCenter.default.post(name: .authExpired, object: nil) }
        return (data, response)
    }
}
