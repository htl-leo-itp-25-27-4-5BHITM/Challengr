import SwiftUI

/// Badges im Profil. Regeln wie im Backend (`computeProfile`); offene zeigen, was noch fehlt.
enum ProfileBadge: String, CaseIterable, Identifiable {
    case firstWin = "first_win"
    case wins3 = "wins_3"
    case battles5 = "battles_5"
    case winStreak3 = "win_streak_3"

    var id: String { rawValue }

    var title: String {
        switch self {
        case .firstWin: return String(localized: "Erster Sieg")
        case .wins3: return String(localized: "Siegeszug")
        case .battles5: return String(localized: "Aktiv")
        case .winStreak3: return String(localized: "Streak")
        }
    }

    /// Text am verdienten Badge
    var earnedText: String {
        switch self {
        case .firstWin: return String(localized: "1 Battle gewonnen")
        case .wins3: return String(localized: "3 Siege")
        case .battles5: return String(localized: "5 Battles gespielt")
        case .winStreak3: return String(localized: "3 Wins in Folge")
        }
    }

    /// Text am offenen Badge
    var goalText: String {
        switch self {
        case .firstWin: return String(localized: "Gewinne 1 Battle")
        case .wins3: return String(localized: "Gewinne 3 Battles")
        case .battles5: return String(localized: "Spiel 5 Battles")
        case .winStreak3: return String(localized: "Gewinne 3 in Folge")
        }
    }

    var icon: String {
        switch self {
        case .firstWin: return "star.fill"
        case .wins3: return "flame.fill"
        case .battles5: return "bolt.fill"
        case .winStreak3: return "crown.fill"
        }
    }

    var color: Color {
        switch self {
        case .firstWin: return .challengrYellow
        case .wins3: return .challengrRed
        case .battles5: return .blue
        case .winStreak3: return .purple
        }
    }

    var goal: Int {
        switch self {
        case .firstWin: return 1
        case .wins3, .winStreak3: return 3
        case .battles5: return 5
        }
    }

    struct Stats {
        var battles = 0
        var wins = 0
        var winStreak = 0
    }

    private func value(_ stats: Stats) -> Int {
        switch self {
        case .firstWin, .wins3: return stats.wins
        case .battles5: return stats.battles
        case .winStreak3: return stats.winStreak
        }
    }

    /// Der Server entscheidet. Schickt er nichts, zählt der Verlauf.
    func isEarned(codes: [String], stats: Stats) -> Bool {
        if codes.isEmpty { return value(stats) >= goal }
        return codes.contains { $0.lowercased() == rawValue }
    }

    /// Fortschritt eines offenen Badges, nie voll (sonst stünde „3/3“ an einem gesperrten).
    func progress(_ stats: Stats) -> Int { min(max(value(stats), 0), goal - 1) }
}
