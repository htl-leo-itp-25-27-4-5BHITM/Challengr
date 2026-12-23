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
                .font(.system(size: 20, weight: .black, design: .rounded))
                .multilineTextAlignment(.center)
                .foregroundStyle(.white)

            // Dieses Fenster öffnet nur die Freundesliste
            ChallengeModePicker(otherPlayerId: otherPlayerId, ownPlayerId: ownPlayerId, isFriend: true,
                                allChallenges: allChallenges, socket: socket) {
                onClose()
                onSent()
            }

            Button(action: onClose) {
                Text("ABBRECHEN")
                    .font(.system(size: 12, weight: .black))
                    .tracking(1)
                    .foregroundStyle(.white.opacity(0.85))
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
                    .background(RoundedRectangle(cornerRadius: 14).stroke(Color.white.opacity(0.25), lineWidth: 1.5))
            }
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
                Button(action: sendFriendly) {
                    Text("SENDEN")
                        .font(.system(size: 14, weight: .black))
                        .tracking(1)
                        .foregroundStyle(Color.challengrDark)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(RoundedRectangle(cornerRadius: 14).fill(.challengrYellow))
                }
                .disabled(!canSendFriendly)
                .opacity(canSendFriendly ? 1 : 0.4)
            } else {
                // Eine Liga, zwei Spielarten (Pokal = um Trophäen), daneben Friendly
                Text("HERAUSFORDERN")
                    .font(.system(size: 11, weight: .black, design: .rounded))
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
                    .font(.system(size: 12, weight: .bold, design: .rounded))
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
                    .font(.system(size: 20, weight: .bold))
                    .frame(height: 24)
                Text(m.shortTitle.uppercased())
                    .font(.system(size: 11, weight: .black, design: .rounded))
                    .tracking(0.4)
                    .multilineTextAlignment(.center)
                    .lineLimit(2)
                    .minimumScaleFactor(0.75)
                    .frame(maxWidth: .infinity)
            }
            .foregroundStyle(.white)
            .frame(maxWidth: .infinity, minHeight: 72)
            .padding(.horizontal, 4)
            .background(RoundedRectangle(cornerRadius: 14).fill(m.color))
            .overlay(alignment: .topTrailing) {
                if m.isRanked && ratedLimit?.reached != true {
                    Image(systemName: "trophy.fill")
                        .font(.system(size: 9, weight: .black))
                        .foregroundStyle(.challengrYellow)
                        .padding(6)
                }
            }
        }
        .buttonStyle(.plain)
        .accessibilityLabel("\(m.title): \(m.subtitle)")
    }

    private var friendlyHeader: some View {
        HStack {
            Button {
                withAnimation(.easeInOut(duration: 0.2)) { friendlyOpen = false; selectedChallengeId = nil }
            } label: {
                Image(systemName: "chevron.left")
                    .font(.system(size: 13, weight: .black))
                    .foregroundStyle(.white)
                    .frame(width: 30, height: 30)
                    .background(Circle().fill(Color.white.opacity(0.12)))
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Zurück")

            Spacer(minLength: 0)
            Label(BattleMode.friendly.title.uppercased(), systemImage: BattleMode.friendly.icon)
                .font(.system(size: 13, weight: .black, design: .rounded))
                .tracking(1)
                .foregroundStyle(.white)
                .padding(.horizontal, 14)
                .padding(.vertical, 7)
                .background(Capsule().fill(BattleMode.friendly.color))
            Spacer(minLength: 0)
            // gleich breit wie der Zurück-Knopf, damit der Titel genau in der Mitte steht
            Color.clear.frame(width: 30, height: 30)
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
                            .font(.system(size: 12, weight: .black, design: .rounded))
                            .foregroundStyle(.white)
                            .lineLimit(1)
                            .minimumScaleFactor(0.8)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 7)
                            .background(Capsule().fill(selected ? color(for: category) : Color.white.opacity(0.08)))
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(selected ? .isSelected : [])
                }
            }

            let list = ChallengePicker.challenges(in: selectedCategory, from: allChallenges)
            if quizPicked {
                Text("4 Wissensfragen, je 15 Sekunden. Richtig gibt Punkte, schneller gibt Bonus. Es geht um nichts.")
                    .font(.system(size: 13, weight: .semibold, design: .rounded))
                    .multilineTextAlignment(.center)
                    .foregroundStyle(GameStyle.secondaryText)
                    .padding(.vertical, 6)
            } else if list.isEmpty {
                Text("In dieser Kategorie gibt es noch keine Challenges.")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(GameStyle.secondaryText)
            } else {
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
                                        .font(.system(size: 13, weight: .semibold, design: .rounded))
                                        .foregroundStyle(selected ? Color.challengrDark : .white)
                                        .multilineTextAlignment(.leading)
                                        .fixedSize(horizontal: false, vertical: true)
                                    Spacer(minLength: 0)
                                }
                                .padding(9)
                                .background(RoundedRectangle(cornerRadius: 12)
                                    .fill(selected ? Color.challengrYellow : Color.white.opacity(0.06)))
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel(challenge.text)
                            .accessibilityAddTraits(selected ? .isSelected : [])
                        }
                    }
                }
                .frame(maxHeight: 180)

                Button {
                    if let random = ChallengePicker.random(in: selectedCategory, from: allChallenges) {
                        selectedChallengeId = Int64(random.id)
                    }
                } label: {
                    Label("Zufällig", systemImage: "dice.fill")
                        .font(.system(size: 12, weight: .black, design: .rounded))
                        .foregroundStyle(.challengrYellow)
                }
                .buttonStyle(.plain)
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

    private func color(for category: String) -> Color {
        switch category {
        case "Fitness":  return .challengrYellow
        case "Mutprobe": return .chalengrRed
        case "Wissen", ChallengeModePicker.quizCategory: return .purple
        case "iPhone":   return Color(white: 0.35)
        case "Customer": return .gray
        default:         return .challengrYellow
        }
    }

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
