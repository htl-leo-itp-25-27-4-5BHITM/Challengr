import Foundation

/// Fragt vor dem Herausfordern, wie viele gewertete Liga-Battles gegen diesen Spieler heute noch frei sind.
final class RatedLimitService {
    nonisolated deinit {} // sonst Absturz beim Freigeben, siehe DeinitTests
    /// nil = unbekannt (Übungs-Bot, alter Server, kein Netz): dann zeigt die App nichts an.
    func load(opponentId: String) async -> RatedLimit? {
        let url = BackendConfig.apiURL("api/league/rated-left").appendingPathComponent(opponentId)
        guard let (data, _) = try? await API.data(from: url) else { return nil }
        return try? JSONDecoder().decode(RatedLimit.self, from: data)
    }
}
