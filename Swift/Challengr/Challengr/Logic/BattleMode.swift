import SwiftUI

/// Spielmodus eines Battles – gleiche Werte wie im Backend (`BattleMode`).
enum BattleMode: String, CaseIterable, Identifiable {
    /// Es geht um nichts: Kategorie und Challenge frei wählbar.
    case friendly = "FRIENDLY"
    /// Es geht um nichts: Quiz-Show wie in der Liga.
    case friendlyQuiz = "FRIENDLY_QUIZ"
    /// Liga, Wissen: Quiz-Show mit 4 Fragen.
    case rankedKnowledge = "RANKED_KNOWLEDGE"
    /// Liga, Real-Life: zufällige vom Handy gemessene Challenge.
    /// Beide Liga-Modi spielen um dieselben Trophäen.
    case rankedRealLife = "RANKED_REALLIFE"

    var id: String { rawValue }

    /// Unbekannt oder fehlend (alte Server) → Friendly.
    init(serverValue: String?) {
        self = serverValue.flatMap(BattleMode.init(rawValue:)) ?? .friendly
    }

    var isRanked: Bool { self == .rankedKnowledge || self == .rankedRealLife }

    /// Quiz-Show mit 4 Fragen (Liga oder Friendly).
    var isQuiz: Bool { self == .rankedKnowledge || self == .friendlyQuiz }

    var title: String {
        switch self {
        case .friendly:        return "Friendly"
        case .friendlyQuiz:    return String(localized: "Friendly · Quiz-Show")
        case .rankedKnowledge: return String(localized: "Liga · Quiz-Show")
        case .rankedRealLife:  return String(localized: "Liga · Real-Life")
        }
    }

    /// Name innerhalb der Liga-Auswahl ("Quiz-Show" / "Real-Life-Challenge")
    var shortTitle: String {
        switch self {
        case .friendly:        return "Friendly"
        case .friendlyQuiz, .rankedKnowledge: return String(localized: "Quiz-Show")
        case .rankedRealLife:  return String(localized: "Real-Life-Challenge")
        }
    }

    var subtitle: String {
        switch self {
        case .friendly:        return String(localized: "Es geht um nichts – du wählst die Challenge")
        case .friendlyQuiz:    return String(localized: "Quiz-Show · 4 Fragen · ohne Trophäen")
        case .rankedKnowledge: return String(localized: "Quiz-Show · 4 Fragen · Tempo zählt")
        case .rankedRealLife:  return String(localized: "Zufällige Handy-Challenge · gemessen")
        }
    }

    var icon: String {
        switch self {
        case .friendly:        return "hand.wave.fill"
        case .friendlyQuiz:    return "brain.head.profile"
        case .rankedKnowledge: return "brain.head.profile"
        case .rankedRealLife:  return "figure.run"
        }
    }

    var color: Color {
        switch self {
        case .friendly, .friendlyQuiz: return .challengrGreen
        case .rankedKnowledge: return .purple
        case .rankedRealLife:  return .challengrRed
        }
    }

    /// Text für die Trophäen-Änderung auf dem Ergebnis-Screen.
    func trophyText(delta: Int) -> String {
        switch self {
        case .friendly, .friendlyQuiz: return String(localized: "Friendly – es ging um nichts")
        case .rankedKnowledge, .rankedRealLife: return String(localized: "\(delta >= 0 ? "+" : "")\(delta) Trophäen")
        }
    }
}
