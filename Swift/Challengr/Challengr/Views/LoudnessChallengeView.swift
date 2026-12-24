//
//  LoudnessChallengeView.swift
//  Challengr
//
//  Created by Julian Richter on 23.03.26.
//

import SwiftUI
import Combine

/// Schrei-Challenge: 10 Sekunden, der lauteste Pegel zählt.
/// Die Gehör-Warnung steht in der Erklärung und im Countdown davor (`ChallengeIntro.warning`).
struct LoudnessChallengeView: View {
    let battleId: Int64
    let playerId: String
    let socket: GameSocketService
    let onClose: () -> Void

    static let seconds = 10

    @StateObject private var meter = SoundMeter()
    @StateObject private var timer = ChallengeTimer()
    @State private var isDone = false
    /// Verlauf der Messung, 0 … 1
    @State private var levels: [Double] = []
    /// Bestwert vor dieser Runde
    @State private var record: Float?

    private let playerService = PlayerLocationService()

    private var isNewRecord: Bool {
        guard let record else { return false }
        return isDone && meter.maxLevel > record
    }

    var body: some View {
        ChallengeLiveScreen(
            title: String(localized: "Schrei-Challenge"),
            icon: "speaker.wave.3.fill",
            headline: isDone ? String(localized: "GESCHAFFT!") : String(localized: "SCHREI!"),
            hint: isDone ? String(localized: "Deine Lautstärke wird mit deinem Gegner verglichen …")
                         : String(localized: "Tut etwas weh? Dann hör sofort auf."),
            energy: isDone ? 0 : ChallengeLive.energy(decibel: meter.level),
            fighterShare: 0.17
        ) {
            VStack(spacing: GameScreen.isSmall ? 8 : 14) {
                ChallengeTimeRing(secondsLeft: isDone ? nil : timer.left, total: Self.seconds) { side in
                    ChallengeValue(label: String(localized: "LAUTESTER WERT"), value: points(meter.maxLevel),
                                   unit: String(localized: "von 100"), side: side)
                }
                LoudnessWave(levels: isDone ? ChallengeLive.bars(levels, count: LoudnessWave.count)
                                            : Array(levels.suffix(LoudnessWave.count)))
                    .frame(height: GameScreen.isSmall ? 36 : 56)
                if let record {
                    Label(isNewRecord ? String(localized: "NEUER REKORD!") : String(localized: "Dein Rekord: \(points(record)) von 100"),
                          systemImage: "trophy.fill")
                        .gameFont(.small, .bold)
                        .foregroundColor(isNewRecord ? .challengrYellow : GameStyle.secondaryText)
                }
            }
        } footer: {
            ChallengeWaitingFooter(isDone: isDone, onClose: onClose)
        }
        .onAppear { start() }
        .task { await loadRecord() }
        .onReceive(meter.$level.dropFirst()) { level in
            guard !isDone, meter.isRunning else { return }
            levels.append(ChallengeLive.energy(decibel: level))
        }
        .onDisappear {
            meter.stop()
            timer.stop()
        }
    }

    private func points(_ decibel: Float) -> String {
        "\(Int(ChallengeLive.loudnessPoints(decibel: Double(decibel)).rounded()))"
    }

    private func start() {
        guard !isDone else { return }
        meter.start()
        // Ohne Ticken, sonst misst das Mikrofon den eigenen Lautsprecher
        timer.start(Self.seconds, silent: true) {
            meter.stop()
            withAnimation { isDone = true }
            let loudest = Double(meter.maxLevel)
            socket.sendLoudnessResult(battleId: battleId, loudness: loudest)
            Task {
                do {
                    _ = try await playerService.updatePlayerBestLoudness(id: playerId, best: loudest)
                } catch {
                    print("Failed to update best loudness:", error)
                }
            }
        }
    }

    private func loadRecord() async {
        do {
            let best = try await playerService.loadPlayerBestLoudness(id: playerId).map { Float($0) }
            // Kommt die Antwort erst nach der Messung, könnte sie schon der neue Wert sein
            if !isDone { record = best }
        } catch {
            print("Failed to load best loudness:", error)
        }
    }
}

/// Verlauf der Lautstärke als Balken, die von der Mitte nach oben und unten wachsen.
struct LoudnessWave: View {
    static let count = 40
    let levels: [Double]

    var body: some View {
        Canvas { context, size in
            let step = size.width / CGFloat(Self.count)
            for i in 0..<Self.count {
                let level = i < levels.count ? levels[i] : 0
                let height = max(4, size.height * level)
                let bar = CGRect(x: CGFloat(i) * step + step * 0.2, y: (size.height - height) / 2, width: step * 0.6, height: height)
                context.fill(Path(roundedRect: bar, cornerRadius: step * 0.3),
                             with: .color(i < levels.count ? .challengrYellow : .white.opacity(0.2)))
            }
        }
        .accessibilityHidden(true)
    }
}

#Preview {
    LoudnessChallengeView(battleId: 1, playerId: "1", socket: GameSocketService(playerId: "1"), onClose: {})
}
