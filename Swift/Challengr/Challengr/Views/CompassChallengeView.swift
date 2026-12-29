//
//  CompassChallengeView.swift
//  Challengr
//
//  Small compass accuracy challenge adapted from external project.
//

import SwiftUI
import CoreLocation
import Combine

struct CompassChallengeView: View {

    // Inputs
    let battleId: Int64
    let playerId: String
    let socket: GameSocketService
    let onClose: () -> Void

    /// 10 s mit Anzeige ausrichten, 10 s blind zum Zielwinkel drehen, dann 3 s Auflösung
    enum Phase { case orient, turn, reveal }
    static let seconds = 10

    @StateObject private var compass = CompassManager()
    @StateObject private var timer = ChallengeTimer()
    @State private var phase: Phase = .orient
    @State private var frozenHeading: Double = 0
    @State private var revealTask: Task<Void, Never>?

    /// Zielwinkel aus der Battle-Nummer, beide Spieler bekommen denselben
    private var target: Int { ChallengeSeed.compassTarget(battleId: battleId) }

    private var headline: String {
        switch phase {
        case .orient: return String(localized: "ORIENTIER DICH")
        case .turn: return String(localized: "DREH DICH!")
        case .reveal: return String(localized: "ERGEBNIS")
        }
    }

    private var hint: String {
        switch phase {
        case .orient: return String(localized: "Merk dir, wo Norden ist. Gleich verschwindet die Anzeige.")
        case .turn: return String(localized: "Dreh dich aus dem Gefühl zum Zielwinkel und bleib dort stehen.")
        case .reveal: return String(localized: "Ziel: \(target)° · Du: \(Int(frozenHeading))°")
        }
    }

    var body: some View {
        ChallengeLiveScreen(title: String(localized: "Kompass"), icon: "safari.fill", headline: headline, hint: hint,
                            showsFighter: phase != .reveal) {
            switch phase {
            case .orient:
                ChallengeTimeRing(secondsLeft: timer.left, total: Self.seconds) { side in
                    CompassRose(heading: compass.heading, side: side - 12)
                }
            case .turn:
                ChallengeTimeRing(secondsLeft: timer.left, total: Self.seconds) { side in
                    ChallengeValue(label: String(localized: "ZIELWINKEL"), value: "\(target)°", side: side)
                }
                // eigene Ansicht, damit der Zeitring wieder voll beginnt
                .id(Phase.turn)
            case .reveal:
                CompassReveal(yours: frozenHeading, target: Double(target), side: GameScreen.isSmall ? 170 : 280)
            }
        } footer: {
            EmptyView()
        }
        .onAppear { start() }
        .onDisappear {
            timer.stop()
            revealTask?.cancel()
        }
    }

    private func start() {
        guard phase == .orient else { return }
        timer.start(Self.seconds) {
            phase = .turn
            timer.start(Self.seconds) { reveal() }
        }
    }

    private func reveal() {
        frozenHeading = compass.heading
        // Ganze Grad wie bisher, damit gleiche Richtungen gleich zählen
        let distance = angleBetween(Double(Int(frozenHeading)), Double(target))
        withAnimation { phase = .reveal }
        revealTask = Task { @MainActor in
            try? await Task.sleep(for: .seconds(3))
            guard !Task.isCancelled else { return }
            socket.sendCompassResult(battleId: battleId, distance: distance)
            onClose()
        }
    }
}

// Reuse CompassManager from external snippet
final class CompassManager: NSObject, ObservableObject, CLLocationManagerDelegate {
    nonisolated deinit {} // sonst Absturz beim Freigeben, siehe DeinitTests
    private let locationManager = CLLocationManager()
    @Published var heading: Double = 0.0

    override init() {
        super.init()
        locationManager.delegate = self
        locationManager.headingFilter = kCLHeadingFilterNone
        locationManager.requestWhenInUseAuthorization()
        locationManager.startUpdatingHeading()
    }

    func locationManager(_ manager: CLLocationManager, didUpdateHeading newHeading: CLHeading) {
        DispatchQueue.main.async {
            self.heading = newHeading.trueHeading > 0 ? newHeading.trueHeading : newHeading.magneticHeading
        }
    }
}

// Preview
struct CompassChallengeView_Previews: PreviewProvider {
    static var previews: some View {
    CompassChallengeView(battleId: 1, playerId: "1", socket: GameSocketService(playerId: "1"), onClose: {})
    }
}
