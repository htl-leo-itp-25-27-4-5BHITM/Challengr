import SwiftUI

/// Herausfordern als eigene Karte (z. B. aus der Freundesliste). Auf der Karte steckt dieselbe
/// Auswahl (`ChallengeModePicker`) direkt im Spieler-Popup – kein zweites Fenster.
struct ChallengeDialogView: View {

    // MARK: - Input (Eingaben)
    let otherPlayerId: String
    let otherPlayerName: String
    var otherPlayerRankColor: Color = .gray
    var otherPlayerCharacter: GameCharacter = .opponent
    let ownPlayerId: String

    let allChallenges: [ChallengeDTO]      // ⬅️ alle vom MapView vorab geladen
    let socket: GameSocketService
    /// Nach dem Absenden (z.B. Freundes-Menü schließen, damit man die Karte sieht)
    var onSent: () -> Void = {}
    let onClose: () -> Void

    /// Eigene Kachel im Friendly: Quiz-Show (4 Fragen) statt einer gewählten Challenge.
    static let quizCategory = ChallengeModePicker.quizCategory

    var body: some View {
        VStack(spacing: 14) {
            MapAvatarPin(imageName: otherPlayerCharacter.avatarImageName, ringColor: otherPlayerRankColor, isOwnPlayer: false)

            Text(otherPlayerName.uppercased())
                .gameFont(.title, .black)
                .multilineTextAlignment(.center)
                .foregroundStyle(.white)

            // Dieses Fenster öffnet nur die Freundesliste
            ChallengeModePicker(otherPlayerId: otherPlayerId, ownPlayerId: ownPlayerId, isFriend: true,
                                allChallenges: allChallenges, socket: socket) {
                onClose()
                onSent()
            }

            GamePrimaryButton(title: String(localized: "ABBRECHEN"), color: .white.opacity(0.4), quiet: true, action: onClose)
        }
        .padding(18)
        .frame(maxWidth: 330)
        // Spielkarte im Marken-Look (dunkel wie Battle, Profil, Sticker)
        .gameOverlayCard()
    }
}

/// Spielart wählen und abschicken – ein Schritt: Liga-Kacheln schicken sofort ab,
/// Friendly klappt an derselben Stelle Kategorie und Challenge auf.
struct ChallengeModePicker: View {
    let otherPlayerId: String
    let ownPlayerId: String
    let isFriend: Bool
    let allChallenges: [ChallengeDTO]
    let socket: GameSocketService
    /// Meldet, ob die Friendly-Auswahl offen ist (das Karten-Popup blendet dann die Emotes aus, sonst wird es zu hoch)
    var onFriendlyOpen: (Bool) -> Void = { _ in }
    let onSent: () -> Void

    @State private var friendlyOpen = false
    @State private var selectedCategory: String = ChallengeModePicker.quizCategory
    @State private var selectedChallengeId: Int64? = nil
    /// Tageslimit gegen diesen Spieler (nil = noch nicht geladen oder unbekannt)
    @State private var ratedLimit: RatedLimit? = nil

    static let quizCategory = "Quiz-Show"
    /// Fitness (selbst gezählt) und die einzelne Wissensfrage gibt es im Friendly nicht mehr.
    /// Mutproben nur unter Freunden: bei Fremden lehnt der Server sie ab.
    static func categories(isFriend: Bool) -> [String] {
        isFriend ? [quizCategory, "iPhone", "Mutprobe", "Customer"] : [quizCategory, "iPhone", "Customer"]
    }
    private var quizPicked: Bool { selectedCategory == ChallengeModePicker.quizCategory }

