import SwiftUI

enum ShakePhase {
    case ready
    case running
    case cooldown
    case finished
}

struct ShakeChallengeView: View {
    // MARK: - Input (Eingaben)
    let battleId: Int64
    let socket: GameSocketService
    let onClose: () -> Void

    // MARK: - State (State)
    @StateObject private var motion = MotionManager()

    @State private var phase: ShakePhase = .ready
    @State private var countdown: Int = 3
    @State private var phaseTimer: Timer?

    // MARK: - Derived values (Abgeleitete Werte)

    private var phaseTitle: String {
        switch phase {
        case .ready:
            return String(localized: "BEREIT MACHEN")
        case .running:
            return String(localized: "SCHÜTTLE!")
        case .cooldown:
            return String(localized: "ERGEBNIS WIRD BERECHNET")
        case .finished:
            return String(localized: "FERTIG")
        }
    }

    // MARK: - Body (UI-Aufbau)

    var body: some View {
        ZStack {
            Color.black.opacity(0.9).ignoresSafeArea()

            VStack(spacing: 24) {
                Text("SCHÜTTEL-CHALLENGE")
                    .gameFont(.headline, .black)
                    .foregroundColor(.white)

                Text(phaseTitle)
                    .gameFont(.title, .semibold)
                    .foregroundColor(.white.opacity(0.9))

                Text("\(countdown)")
                    .font(.system(size: 56, weight: .black, design: .rounded))
                    .foregroundColor(phase == .running && countdown <= 3 ? .red : .white)
                    .animation(.easeInOut, value: countdown)

                VStack(spacing: 10) {
                    Text("DEIN WERT")
                        .gameFont(.small, .semibold)
                        .foregroundColor(.white.opacity(0.7))

                    Text(motion.score.formatted(.number.precision(.fractionLength(1))))
                        .font(.system(size: 48, weight: .black, design: .rounded))
                        .foregroundColor(.challengrYellow)
                }
                .padding()
                .background(Color.white.opacity(0.05))
                .clipShape(RoundedRectangle(cornerRadius: GameRadius.small))

                Spacer()

                if phase == .ready {
                    Text("Schüttle dein iPhone so schnell du kannst – gleich geht's los!")
                        .gameFont(.body, .medium)
                        .foregroundColor(.white.opacity(0.8))
                        .multilineTextAlignment(.center)
                        .padding(.horizontal)
                } else if phase == .running {
                    Text("10 Sekunden – gib Vollgas!")
                        .gameFont(.body, .medium)
                        .foregroundColor(.white.opacity(0.8))
                } else if phase == .cooldown {
                    Text("Deine Shakes werden mit deinem Gegner verglichen …")
                        .gameFont(.body, .medium)
                        .foregroundColor(.white.opacity(0.8))
                        .multilineTextAlignment(.center)
                        .padding(.horizontal)
                } else if phase == .finished {
                    GamePrimaryButton(title: String(localized: "Zurück zur Map"), fullWidth: false, action: onClose)
                }

                Spacer()
            }
            .padding()
        }
        .onAppear { startChallenge() }
        .onDisappear {
            motion.stopMeasuring()
            phaseTimer?.invalidate()
        }
    }

    // MARK: - Challenge flow (Ablauf)

    private func startChallenge() {
        phase = .ready
        countdown = 3
    motion.score = 0

        startPhaseTimer(duration: 3) {
            phase = .running
            countdown = 10
            motion.startMeasuring()

            startPhaseTimer(duration: 10) {
                motion.stopMeasuring()
                phase = .cooldown
                countdown = 0

                socket.sendShakeResult(battleId: battleId, shakes: Int(motion.score))
            }
        }
    }

    private func startPhaseTimer(duration: Int, completion: @escaping () -> Void) {
        phaseTimer?.invalidate()
        var remaining = duration
        countdown = remaining

        phaseTimer = Timer.scheduledTimer(withTimeInterval: 1.0, repeats: true) { _ in
            remaining -= 1
            DispatchQueue.main.async {
                countdown = remaining
                if (1...3).contains(remaining) {
                    SoundManager.shared.play(.countdownTick)
                }
                if remaining <= 0 {
                    SoundManager.shared.play(.countdownGo)
                    phaseTimer?.invalidate()
                    completion()
                }
            }
        }
    }

    // MARK: - Motion handling (Bewegung)
}

#Preview {
    ShakeChallengeView(battleId: 1, socket: GameSocketService(playerId: "1"), onClose: {})
}
