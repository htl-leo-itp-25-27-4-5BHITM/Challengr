import SwiftUI

/// Menü → Üben: Quiz-Show oder Real-Life gegen den Trainings-Dummy – auch wenn niemand in der Nähe ist.
struct PracticeDialogView: View {

    // MARK: - Input (Eingaben)
    let ownPlayerId: String
    let socket: GameSocketService
    let onClose: () -> Void

    var body: some View {
        ZStack {
            Color.black.opacity(0.35)
                .ignoresSafeArea()
                .onTapGesture { onClose() }

            VStack(spacing: 14) {
                Text("ÜBEN")
                    .gameFont(.small, .black)
                    .tracking(1.4)
                    .foregroundStyle(.challengrYellow)

                MapAvatarPin(imageName: PracticeBot.character.avatarImageName, ringColor: .gray, isOwnPlayer: false)

                Text(PracticeBot.name.uppercased())
                    .gameFont(.title, .black)
                    .foregroundStyle(.white)

                Text("Niemand in der Nähe? Spiel gegen den Dummy. Es geht um nichts – keine Trophäen, keine Sticker.")
                    .gameFont(.small, .semibold)
                    .multilineTextAlignment(.center)
                    .foregroundStyle(GameStyle.secondaryText)

                VStack(spacing: 10) {
                    practiceButton(.rankedKnowledge)
                    practiceButton(.rankedRealLife)
                }

                GamePrimaryButton(title: String(localized: "ABBRECHEN"), color: .white.opacity(0.4), quiet: true, action: onClose)
            }
            .padding(18)
            .frame(maxWidth: 330)
            .gameOverlayCard()
        }
    }

    /// Kürzer als `BattleMode.subtitle`: Der Name steht schon darüber, so bleibt es auch mit großer Schrift eine Zeile
    private func subtitle(_ mode: BattleMode) -> String {
        mode.isQuiz ? String(localized: "4 Fragen · Tempo zählt") : String(localized: "Zufällige Handy-Challenge")
    }

    private func practiceButton(_ mode: BattleMode) -> some View {
        Button {
            SoundManager.shared.play(.challengeSent)
            socket.sendCreateBattle(fromId: ownPlayerId, toId: PracticeBot.id, mode: mode)
            onClose()
        } label: {
            HStack(spacing: 12) {
                Image(systemName: mode.icon)
                    .gameFont(.title, .bold)
                    .frame(width: 30)
                VStack(alignment: .leading, spacing: 2) {
                    Text(mode.shortTitle.uppercased())
                        .gameFont(.body, .black)
                        .tracking(1)
                        .lineLimit(1)
                        .minimumScaleFactor(0.6)
                    Text(subtitle(mode))
                        .gameFont(.caption, .semibold)
                        .opacity(0.85)
                        .multilineTextAlignment(.leading)
                }
                Spacer(minLength: 0)
            }
            .foregroundStyle(.white)
            .padding(.vertical, 11)
            .padding(.horizontal, 14)
            .background(RoundedRectangle(cornerRadius: GameRadius.medium).fill(mode.color))
        }
        .buttonStyle(GameTileStyle())
        .accessibilityLabel("Üben: \(mode.shortTitle)")
    }
}