    var body: some View {
        VStack(spacing: 10) {
            if friendlyOpen {
                friendlyHeader
                friendlyPicker
                GamePrimaryButton(title: String(localized: "SENDEN"), icon: "bolt.fill", action: sendFriendly)
                .disabled(!canSendFriendly)
            } else {
                // Eine Liga, zwei Spielarten (Pokal = um Trophäen), daneben Friendly
                Text("HERAUSFORDERN")
                    .gameFont(.caption, .black)
                    .tracking(1.4)
                    .foregroundStyle(.challengrYellow)
                    .frame(maxWidth: .infinity)

                HStack(spacing: 8) {
                    tile(.rankedKnowledge) { send(.rankedKnowledge) }
                    tile(.rankedRealLife) { send(.rankedRealLife) }
                    tile(.friendly) {
                        withAnimation(.easeInOut(duration: 0.2)) { friendlyOpen = true }
                    }
                }

                // Platz ist immer reserviert, damit die Kacheln beim Laden nicht unter dem Finger wegrutschen
                Text(ratedLimit?.pickerText ?? " ")
                    .gameFont(.small, .bold)
                    .foregroundStyle(ratedLimit?.reached == true ? Color.challengrYellow : .white.opacity(0.75))
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
                    .frame(maxWidth: .infinity)
                    .accessibilityHidden(ratedLimit == nil)
            }
        }
        .task(id: otherPlayerId) {
            ratedLimit = nil
            let loaded = await RatedLimitService().load(opponentId: otherPlayerId)
            if !Task.isCancelled { ratedLimit = loaded }
        }
        .onAppear { onFriendlyOpen(friendlyOpen) }
        .onChange(of: friendlyOpen) { _, open in onFriendlyOpen(open) }
        // Freundesliste neu geladen, während das Fenster offen ist
        .onChange(of: isFriend) { _, friend in
            guard !Self.categories(isFriend: friend).contains(selectedCategory) else { return }
            selectedCategory = Self.quizCategory
            selectedChallengeId = nil
        }
    }

    // MARK: - Kacheln

    private func tile(_ m: BattleMode, action: @escaping () -> Void) -> some View {
        Button {
            SoundManager.shared.play(.tap)
            action()
        } label: {
            VStack(spacing: 5) {
                Image(systemName: m.icon)
                    .gameFont(.title, .bold)
                    .frame(height: 24)
                Text(m.shortTitle.uppercased())
                    .gameFont(.caption, .black)
                    .tracking(0.4)
                    .multilineTextAlignment(.center)
                    .lineLimit(2)
                    .minimumScaleFactor(0.75)
                    .frame(maxWidth: .infinity)
            }
            .foregroundStyle(.white)
            .frame(maxWidth: .infinity, minHeight: 72)
            .padding(.horizontal, 4)
            .background(RoundedRectangle(cornerRadius: GameRadius.medium).fill(m.color))
            .overlay(alignment: .topTrailing) {
                if m.isRanked && ratedLimit?.reached != true {
                    Image(systemName: "trophy.fill")
                        .gameFont(.caption, .black)
                        .foregroundStyle(.challengrYellow)
                        .padding(6)
                }
            }
        }
        .buttonStyle(GameTileStyle())
        .accessibilityLabel("\(m.title): \(m.subtitle)")
    }

    private var friendlyHeader: some View {
        HStack {
            GameRoundButton.back {
                withAnimation(.easeInOut(duration: 0.2)) { friendlyOpen = false; selectedChallengeId = nil }
            }

            Spacer(minLength: 0)
            Label(BattleMode.friendly.title.uppercased(), systemImage: BattleMode.friendly.icon)
                .gameFont(.small, .black)
                .tracking(1)
                .foregroundStyle(.white)
                .padding(.horizontal, 14)
                .padding(.vertical, 7)
                .background(Capsule().fill(BattleMode.friendly.color))
            Spacer(minLength: 0)
            // gleich breit wie der Zurück-Knopf, damit der Titel genau in der Mitte steht
            Color.clear.frame(width: 44, height: 44)
        }
    }

    // MARK: - Friendly: Kategorie + Challenge wählen

