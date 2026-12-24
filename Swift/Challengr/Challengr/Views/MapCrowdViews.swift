import SwiftUI

/// Viele Spieler auf einem Fleck: eine Figur mit Zahl – ein Tipp öffnet die Liste "Spieler hier".
struct MapCrowdPin: View {
    let front: GameCharacter
    let count: Int
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            MapCharacterPin(character: front, ringColor: .white, seed: "crowd")
                .overlay(alignment: .top) {
                    HStack(spacing: 3) {
                        Image(systemName: "person.3.fill").gameFont(.caption, .black)
                        Text("\(count)").gameFont(.small, .black)
                    }
                    .foregroundColor(.challengrDark)
                    .padding(.horizontal, 8).padding(.vertical, 4)
                    .background(Capsule().fill(Color.challengrYellow))
                    .overlay(Capsule().stroke(Color.white, lineWidth: 2))
                    .shadow(color: .black.opacity(0.3), radius: 3, y: 2)
                }
        }
        .buttonStyle(.plain)
        .accessibilityLabel("\(count) Spieler hier – tippen zum Auswählen")
    }
}

/// Liste der Spieler auf einem vollen Fleck; ein Tipp wählt einen aus (öffnet sein Popup auf der Karte).
struct MapCrowdSheet: View {
    struct Entry: Identifiable {
        let id: String
        let name: String
        let rankName: String
        let character: GameCharacter
        let ringColor: Color
        var isFriend = false
    }

    let entries: [Entry]
    let onPick: (String) -> Void

    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            GameSectionHeader(title: String(localized: "Spieler hier"), count: entries.count)
            ScrollView(showsIndicators: false) {
                VStack(spacing: 8) {
                    ForEach(entries) { entry in
                        Button {
                            dismiss()
                            onPick(entry.id)
                        } label: {
                            HStack(spacing: 12) {
                                CharacterBadge(character: entry.character, ringColor: entry.ringColor, size: 44)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(entry.name)
                                        .gameFont(.body, .black)
                                        .foregroundColor(.white)
                                        .lineLimit(1)
                                    Text(entry.rankName.uppercased())
                                        .gameFont(.caption, .bold)
                                        .tracking(1)
                                        .foregroundColor(entry.ringColor)
                                }
                                Spacer()
                                if entry.isFriend {
                                    Image(systemName: "person.2.fill")
                                        .gameFont(.small, .bold)
                                        .foregroundColor(.challengrGreen)
                                        .accessibilityLabel("Freund")
                                }
                                Image(systemName: "chevron.right")
                                    .gameFont(.small, .bold)
                                    .foregroundColor(GameStyle.secondaryText)
                            }
                            .gamePanel(padding: 10, cornerRadius: GameRadius.medium)
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
        .padding(20)
        .background(GameStyle.background.ignoresSafeArea())
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
        .environment(\.colorScheme, .dark)
    }
}
