import Foundation

/// Tageslimit der Liga: wie viele gewertete Battles ein Paar heute noch hat.
/// Gezählt wird nur am Server (`GET /api/league/rated-left/{gegnerId}` und `ratedLeft` in den Battle-Nachrichten).
struct RatedLimit: Codable, Equatable {
    /// Noch frei, das nächste bzw. angefragte Battle mitgezählt (0 = zählt nicht mehr).
    let left: Int
    let limit: Int

    var reached: Bool { left <= 0 }

    /// Zeile unter der Spielart-Auswahl.
    var pickerText: String {
        if left <= 1 { return Self.requestText(left: left) ?? "" }
        return String(localized: "Heute noch \(left) von \(limit) gewerteten Liga-Battles")
    }

    /// Zeile in einer Anfrage: nur, wenn es für die Entscheidung zählt (letztes oder keines mehr).
    static func requestText(left: Int?) -> String? {
        guard let left else { return nil }
        if left <= 0 { return String(localized: "Ohne Wertung: Tageslimit erreicht") }
        return left == 1 ? String(localized: "Letztes gewertetes Liga-Battle heute") : nil
    }
}