    private var friendlyPicker: some View {
        VStack(spacing: 10) {
            // 2×2 statt seitlich scrollen: alle Kategorien sichtbar, nichts schneidet am Rand ab
            LazyVGrid(columns: [GridItem(.flexible(), spacing: 6), GridItem(.flexible(), spacing: 6)], spacing: 6) {
                ForEach(Self.categories(isFriend: isFriend), id: \.self) { category in
                    let selected = selectedCategory == category
                    Button {
                        selectedCategory = category
                        selectedChallengeId = nil
                    } label: {
                        Label(ServerText.localized(category), systemImage: icon(for: category))
                            .gameFont(.small, .black)
                            .foregroundStyle(selected ? Color.challengrDark : .white)
                            .lineLimit(1)
                            .minimumScaleFactor(0.8)
                            .frame(maxWidth: .infinity, minHeight: 44)
                            .background(RoundedRectangle(cornerRadius: GameRadius.small)
                                .fill(selected ? Color.challengrYellow : Color.white.opacity(0.08)))
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(selected ? .isSelected : [])
                }
            }

            let list = ChallengePicker.challenges(in: selectedCategory, from: allChallenges)
            if quizPicked {
                Text("4 Wissensfragen, je 15 Sekunden. Richtig gibt Punkte, schneller gibt Bonus. Es geht um nichts.")
                    .gameFont(.small, .semibold)
                    .multilineTextAlignment(.center)
                    .foregroundStyle(GameStyle.secondaryText)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.vertical, 6)
            } else if list.isEmpty {
                Text("In dieser Kategorie gibt es noch keine Challenges.")
                    .gameFont(.small, .semibold)
                    .foregroundStyle(GameStyle.secondaryText)
            } else {
                ScrollViewReader { proxy in
                ScrollView {
                    VStack(spacing: 6) {
                        ForEach(list) { challenge in
                            let selected = selectedChallengeId == Int64(challenge.id)
                            Button {
                                selectedChallengeId = Int64(challenge.id)
                            } label: {
                                HStack(alignment: .top, spacing: 8) {
                                    Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                                        .foregroundStyle(selected ? Color.challengrDark : .white.opacity(0.35))
                                    Text(ServerText.localized(challenge.text))
                                        .gameFont(.small, .semibold)
                                        .foregroundStyle(selected ? Color.challengrDark : .white)
                                        .multilineTextAlignment(.leading)
                                        .fixedSize(horizontal: false, vertical: true)
                                    Spacer(minLength: 0)
                                }
                                .padding(9)
                                .background(RoundedRectangle(cornerRadius: GameRadius.small)
                                    .fill(selected ? Color.challengrYellow : Color.white.opacity(0.06)))
                            }
                            .id(challenge.id)
                            .buttonStyle(.plain)
                            .accessibilityLabel(challenge.text)
                            .accessibilityAddTraits(selected ? .isSelected : [])
                        }
                    }
                }
                // Gewählte Challenge ganz ins Bild holen (auch nach „Zufällig“)
                .onChange(of: selectedChallengeId) { _, id in
                    guard let picked = list.first(where: { Int64($0.id) == id }) else { return }
                    withAnimation { proxy.scrollTo(picked.id, anchor: .center) }
                }
                }
                .frame(maxHeight: GameScreen.isSmall ? 120 : 180)

                Button {
                    if let random = ChallengePicker.random(in: selectedCategory, from: allChallenges) {
                        selectedChallengeId = Int64(random.id)
                    }
                } label: {
                    Label("Zufällig", systemImage: "dice.fill")
                }
                .buttonStyle(GameButtonStyle(color: .challengrYellow, size: .small, quiet: true))
            }
        }
    }

    // MARK: - Actions (Aktionen)

    private var canSendFriendly: Bool { quizPicked || selectedChallengeId != nil }

    private func sendFriendly() {
        guard canSendFriendly else { return }
        send(quizPicked ? .friendlyQuiz : .friendly, challengeId: quizPicked ? nil : selectedChallengeId)
    }

    private func send(_ mode: BattleMode, challengeId: Int64? = nil) {
        SoundManager.shared.play(.challengeSent)
        socket.sendCreateBattle(fromId: ownPlayerId, toId: otherPlayerId, mode: mode, challengeId: challengeId)
        onSent()
    }

    // MARK: - Helpers (Hilfsfunktionen)

    private func icon(for category: String) -> String {
        switch category {
        case "Fitness":  return "sportscourt"
        case "Mutprobe": return "flame"
        case "Wissen":   return "lightbulb"
        case ChallengeModePicker.quizCategory: return "brain.head.profile"
        case "iPhone":   return "iphone"
        case "Customer": return "person.2"
        default:         return "questionmark"
        }
    }
}
