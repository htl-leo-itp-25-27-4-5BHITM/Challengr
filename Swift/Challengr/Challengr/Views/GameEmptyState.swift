import SwiftUI

/// Leerer Zustand: Figur, ein Satz und der nächste Schritt. Nie nur eine graue Zeile („Noch keine …“).
struct GameEmptyState: View {
    struct Action: Identifiable {
        let title: String
        let icon: String
        /// Nebenaktion: nur Umriss. Gelb höchstens einmal pro Bildschirm.
        var quiet = false
        let run: () -> Void

        var id: String { title }
    }

    /// Standard: die eigene Figur
    var character: GameCharacter = AvatarPresets.persistedPreset().character ?? .own
    let title: String
    let text: String
    var actions: [Action] = []

    @Environment(\.dynamicTypeSize) private var typeSize

    /// Große Schrift: Figur über dem Text und Knöpfe untereinander, nebeneinander bliebe für beides zu wenig Platz
    private var stacked: Bool { typeSize > .xLarge }
    /// Am SE kleiner, damit der Knopf ohne Scrollen zu sehen ist
    private var figureSize: CGFloat { stacked ? (GameScreen.isSmall ? 72 : 120) : 104 }

    var body: some View {
        VStack(spacing: 14) {
            let content = stacked ? AnyLayout(VStackLayout(spacing: 10)) : AnyLayout(HStackLayout(spacing: 12))
            content {
                Image(character.imageName)
                    .resizable()
                    .scaledToFit()
                    .frame(width: figureSize, height: figureSize)
                    .background(alignment: .bottom) {
                        HeroGlow().frame(width: figureSize * 1.1, height: figureSize * 0.4)
                    }
                    .accessibilityHidden(true)

                VStack(alignment: stacked ? .center : .leading, spacing: 4) {
                    Text(title)
                        .gameFont(.headline, .black)
                        .foregroundStyle(.white)
                    Text(text)
                        .gameFont(.small, .medium)
                        .foregroundStyle(GameStyle.secondaryText)
                }
                .multilineTextAlignment(stacked ? .center : .leading)
                .fixedSize(horizontal: false, vertical: true)
                .frame(maxWidth: .infinity, alignment: stacked ? .center : .leading)
                .accessibilityElement(children: .combine)
            }

            if !actions.isEmpty {
                let layout = stacked ? AnyLayout(VStackLayout(spacing: 8)) : AnyLayout(HStackLayout(spacing: 10))
                layout {
                    ForEach(actions) { action in
                        Button(action: action.run) {
                            HStack(spacing: 6) {
                                Image(systemName: action.icon).accessibilityHidden(true)
                                Text(action.title.uppercased())
                            }
                        }
                        .buttonStyle(GameButtonStyle(size: .small, quiet: action.quiet, fullWidth: true))
                    }
                }
            }
        }
        .frame(maxWidth: .infinity)
        .gamePanel(padding: 14, cornerRadius: GameRadius.medium)
    }
}
