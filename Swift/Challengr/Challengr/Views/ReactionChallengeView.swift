import SwiftUI

/// Reaktions-Test: 3 Runden – Bildschirm rot, dann grün: sofort tippen. Zu früh = Strafzeit.
/// Wer im Schnitt schneller ist, gewinnt. Beide bekommen dieselben Wartezeiten.
struct ReactionChallengeView: View {
    let battleId: Int64
    let socket: GameSocketService
    let onClose: () -> Void

    enum Phase: Equatable { case waiting, go, tooEarly, result(Double), done }

    @State private var round = 0
    @State private var phase: Phase = .waiting
    @State private var times: [Double] = []
    @State private var goAt: Date?
    @State private var task: Task<Void, Never>?
    @State private var sent = false

    private var delays: [Double] { ChallengeSeed.reactionDelays(battleId: battleId) }

    var body: some View {
        ChallengeLiveScreen(
            title: String(localized: "Reaktions-Test"),
            icon: "bolt.fill",
            headline: headline,
            hint: hint,
            showsFighter: phase == .done,
            signal: signal
        ) {
            VStack(spacing: GameScreen.isSmall ? 12 : 24) {
                ChallengeTimeRing(secondsLeft: nil, total: 0, color: phase == .done ? .challengrYellow : .white) { side in
                    center(side)
                }
                ReactionRounds(times: times, current: phase == .done ? nil : round, onSignal: signal != nil)
            }
        } footer: {
            ChallengeWaitingFooter(isDone: phase == .done, onClose: onClose)
        }
        // die ganze Fläche ist der Knopf, auch über den sicheren Bereich hinaus
        .contentShape(Rectangle().inset(by: -100))
        .onTapGesture { tap() }
        // Beim Spielen ein einziger Knopf, danach wieder einzelne Teile („Zurück zur Map“)
        .accessibilityElement(children: phase == .done ? .contain : .combine)
        .accessibilityAddTraits(phase == .done ? [] : .isButton)
        .onAppear { startRound() }
        .onDisappear { task?.cancel() }
    }

    /// Der ganze Bildschirm ist das Signal: Rot = warten, Grün = tippen
    private var signal: Color? {
        switch phase {
        case .waiting: return .challengrRed
        case .go: return .challengrGreen
        case .tooEarly: return .orange
        case .result, .done: return nil
        }
    }

    private var headline: String {
        switch phase {
        case .waiting: return String(localized: "WARTE …")
        case .go: return String(localized: "JETZT!")
        case .tooEarly: return String(localized: "ZU FRÜH!")
        case .result(let ms): return ms < 300 ? String(localized: "BLITZSCHNELL!") : String(localized: "GETIPPT!")
        case .done: return String(localized: "GESCHAFFT!")
        }
    }

    private var hint: String {
        switch phase {
        case .waiting: return String(localized: "Tippe erst, wenn es grün wird")
        case .go: return String(localized: "Tippen!")
        case .tooEarly: return String(localized: "Eine Sekunde Strafe")
        case .result:
            return round + 1 < delays.count ? String(localized: "Weiter geht's …") : String(localized: "Das war die letzte Runde")
        case .done: return String(localized: "Deine Zeit wird mit deinem Gegner verglichen …")
        }
    }

    @ViewBuilder
    private func center(_ side: CGFloat) -> some View {
        switch phase {
        case .waiting: symbol("hand.raised.fill", side)
        case .go: symbol("hand.tap.fill", side)
        case .tooEarly: symbol("xmark", side)
        case .result(let ms):
            ChallengeValue(label: String(localized: "RUNDE \(round + 1)"), value: "\(Int(ms))", unit: "ms", side: side)
        case .done:
            ChallengeValue(label: String(localized: "DEIN SCHNITT"), value: "\(Int(ReactionRules.average(times)))", unit: "ms", side: side)
        }
    }

    private func symbol(_ name: String, _ side: CGFloat) -> some View {
        Image(systemName: name)
            .font(.system(size: side * 0.36, weight: .black))
            .foregroundColor(.white)
            .accessibilityHidden(true)
    }

    private func startRound() {
        phase = .waiting
        goAt = nil
        let delay = delays[round]
        task = Task { @MainActor in
            try? await Task.sleep(for: .seconds(delay))
            guard !Task.isCancelled, phase == .waiting else { return }
            phase = .go
            goAt = Date()
            UIImpactFeedbackGenerator(style: .heavy).impactOccurred()
            // nicht getippt → Strafzeit
            try? await Task.sleep(for: .milliseconds(Int(ReactionRules.maxWaitMs)))
            guard !Task.isCancelled, phase == .go else { return }
            finishRound(ReactionRules.penaltyMs)
        }
    }

    private func tap() {
        switch phase {
        case .waiting:
            task?.cancel()
            phase = .tooEarly
            UINotificationFeedbackGenerator().notificationOccurred(.error)
            times.append(ReactionRules.penaltyMs)
            next(after: 1.2)
        case .go:
            task?.cancel()
            finishRound(Date().timeIntervalSince(goAt ?? Date()) * 1000)
        default:
            break
        }
    }

    private func finishRound(_ ms: Double) {
        if phase == .go {
            times.append(ms)
            phase = .result(ms)
            SoundManager.shared.play(.click)
        }
        next(after: 1.0)
    }

    private func next(after seconds: Double) {
        task = Task { @MainActor in
            try? await Task.sleep(for: .seconds(seconds))
            guard !Task.isCancelled else { return }
            round += 1
            if round < ReactionRules.rounds {
                startRound()
            } else {
                phase = .done
                // Erst den eigenen Schnitt zeigen: Ist der Gegner schon fertig, kommt sofort das Ergebnis.
                // Wer vorher schließt, bricht nur das Warten ab, gesendet wird trotzdem.
                try? await Task.sleep(for: .seconds(2.5))
                guard !sent else { return }
                sent = true
                socket.sendMetricResult(type: "reaction-result", battleId: battleId, field: "ms", value: ReactionRules.average(times))
            }
        }
    }
}

/// Die Runden als Felder: gespielte mit Zeit, die laufende umrandet.
struct ReactionRounds: View {
    let times: [Double]
    /// Laufende Runde ab 0; nil = vorbei
    let current: Int?
    /// Auf Rot, Grün oder Orange dunkle Felder, sonst helle
    let onSignal: Bool

    var body: some View {
        HStack(spacing: 8) {
            ForEach(0..<ReactionRules.rounds, id: \.self) { i in
                VStack(spacing: 0) {
                    Text("RUNDE \(i + 1)")
                        .gameFont(.caption, .black)
                        .foregroundColor(.white.opacity(0.9))
                    Text(verbatim: i < times.count ? "\(Int(times[i])) ms" : "–")
                        .gameFont(.headline, .black)
                        .monospacedDigit()
                        .foregroundColor(.white)
                }
                .lineLimit(1)
                .minimumScaleFactor(0.6)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 8)
                .padding(.horizontal, 8)
                .background(RoundedRectangle(cornerRadius: GameRadius.small)
                    .fill(onSignal ? Color.black.opacity(0.45) : .white.opacity(0.14)))
                .overlay(RoundedRectangle(cornerRadius: GameRadius.small)
                    .stroke(Color.white.opacity(i == current ? 0.9 : 0), lineWidth: 2))
            }
        }
        .frame(maxWidth: 340)
        .accessibilityElement(children: .combine)
    }
}
