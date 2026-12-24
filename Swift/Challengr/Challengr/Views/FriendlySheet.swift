import SwiftUI

/// Friendly-Auswahl als eigenes Blatt: Kategorie und Challenge wählen, Senden steht fest unten.
/// Geöffnet von `ChallengeModePicker` (Karten-Popup und Freundesliste).
struct FriendlySheet: View {
    let opponentName: String
    let isFriend: Bool
    let allChallenges: [ChallengeDTO]
    /// `challengeId` nur bei `.friendly`, die Quiz-Show stellt der Server zusammen
    let onSend: (_ mode: BattleMode, _ challengeId: Int64?) -> Void

    @Environment(\.dismiss) private var dismiss
    @Environment(\.dynamicTypeSize) private var typeSize
    @State private var selectedCategory = ChallengeModePicker.quizCategory
    @State private var selectedChallengeId: Int64?

    private var quizPicked: Bool { selectedCategory == ChallengeModePicker.quizCategory }
    private var challenges: [ChallengeDTO] { ChallengePicker.challenges(in: selectedCategory, from: allChallenges) }
    private var canSend: Bool { quizPicked || selectedChallengeId != nil }
    /// In drei Viertel der Höhe bliebe für die Liste zu wenig Platz
    private var needsFullHeight: Bool { GameScreen.isSmall || typeSize > .xLarge }

    var body: some View {
        VStack(spacing: 0) {
            GameHeader("FRIENDLY", subtitle: String(localized: "Gegen \(opponentName) · Es geht um nichts"),
                       onClose: { dismiss() })
            categoryGrid
                .padding(.horizontal, 16)
                .padding(.bottom, 10)
            ScrollViewReader { proxy in
                ScrollView {
                    content
                        .padding(.horizontal, 16)
                        .padding(.vertical, 4)
                }
                .clipped()
                // Gewählte Challenge ganz ins Bild holen (auch nach „Zufällig“)
                .onChange(of: selectedChallengeId) { _, id in
                    guard let id else { return }
                    withAnimation { proxy.scrollTo(id, anchor: .center) }
                }
            }
            .safeAreaInset(edge: .bottom, spacing: 0) { actionBar }
        }
        .background(GameStyle.background.ignoresSafeArea())
        .presentationDetents(needsFullHeight ? [.large] : [.fraction(0.75), .large])
        .presentationDragIndicator(.visible)
        .environment(\.colorScheme, .dark)
        // Freundesliste neu geladen, während das Blatt offen ist
        .onChange(of: isFriend) { _, friend in
            guard !ChallengeModePicker.categories(isFriend: friend).contains(selectedCategory) else { return }
            select(ChallengeModePicker.quizCategory)
        }
    }

    // MARK: - Kategorien

