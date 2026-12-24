import SwiftUI

// Listen im Spiel-Look (Einstellungen, Hinzufügen, Blockierte Spieler): ersetzt die iOS-Form.

/// Überschrift, Glas-Karte mit Zeilen und optional ein erklärender Satz darunter.
struct GameRowGroup<Content: View>: View {
    let title: String?
    var footer: String?
    @ViewBuilder let content: Content

    init(_ title: String? = nil, footer: String? = nil, @ViewBuilder content: () -> Content) {
        self.title = title
        self.footer = footer
        self.content = content()
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if let title {
                GameSectionHeader(title: title).accessibilityAddTraits(.isHeader)
            }
            VStack(spacing: 0) { content }
                .gamePanel(padding: 0, cornerRadius: GameRadius.medium)
            if let footer { GameFootnote(footer) }
        }
    }
}

/// Erklärender Satz unter einer Karte
struct GameFootnote: View {
    let text: String

    init(_ text: String) { self.text = text }

    var body: some View {
        Text(text)
            .gameFont(.small, .medium)
            .foregroundStyle(GameStyle.secondaryText)
            .fixedSize(horizontal: false, vertical: true)
            .padding(.horizontal, 4)
    }
}

/// Inhalt einer Zeile: Symbol und Text. Als Label für Toggle, Button oder Link.
struct GameRowLabel: View {
    let icon: String
    let title: String
    /// Unwiderrufliches (Konto löschen): Symbol auf Rot
    var destructive = false
    /// Pfeil rechts: dahinter öffnet sich etwas
    var chevron = false

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: icon)
                .font(.game(.body, .bold))
                .foregroundStyle(destructive ? .white : Color.challengrYellow)
                .frame(width: 34, height: 34)
                .background(RoundedRectangle(cornerRadius: GameRadius.small, style: .continuous)
                    .fill(destructive ? Color.challengrRed : Color.challengrYellow.opacity(0.14)))
                .accessibilityHidden(true)
            Text(title)
                .gameFont(.body, .bold)
                .foregroundStyle(.white)
                .multilineTextAlignment(.leading)
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 0)
            if chevron {
                Image(systemName: "chevron.right")
                    .gameFont(.small, .black)
                    .foregroundStyle(GameStyle.secondaryText)
                    .accessibilityHidden(true)
            }
        }
    }
}

struct GameRowDivider: View {
    var body: some View {
        Rectangle().fill(GameStyle.panelStroke).frame(height: 1).padding(.leading, 60)
    }
}

/// Ganze Zeile antippbar, wird beim Drücken heller.
struct GameRowButtonStyle: ButtonStyle {
    @Environment(\.isEnabled) private var isEnabled

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .gameRow()
            .background(Color.white.opacity(configuration.isPressed ? 0.08 : 0))
            .opacity(isEnabled ? 1 : 0.5)
            .contentShape(Rectangle())
    }
}

extension View {
    /// Abstände einer Zeile in `GameRowGroup`
    func gameRow() -> some View {
        padding(.horizontal, 14)
            .padding(.vertical, 9)
            .frame(maxWidth: .infinity, minHeight: 52, alignment: .leading)
    }
}
