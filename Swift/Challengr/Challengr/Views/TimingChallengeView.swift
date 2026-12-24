import SwiftUI

/// Zeitgefühl: Start tippen, nach genau X Sekunden Stopp tippen – ohne Uhr. Wer näher dran ist, gewinnt.
struct TimingChallengeView: View {
    let battleId: Int64
    let socket: GameSocketService
    let onClose: () -> Void

    enum Phase { case ready, running, result }

    @State private var phase: Phase = .ready
    @State private var startedAt: Date?
    @State private var elapsed: Double = 0
    @State private var sent = false
    @State private var autoStop: Task<Void, Never>?

    private var target: Int { ChallengeSeed.timingTarget(battleId: battleId) }

    /// Abstand zur Zielzeit in Sekunden
    private var off: Double { abs(elapsed - Double(target)) }

    var body: some View {
        ChallengeLiveScreen(
            title: String(localized: "Zeitgefühl"),
            icon: "stopwatch.fill",
            headline: phase == .result ? String(localized: "\(seconds(off)) s daneben")
                                       : String(localized: "Stoppe bei \(seconds(Double(target))) s"),
            hint: hint
        ) {
            // Nie die laufende Zeit zeigen, auch nicht als Ring oder Puls: Darum geht es ja
            ChallengeTimeRing(secondsLeft: nil, total: 0, color: ringColor) { side in
                switch phase {
                case .ready: roundButton(String(localized: "START"), color: .challengrYellow, side: side) { start() }
                case .running: roundButton(String(localized: "STOPP"), color: .challengrRed, side: side) { stop() }
                case .result:
                    ChallengeValue(label: String(localized: "DEINE ZEIT"), value: seconds(elapsed),
                                   unit: String(localized: "Ziel: \(seconds(Double(target))) s"), side: side)
                }
            }
        } footer: {
            ChallengeWaitingFooter(isDone: phase == .result, onClose: onClose)
        }
        .onDisappear { autoStop?.cancel() }
    }

    private var hint: String {
        switch phase {
        case .ready: return String(localized: "Nach dem Start siehst du keine Uhr.")
        case .running: return String(localized: "Zähl im Kopf mit …")
        case .result: return String(localized: "Deine Zeit wird mit deinem Gegner verglichen …")
        }
    }

    private var ringColor: Color {
        switch phase {
        case .ready, .running: return .white.opacity(0.3)
        case .result: return off < 0.3 ? .challengrGreen : .challengrYellow
        }
    }

    private func seconds(_ value: Double) -> String {
        value.formatted(.number.precision(.fractionLength(2)))
    }

    private func roundButton(_ title: String, color: Color, side: CGFloat, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: side * 0.17, weight: .black, design: .rounded))
                .lineLimit(1)
                .minimumScaleFactor(0.6)
                .padding(.horizontal, side * 0.08)
        }
        .buttonStyle(RoundButtonStyle(color: color, diameter: side * 0.78))
    }

    /// Rund, aber mit dunkler Unterkante wie alle Knöpfe
    private struct RoundButtonStyle: ButtonStyle {
        let color: Color
        let diameter: CGFloat

        func makeBody(configuration: Configuration) -> some View {
            let depth: CGFloat = 8
            configuration.label
                .foregroundColor(GameButtonStyle.textColor(on: color))
                .frame(width: diameter, height: diameter)
                .background(Circle().fill(color))
                .offset(y: configuration.isPressed ? depth : 0)
                .background(Circle().fill(color).overlay(Circle().fill(.black.opacity(0.38))).offset(y: depth))
                .contentShape(Circle())
                .animation(.easeOut(duration: 0.08), value: configuration.isPressed)
        }
    }

    private func start() {
        SoundManager.shared.play(.click)
        startedAt = Date()
        phase = .running
        // wer gar nicht stoppt: nach der dreifachen Zielzeit automatisch
        autoStop = Task { @MainActor in
            try? await Task.sleep(for: .seconds(Double(target) * 3))
            guard !Task.isCancelled, phase == .running else { return }
            stop()
        }
    }

    private func stop() {
        guard phase == .running, let startedAt else { return }
        autoStop?.cancel()
        elapsed = Date().timeIntervalSince(startedAt)
        phase = .result
        SoundManager.shared.play(.countdownGo)
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        let deviationMs = abs(elapsed - Double(target)) * 1000
        // Erst die eigene Zeit zeigen: Ist der Gegner schon fertig, kommt sofort das Ergebnis
        Task { @MainActor in
            try? await Task.sleep(for: .seconds(3))
            guard !sent else { return }
            sent = true
            socket.sendMetricResult(type: "timing-result", battleId: battleId, field: "ms", value: deviationMs)
        }
    }
}