    /// Alle Kategorien sichtbar statt seitlich scrollen: vier als 2×2, drei (Fremde) in einer Reihe mit Symbol oben
    private var categoryGrid: some View {
        let categories = ChallengeModePicker.categories(isFriend: isFriend)
        let oneRow = categories.count == 3
        let label = oneRow ? AnyLayout(VStackLayout(spacing: 4)) : AnyLayout(HStackLayout(spacing: 8))
        return LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 8), count: oneRow ? 3 : 2), spacing: 8) {
            ForEach(categories, id: \.self) { category in
                let selected = selectedCategory == category
                Button {
                    SoundManager.shared.play(.tap)
                    select(category)
                } label: {
                    label {
                        Image(systemName: icon(for: category))
                            .frame(height: oneRow ? 22 : nil)
                            .accessibilityHidden(true)
                        Text(ServerText.localized(category))
                    }
                        .gameFont(.body, .black)
                        .foregroundStyle(selected ? Color.challengrDark : .white)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                        // Drei nebeneinander: gleich große Schrift in allen Kacheln
                        .dynamicTypeSize(...(oneRow ? DynamicTypeSize.xLarge : .accessibility5))
                        .padding(.horizontal, 8)
                        .padding(.vertical, oneRow ? 8 : 0)
                        .frame(maxWidth: .infinity, minHeight: 48)
                        .background(RoundedRectangle(cornerRadius: GameRadius.small, style: .continuous)
                            .fill(selected ? Color.challengrYellow : GameStyle.panelFill))
                }
                .buttonStyle(GameTileStyle())
                .accessibilityAddTraits(selected ? .isSelected : [])
            }
        }
    }

    private func select(_ category: String) {
        selectedCategory = category
        selectedChallengeId = nil
    }

    private func icon(for category: String) -> String {
        switch category {
        case ChallengeModePicker.quizCategory: return "brain.head.profile"
        case "Mutprobe": return "flame"
        case "iPhone":   return "iphone"
        case "Customer": return "person.2"
        default:         return "questionmark"
        }
    }

    // MARK: - Inhalt

    @ViewBuilder
    private var content: some View {
        if quizPicked {
            info(icon: "brain.head.profile",
                 "4 Wissensfragen, je 15 Sekunden. Richtig gibt Punkte, schneller gibt Bonus.")
        } else if challenges.isEmpty {
            info(icon: "tray", "In dieser Kategorie gibt es noch keine Challenges.")
        } else {
            VStack(spacing: 8) {
                ForEach(challenges) { row($0).id($0.id) }
            }
        }
    }

    private func info(icon: String, _ text: LocalizedStringKey) -> some View {
        VStack(spacing: 12) {
            Image(systemName: icon)
                .font(.game(.display, .bold))
                .foregroundStyle(.challengrYellow)
                .accessibilityHidden(true)
            Text(text)
                .gameFont(.body, .semibold)
                .multilineTextAlignment(.center)
                .foregroundStyle(.white)
                .fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity)
        .gamePanel(padding: 20, cornerRadius: GameRadius.medium)
    }

    private func row(_ challenge: ChallengeDTO) -> some View {
        let selected = selectedChallengeId == challenge.id
        let text = ServerText.localized(challenge.text)
        return Button {
            SoundManager.shared.play(.tap)
            selectedChallengeId = challenge.id
        } label: {
            HStack(spacing: 12) {
                Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                    .gameFont(.headline, .bold)
                    .foregroundStyle(selected ? Color.challengrDark : .white.opacity(0.5))
                Text(text)
                    .gameFont(.body, .semibold)
                    .foregroundStyle(selected ? Color.challengrDark : .white)
                    .multilineTextAlignment(.leading)
                    .fixedSize(horizontal: false, vertical: true)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .frame(maxWidth: .infinity, minHeight: 52, alignment: .leading)
            .background(RoundedRectangle(cornerRadius: GameRadius.medium, style: .continuous)
                .fill(selected ? Color.challengrYellow : GameStyle.panelFill))
        }
        .buttonStyle(GameTileStyle())
        .accessibilityLabel(text)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }

    // MARK: - Knöpfe

    private var actionBar: some View {
        HStack(spacing: 10) {
            if !quizPicked && !challenges.isEmpty {
                GamePrimaryButton(title: String(localized: "Zufällig"), icon: "dice.fill", quiet: true, fullWidth: false) {
                    selectedChallengeId = ChallengePicker.random(in: selectedCategory, from: allChallenges)?.id
                }
            }
            GamePrimaryButton(title: String(localized: "SENDEN"), icon: "bolt.fill") {
                onSend(quizPicked ? .friendlyQuiz : .friendly, quizPicked ? nil : selectedChallengeId)
            }
            .disabled(!canSend)
        }
        .padding(.horizontal, 16)
        .padding(.top, 10)
        .padding(.bottom, 8)
        .background(Color.black.ignoresSafeArea())
        .overlay(alignment: .top) { Rectangle().fill(GameStyle.panelStroke).frame(height: 1) }
    }
}
