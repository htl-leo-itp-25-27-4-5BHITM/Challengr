import SwiftUI
import CoreLocation

/// Länder-Kompass: Ein Land wird angezeigt, man dreht sich in seine Richtung und tippt „Hier!“.
/// Wer weniger Grad danebenliegt, gewinnt. Beide bekommen dasselbe Land (aus der Battle-Nummer).
struct CountryCompassView: View {
    let battleId: Int64
    let socket: GameSocketService
    /// Eigener Standort (für die echte Richtung zur Hauptstadt)
    let position: CLLocationCoordinate2D?
    let onClose: () -> Void

    static let seconds = 15

    @StateObject private var compass = CompassManager()
    @State private var locked: Double?
    @State private var sent = false
    @StateObject private var timer = ChallengeTimer()

    private var country: Country { ChallengeSeed.country(battleId: battleId) }
    /// Ohne Standort: Richtung von der Schule aus (Spieler stehen ohnehin nah beieinander)
    private var origin: CLLocationCoordinate2D { position ?? CLLocationCoordinate2D(latitude: 48.26832, longitude: 14.25138) }
    private var target: Double { country.bearing(from: origin) }

    var body: some View {
        ChallengeLiveScreen(
            title: String(localized: "LÄNDER-KOMPASS"),
            icon: "globe.europe.africa.fill",
            headline: country.name.uppercased(),
            hint: locked == nil
                ? String(localized: "Halte dein Handy flach vor dir und dreh dich, bis es genau Richtung \(country.name) zeigt.")
                : String(localized: "Hauptstadt: \(country.capital)"),
            showsFighter: locked == nil
        ) {
            if let locked {
                CompassReveal(yours: locked, target: target, side: GameScreen.isSmall ? 170 : 280)
            } else {
                ChallengeTimeRing(secondsLeft: timer.left, total: Self.seconds) { side in
                    VStack(spacing: 4) {
                        Text(country.flag).font(.system(size: side * 0.38))
                        Text("Hauptstadt: \(country.capital)")
                            .gameFont(.body, .semibold)
                            .foregroundColor(GameStyle.secondaryText)
                            .multilineTextAlignment(.center)
                            .lineLimit(2)
                            .minimumScaleFactor(0.6)
                            .dynamicTypeSize(...DynamicTypeSize.xLarge)
                    }
                    .padding(.horizontal, side * 0.12)
                }
            }
        } footer: {
            if locked == nil {
                GamePrimaryButton(title: String(localized: "Hier!")) {
                    SoundManager.shared.play(.countdownGo)
                    lock()
                }
            }
        }
        .onAppear {
            guard locked == nil else { return }
            timer.start(Self.seconds) { lock() }
        }
        .onDisappear { timer.stop() }
    }

    private func lock() {
        guard locked == nil else { return }
        timer.stop()
        let heading = compass.heading
        locked = heading
        let deviation = angleBetween(heading, target)
        Task { @MainActor in
            try? await Task.sleep(for: .seconds(3.5))
            guard !sent else { return }
            sent = true
            socket.sendMetricResult(type: "country-result", battleId: battleId, field: "deviation", value: deviation)
            onClose()
        }
    }
}
