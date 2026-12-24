import SwiftUI

// Schriftstufen und Eckenradien für die ganze App. Keine eigenen Zahlen in den Views, immer eine Stufe nehmen.

/// Schriftstufen in Punkt bei normaler Systemschrift. Nichts ist kleiner als 11 pt.
enum GameTextSize: CGFloat {
    /// Plaketten, Zähler, Zusätze in Großbuchstaben
    case caption = 11
    /// Nebentexte, Abschnitts-Überschriften
    case small = 13
    /// Fließtext
    case body = 15
    /// Knöpfe, Namen, betonte Zeilen
    case headline = 17
    /// Titel von Karten
    case title = 20
    /// Titel von Bildschirmen
    case screenTitle = 24
    /// Ergebnisse, große Zahlen
    case hero = 28
    case display = 34
}

extension Font {
    /// Feste Größe: nur für Karten-Pins und Symbole in festen Kreisen. Sonst `.gameFont(…)` nehmen.
    static func game(_ size: GameTextSize, _ weight: Font.Weight = .medium, design: Font.Design = .rounded) -> Font {
        .system(size: size.rawValue, weight: weight, design: design)
    }
}

/// Wächst mit „Größerer Text“ in den iPhone-Einstellungen mit (begrenzt durch `gameTypeLimit`).
private struct GameFontModifier: ViewModifier {
    @ScaledMetric private var size: CGFloat
    let weight: Font.Weight
    let design: Font.Design

    init(size: GameTextSize, weight: Font.Weight, design: Font.Design) {
        _size = ScaledMetric(wrappedValue: size.rawValue, relativeTo: .body)
        self.weight = weight
        self.design = design
    }

    func body(content: Content) -> some View {
        content.font(.system(size: size, weight: weight, design: design))
    }
}

extension View {
    func gameFont(_ size: GameTextSize, _ weight: Font.Weight = .medium, design: Font.Design = .rounded) -> some View {
        modifier(GameFontModifier(size: size, weight: weight, design: design))
    }

    /// Obergrenze für die ganze App: darüber brechen die Battle-Bildschirme mit festen Höhen.
    func gameTypeLimit() -> some View {
        dynamicTypeSize(...DynamicTypeSize.xxxLarge)
    }
}

enum GameScreen {
    /// iPhone SE und ähnlich niedrige Bildschirme (667 pt): Vorschauen und Listen kürzer halten
    static var isSmall: Bool { UIScreen.main.bounds.height < 700 }
}

enum GameRadius {
    /// Balken, Podeste und andere sehr kleine Flächen
    static let bar: CGFloat = 6
    /// Kleine Knöpfe, Bilder in Karten, Eingabefelder
    static let small: CGFloat = 12
    /// Karten, Listenzeilen, große Knöpfe
    static let medium: CGFloat = 16
    /// Große Karten und Fenster über der Karte
    static let large: CGFloat = 24
}
