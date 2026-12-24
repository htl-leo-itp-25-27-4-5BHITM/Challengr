import SwiftUI

/// Schütteln: 10 Sekunden so stark wie möglich. Die Vorbereitung läuft schon im Countdown von `ChallengeIntroGate`.
struct ShakeChallengeView: View {
    let battleId: Int64
    let socket: GameSocketService
    let onClose: () -> Void

    static let seconds = 10

    @StateObject private var motion = MotionManager()
    @StateObject private var timer = ChallengeTimer()
    @State private var isDone = false

    var body: some View {
        ChallengeLiveScreen(
            title: String(localized: "Schütteln"),
            icon: "iphone.radiowaves.left.and.right",
            headline: isDone ? String(localized: "GESCHAFFT!") : String(localized: "SCHÜTTLE!"),
            hint: isDone ? String(localized: "Deine Punkte werden mit deinem Gegner verglichen …")
                         : String(localized: "10 Sekunden – gib Vollgas!"),
            energy: motion.intensity
        ) {
            ChallengeTimeRing(secondsLeft: isDone ? nil : timer.left, total: Self.seconds) { side in
                ChallengeValue(label: String(localized: "DEIN WERT"), value: "\(Int(motion.score))",
                               unit: String(localized: "Schüttel-Punkte"), side: side)
            }
        } footer: {
            ChallengeWaitingFooter(isDone: isDone, onClose: onClose)
        }
        .onAppear { start() }
        .onDisappear {
            motion.stopMeasuring()
            timer.stop()
        }
    }

    private func start() {
        guard !isDone else { return }
        motion.startMeasuring()
        timer.start(Self.seconds) {
            motion.stopMeasuring()
            withAnimation { isDone = true }
            socket.sendShakeResult(battleId: battleId, shakes: Int(motion.score))
        }
    }
}

#Preview {
    ShakeChallengeView(battleId: 1, socket: GameSocketService(playerId: "1"), onClose: {})
}
