import SwiftUI
import CoreLocation
import Combine

/// Sprint: 15 Sekunden so weit wie möglich vom Startpunkt weg (Luftlinie).
struct SprintChallengeView: View {
    let battleId: Int64
    let socket: GameSocketService
    /// Standort der Karte: Deren GPS läuft schon, darum braucht der Sprint keine eigene Wartezeit.
    let locations: AnyPublisher<CLLocationCoordinate2D?, Never>
    let onClose: () -> Void

    static let seconds = 15

    @StateObject private var timer = ChallengeTimer()
    @State private var track = SprintTrack()
    @State private var isDone = false

    var body: some View {
        ChallengeLiveScreen(
            title: "Sprint",
            icon: "figure.run",
            headline: isDone ? String(localized: "GESCHAFFT!") : String(localized: "LAUF!"),
            hint: isDone ? String(localized: "Deine Meter werden mit deinem Gegner verglichen …")
                         : String(localized: "Lauf so weit du kannst!"),
            // 75 m in 15 s sind schon sehr schnell
            energy: isDone ? 0 : min(1, track.distance / 75)
        ) {
            ChallengeTimeRing(secondsLeft: isDone ? nil : timer.left, total: Self.seconds) { side in
                ChallengeValue(label: String(localized: "DEINE DISTANZ"),
                               value: track.distance.formatted(.number.precision(.fractionLength(1))),
                               unit: "m", side: side)
            }
        } footer: {
            ChallengeWaitingFooter(isDone: isDone, onClose: onClose)
        }
        .onAppear { start() }
        .onReceive(locations) { location in
            guard !isDone, let location else { return }
            track.add(location)
        }
        .onDisappear { timer.stop() }
    }

    private func start() {
        guard !isDone else { return }
        timer.start(Self.seconds) {
            withAnimation { isDone = true }
            socket.sendSprintResult(battleId: battleId, distance: track.distance)
        }
    }
}

/// Größte Luftlinie vom ersten Standort aus.
struct SprintTrack: Equatable {
    private var startLatitude: Double?
    private var startLongitude: Double?
    private(set) var distance: Double = 0

    mutating func add(_ location: CLLocationCoordinate2D) {
        guard let startLatitude, let startLongitude else {
            self.startLatitude = location.latitude
            self.startLongitude = location.longitude
            return
        }
        let start = CLLocation(latitude: startLatitude, longitude: startLongitude)
        distance = max(distance, start.distance(from: CLLocation(latitude: location.latitude, longitude: location.longitude)))
    }
}
