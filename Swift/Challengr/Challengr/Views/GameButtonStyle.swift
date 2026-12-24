import SwiftUI

// Alle Knöpfe im Spiel. Regel: Eckig mit dunkler Unterkante = drückbar, Kapsel = nur Hinweis (Rang, Zähler).
// Gefüllt = die Hauptaktion (eine pro Bildschirm), quiet = Nebenaktion (Abbrechen, Ablehnen, Aufgeben).

struct GameButtonStyle: ButtonStyle {
    enum Size {
        case large, small

        var font: GameTextSize { self == .large ? .headline : .small }
        var tracking: CGFloat { self == .large ? 1 : 0.6 }
        var horizontal: CGFloat { self == .large ? 20 : 13 }
        var vertical: CGFloat { self == .large ? 15 : 9 }
        var radius: CGFloat { self == .large ? GameRadius.medium : GameRadius.small }
        /// Höhe der Unterkante, so weit gibt der Knopf beim Drücken nach.
        var depth: CGFloat { self == .large ? 5 : 3 }
    }

    var color: Color = .challengrYellow
    var size: Size = .large
    var quiet = false
    var fullWidth = false

    @Environment(\.isEnabled) private var isEnabled

    /// Weiß nur auf Rot: Auf Grün und Gelb ist weiße Schrift zu schwach lesbar.
    static func textColor(on color: Color) -> Color {
        color == .challengrRed ? .white : .challengrDark
    }

    func makeBody(configuration: Configuration) -> some View {
        let shape = RoundedRectangle(cornerRadius: size.radius, style: .continuous)
        let pressed = configuration.isPressed
        let depth = quiet ? 0 : size.depth

        configuration.label
            .gameFont(size.font, .black)
            .tracking(size.tracking)
            .lineLimit(1)
            .minimumScaleFactor(0.7)
            // nur bei zu wenig Breite schrumpfen, nie weil der Bildschirm in der Höhe eng ist
            .fixedSize(horizontal: false, vertical: true)
            .foregroundStyle(quiet ? .white.opacity(0.9) : Self.textColor(on: color))
            .padding(.horizontal, size.horizontal)
            .padding(.vertical, size.vertical)
            .frame(maxWidth: fullWidth ? .infinity : nil)
            .background {
                if quiet {
                    shape.fill(GameStyle.panelFill)
                    shape.strokeBorder(color.opacity(0.75), lineWidth: 1.5)
                } else {
                    shape.fill(color)
                    shape.strokeBorder(LinearGradient(colors: [.white.opacity(0.5), .clear],
                                                      startPoint: .top, endPoint: .center), lineWidth: 1.5)
                }
            }
            .offset(y: pressed ? depth : 0)
            .background {
                if !quiet {
                    shape.fill(color).overlay(shape.fill(.black.opacity(0.38))).offset(y: depth)
                }
            }
            // auch beim Umriss-Knopf, sonst sitzt er neben einem gefüllten versetzt
            .padding(.bottom, size.depth)
            .opacity(isEnabled ? (quiet && pressed ? 0.6 : 1) : 0.5)
            .animation(.easeOut(duration: 0.08), value: pressed)
            // Tippfläche nie unter 44 pt
            .frame(minWidth: 44, minHeight: 44)
            .contentShape(Rectangle())
    }
}

/// Für ganze Kacheln: gibt beim Drücken leicht nach.
struct GameTileStyle: ButtonStyle {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed && !reduceMotion ? 0.96 : 1)
            .brightness(configuration.isPressed ? -0.08 : 0)
            .animation(.easeOut(duration: 0.1), value: configuration.isPressed)
    }
}

/// Runder Glas-Knopf in Kopfzeilen (nur das Aussehen, z. B. als Label für ein Menü).
struct GameRoundIcon: View {
    let systemName: String

    var body: some View {
        Image(systemName: systemName)
            .font(.game(.body, .black))
            .foregroundStyle(.white)
            .frame(width: 40, height: 40)
            .background(Circle().fill(GameStyle.panelFill))
            .overlay(Circle().stroke(GameStyle.panelStroke, lineWidth: 1))
            .frame(width: 44, height: 44)
            .contentShape(Rectangle())
    }
}

/// Schließen, Zurück, Regeln: überall gleich groß und gleich gebaut.
struct GameRoundButton: View {
    let systemName: String
    let label: String
    let action: () -> Void

    var body: some View {
        Button(action: action) { GameRoundIcon(systemName: systemName) }
            .buttonStyle(GameTileStyle())
            .accessibilityLabel(label)
    }

    static func close(_ action: @escaping () -> Void) -> GameRoundButton {
        GameRoundButton(systemName: "xmark", label: String(localized: "Schließen"), action: action)
    }

    static func back(_ action: @escaping () -> Void) -> GameRoundButton {
        GameRoundButton(systemName: "chevron.left", label: String(localized: "Zurück"), action: action)
    }
}
