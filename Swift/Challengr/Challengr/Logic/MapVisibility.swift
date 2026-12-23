import Foundation

/// Wer den Spieler auf der Karte sieht (immer nur in der Nähe und nur ungefähr). Werte wie am Server.
enum MapVisibility: String, CaseIterable, Identifiable {
    case everyone = "EVERYONE"
    case friends = "FRIENDS"
    case nobody = "NOBODY"

    var id: String { rawValue }

    var title: String {
        switch self {
        case .everyone: String(localized: "Alle in der Nähe")
        case .friends: String(localized: "Nur Freunde")
        case .nobody: String(localized: "Niemand")
        }
    }

    var explanation: String {
        switch self {
        case .everyone: String(localized: "Auch Spieler, die du nicht kennst, sehen dich und können dich herausfordern.")
        case .friends: String(localized: "Nur deine Freunde in der Nähe sehen dich. Fremde können dich nicht herausfordern.")
        case .nobody: String(localized: "Du tauchst bei niemandem auf der Karte auf, auch nicht bei Freunden.")
        }
    }

    var icon: String {
        switch self {
        case .everyone: "person.3.fill"
        case .friends: "person.2.fill"
        case .nobody: "eye.slash.fill"
        }
    }

    /// Stufe, die für das eigene Konto gerade gilt – auch wenn der Spieler noch nie gefragt wurde.
    static func current(of me: PlayerDTO) -> MapVisibility {
        me.visibility.flatMap(MapVisibility.init) ?? (me.invisible == true ? .nobody : .everyone)
    }

    /// Bestehende Spieler einmal fragen: der Server kennt noch keine bewusste Wahl.
    static func needsAnswer(_ me: PlayerDTO) -> Bool {
        me.visibility == nil
    }
}
