import SwiftUI

// Gemeinsamer Spiel-Look für Profil und Freunde – wie Battle- und Ergebnis-Screens:
// dunkler Marken-Hintergrund, Glas-Karten, Gelb als Akzent, 3D-Figuren statt Platzhaltern.

enum GameStyle {
    static let background = LinearGradient(colors: [Color.challengrDark, Color.black],
                                           startPoint: .top, endPoint: .bottom)
    static let panelFill = Color.white.opacity(0.07)
    static let panelStroke = Color.white.opacity(0.10)
    static let secondaryText = Color.white.opacity(0.75)
}

/// Glas-Karte auf dunklem Grund.
struct GamePanel: ViewModifier {
    var padding: CGFloat = 14
    var cornerRadius: CGFloat = GameRadius.large
    var highlight: Color? = nil

    func body(content: Content) -> some View {
        content
            .padding(padding)
            .background(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous).fill(GameStyle.panelFill))
            .overlay(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .stroke(highlight?.opacity(0.7) ?? GameStyle.panelStroke, lineWidth: highlight == nil ? 1 : 2)
            )
    }
}

extension View {
    func gamePanel(padding: CGFloat = 14, cornerRadius: CGFloat = GameRadius.large, highlight: Color? = nil) -> some View {
        modifier(GamePanel(padding: padding, cornerRadius: cornerRadius, highlight: highlight))
    }

    /// Dunkle Spielkarte für Fenster über der Karte (Spieler-Popup, Herausfordern) – wie Battle- und Sticker-Screens.
    func gameOverlayCard(cornerRadius: CGFloat = GameRadius.large) -> some View {
        modifier(GameOverlayCard(cornerRadius: cornerRadius))
    }
}

/// Feedback 04.11. ("Overlay passender zu Challengr"): statt heller Glas-Karte dunkel mit Marken-Rot.
struct GameOverlayCard: ViewModifier {
    var cornerRadius: CGFloat = GameRadius.large

    func body(content: Content) -> some View {
        content
            .background(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .fill(LinearGradient(colors: [Color(red: 0.24, green: 0.04, blue: 0.11), Color.challengrDark],
                                         startPoint: .top, endPoint: .bottom))
            )
            .overlay(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .stroke(Color.white.opacity(0.14), lineWidth: 1)
            )
            .shadow(color: .black.opacity(0.5), radius: 20, y: 10)
            .environment(\.colorScheme, .dark)
    }
}

/// Abschnitts-Überschrift: "DEINE FREUNDE  3"
struct GameSectionHeader: View {
    let title: String
    var count: Int? = nil

    var body: some View {
        HStack(spacing: 8) {
            Text(title.uppercased())
                .gameFont(.small, .black)
                .tracking(1.4)
                .foregroundColor(.white.opacity(0.85))
            if let count {
                Text("\(count)")
                    .gameFont(.caption, .black)
                    .foregroundColor(.challengrDark)
                    .padding(.horizontal, 7).padding(.vertical, 2)
                    .background(Capsule().fill(Color.challengrYellow))
            }
            Spacer(minLength: 0)
        }
    }
}

/// Statistik-Kachel mit Symbol.
struct GameStatTile: View {
    let icon: String
    let value: String
    let title: String
    var color: Color = .challengrYellow

    var body: some View {
        VStack(spacing: 6) {
            Image(systemName: icon)
                .gameFont(.headline, .bold)
                .foregroundColor(color)
            Text(value)
                .gameFont(.title, .black)
                .foregroundColor(.white)
                .lineLimit(1)
                .minimumScaleFactor(0.6)
            Text(title.uppercased())
                .gameFont(.caption, .black)
                .tracking(0.2)
                .foregroundColor(GameStyle.secondaryText)
                .lineLimit(1)
                .minimumScaleFactor(0.7)
        }
        // Drei bis vier Kacheln nebeneinander: mehr Wachstum hat keinen Platz
        .dynamicTypeSize(...DynamicTypeSize.xLarge)
        // Gleich hoch wie die Nachbarn; die Reihe braucht dafür `.fixedSize(horizontal: false, vertical: true)`
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .padding(.vertical, 10)
        .padding(.horizontal, 4)
        .gamePanel(padding: 0, cornerRadius: GameRadius.medium)
        .accessibilityElement(children: .combine)
    }
}

/// Runder Avatar mit der Figur eines Spielers und Rang-Ring.
struct CharacterBadge: View {
    let character: GameCharacter
    var ringColor: Color = .challengrYellow
    var size: CGFloat = 52

    var body: some View {
        Image(character.avatarImageName)
            .resizable()
            .scaledToFill()
            .frame(width: size, height: size)
            .background(CharacterBackdrop(character: character))
            .clipShape(Circle())
            .overlay(Circle().stroke(ringColor, lineWidth: 3))
            .shadow(color: .black.opacity(0.35), radius: 4, y: 2)
            .accessibilityHidden(true)
    }
}

/// Runder Hintergrund in der Farbe der Figur (hell in der Mitte, dunkler am Rand).
struct CharacterBackdrop: View {
    let character: GameCharacter

    var body: some View {
        Circle().fill(RadialGradient(colors: [character.themeColor.opacity(0.55), character.themeColor],
                                     center: .center, startRadius: 2, endRadius: 40))
    }
}

/// Kleiner Knopf mit Symbol (+ optionalem Text). Ohne Text von außen `.accessibilityLabel` setzen.
struct GamePillButton: View {
    let icon: String
    var title: String? = nil
    var color: Color = .challengrYellow
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                Image(systemName: icon)
                if let title { Text(title.uppercased()) }
            }
        }
        .buttonStyle(GameButtonStyle(color: color, size: .small))
        .accessibilityLabel(title ?? "")
    }
}
