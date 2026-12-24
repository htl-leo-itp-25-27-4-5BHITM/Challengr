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
            ChallengeModePicker(otherPlayerId: otherPlayerId, otherPlayerName: otherPlayerName, ownPlayerId: ownPlayerId, isFriend: true,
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
/// Friendly öffnet die Auswahl als eigenes Blatt (`FriendlySheet`).
struct ChallengeModePicker: View {
    let otherPlayerId: String
    let otherPlayerName: String
    let ownPlayerId: String
    let isFriend: Bool
    let allChallenges: [ChallengeDTO]
    let socket: GameSocketService
    /// Eine Anfrage kommt an oder ein Battle startet: Friendly-Blatt zu, sonst liegt es darüber
    var interrupted = false
    let onSent: () -> Void

    @State private var friendlyOpen = false
    /// Abgeschickt: erst das Blatt schließen, dann `onSent` (räumt das Popup darunter weg)
    @State private var friendlySent = false
    /// Tageslimit gegen diesen Spieler (nil = noch nicht geladen oder unbekannt)
    @State private var ratedLimit: RatedLimit? = nil

    static let quizCategory = "Quiz-Show"
    /// Fitness (selbst gezählt) und die einzelne Wissensfrage gibt es im Friendly nicht mehr.
    /// Mutproben nur unter Freunden: bei Fremden lehnt der Server sie ab.
    static func categories(isFriend: Bool) -> [String] {
        isFriend ? [quizCategory, "iPhone", "Mutprobe", "Customer"] : [quizCategory, "iPhone", "Customer"]
    }

    var body: some View {
        VStack(spacing: 10) {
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
                    friendlyOpen = true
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
        .task(id: otherPlayerId) {
            ratedLimit = nil
            let loaded = await RatedLimitService().load(opponentId: otherPlayerId)
            if !Task.isCancelled { ratedLimit = loaded }
        }
        .onChange(of: interrupted) { _, now in if now { friendlyOpen = false } }
        .sheet(isPresented: $friendlyOpen, onDismiss: { if friendlySent { onSent() } }) {
            FriendlySheet(opponentName: otherPlayerName, isFriend: isFriend, allChallenges: allChallenges,
                          onSend: sendFriendly)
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
                    // „QUIZ-SHOW“ sonst am Bindestrich getrennt; nur „Real-Life-Challenge“ braucht zwei Zeilen
                    .lineLimit(m == .rankedRealLife ? 2 : 1)
                    .minimumScaleFactor(0.75)
                    .frame(maxWidth: .infinity)
            }
            // Drei Kacheln nebeneinander: mehr Wachstum hat keinen Platz
            .dynamicTypeSize(...DynamicTypeSize.xLarge)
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

    // MARK: - Actions (Aktionen)

    private func sendFriendly(_ mode: BattleMode, challengeId: Int64?) {
        // Doppeltipp, während das Blatt zugeht: nur eine Anfrage
        guard !friendlySent else { return }
        friendlySent = true
        sendRequest(mode, challengeId: challengeId)
        friendlyOpen = false
    }

    private func send(_ mode: BattleMode) {
        sendRequest(mode)
        onSent()
    }

    private func sendRequest(_ mode: BattleMode, challengeId: Int64? = nil) {
        SoundManager.shared.play(.challengeSent)
        socket.sendCreateBattle(fromId: ownPlayerId, toId: otherPlayerId, mode: mode, challengeId: challengeId)
    }
}
