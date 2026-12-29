import SwiftUI
import Combine

// Gemeinsamer Rahmen für laufende Challenges (alle außer Kamera und Check-in-Spot):
// Titel, Zeitring mit großem Wert, eigene Figur und Licht, das mit der Leistung stärker wird.

/// Rechnung für die Anzeige (testbar ohne UI).
enum ChallengeLive {
    /// Weiß, in den letzten drei Sekunden wie im Countdown davor: Gelb, Orange, Rot.
    static func color(secondsLeft: Int) -> Color {
        secondsLeft > 0 ? ChallengeCountdown.color(left: secondsLeft) : .white
    }

    /// Füllung des Zeitrings: Er läuft auf den Wert der nächsten Sekunde zu und ist bei 0 leer.
    static func ringFill(secondsLeft: Int, total: Int) -> Double {
        guard total > 0 else { return 0 }
        return min(1, max(0, Double(secondsLeft - 1) / Double(total)))
    }

    /// Lautstärke (−60 … 0 dB) als 0 … 1
    static func energy(decibel: Float) -> Double {
        Double(min(1, max(0, (decibel + 60) / 60)))
    }

    /// Lautstärke als Punkte 0 … 100. Der Pegel vom Mikrofon ist negativ (0 dB = Anschlag), das versteht niemand.
    static func loudnessPoints(decibel: Double) -> Double {
        min(100, max(0, (decibel + 60) / 60 * 100))
    }

    /// Fasst einen Verlauf auf höchstens `count` Balken zusammen, je Balken zählt der lauteste Wert.
    static func bars(_ values: [Double], count: Int) -> [Double] {
        guard count > 0, values.count > count else { return values }
        return (0..<count).map { i in
            let from = i * values.count / count, to = (i + 1) * values.count / count
            return values[from..<to].max() ?? 0
        }
    }
}

/// Zählt die Sekunden einer Challenge herunter.
final class ChallengeTimer: ObservableObject {
    nonisolated deinit {} // sonst Absturz beim Freigeben, siehe DeinitTests
    @Published private(set) var left = 0
    private(set) var total = 0
    private var timer: Timer?

    /// `silent`: ohne Ticken, wenn das Mikrofon misst
    func start(_ seconds: Int, silent: Bool = false, onEnd: @escaping () -> Void) {
        timer?.invalidate()
        total = seconds
        left = seconds
        timer = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] t in
            Task { @MainActor in
                guard let self, t.isValid else { return }
                self.left -= 1
                if !silent, (1...3).contains(self.left) { SoundManager.shared.play(.countdownTick) }
                if self.left <= 0 {
                    t.invalidate()
                    if !silent { SoundManager.shared.play(.countdownGo) }
                    onEnd()
                }
            }
        }
    }

    func stop() { timer?.invalidate() }
}

/// Aufbau des Bildschirms: oben Titel und Ansage, in der Mitte der Zeitring, darunter die eigene Figur.
struct ChallengeLiveScreen<Center: View, Footer: View>: View {
    let title: String
    let icon: String
    /// Kurze Ansage, z. B. „SCHÜTTLE!“
    let headline: String
    let hint: String
    /// 0 … 1: wie viel gerade passiert
    var energy: Double = 0
    var showsFighter = true
    /// Anteil der Figur an der Höhe; weniger, wenn die Mitte mehr als den Ring zeigt
    var fighterShare: CGFloat = 0.26
    /// Ganzer Bildschirm in einer Farbe, wenn sie selbst das Signal ist (Reaktions-Test); nil = dunkler Grund
    var signal: Color? = nil
    /// Der Hinweis ist eine Warnung und steht auf Rot
    var isWarning = false
    @ViewBuilder let center: () -> Center
    @ViewBuilder let footer: () -> Footer

    @Environment(\.dynamicTypeSize) private var typeSize
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    /// Zwei Zeilen `headline`
    @ScaledMetric(relativeTo: .body) private var hintHeight: CGFloat = 42

    /// Kleines iPhone mit großer Schrift: Zeit und Wert gehen vor, die Figur fällt weg
    private var fighterFits: Bool { !(GameScreen.isSmall && typeSize >= .xLarge) }

    /// Weiß ist auf Grün und Orange zu schwach
    private var textColor: Color { signal == nil || signal == .challengrRed ? .white : .challengrDark }

    var body: some View {
        GeometryReader { geo in
            VStack(spacing: GameScreen.isSmall ? 8 : 14) {
                VStack(spacing: 4) {
                    Label(title.uppercased(), systemImage: icon)
                        .gameFont(.body, .black).tracking(1.5)
                        .foregroundColor(signal == nil ? .challengrYellow : textColor)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                    Text(headline)
                        .gameFont(.display, .black)
                        .foregroundColor(textColor)
                        .multilineTextAlignment(.center)
                        .lineLimit(2)
                        .minimumScaleFactor(0.6)
                }
                center()
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                if showsFighter, fighterFits {
                    fighter.frame(height: geo.size.height * min(fighterShare, GameScreen.isSmall ? 0.22 : 1))
                }
                Text(hint)
                    .gameFont(.headline, .semibold)
                    .foregroundColor(textColor)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.horizontal, 12)
                    .padding(.vertical, isWarning ? 8 : 0)
                    .background {
                        if isWarning { RoundedRectangle(cornerRadius: GameRadius.small).fill(Color.challengrRed) }
                    }
                    // Immer Platz für zwei Zeilen, sonst ändert der Ring nach der Messung seine Größe
                    .frame(minHeight: hintHeight)
                footer()
            }
            .padding(.horizontal, 24)
            .padding(.top, GameScreen.isSmall ? 12 : 24)
            .padding(.bottom, 16)
            .frame(width: geo.size.width, height: geo.size.height)
        }
        .background {
            if let signal {
                signal.ignoresSafeArea()
            } else {
                ChallengeLiveBackground(energy: energy)
            }
        }
    }

    /// Bild statt 3D: Das Laden der Modelle würde die Messung auf dem Haupt-Thread stören.
    private var fighter: some View {
        let push = reduceMotion ? 0 : energy
        return Image(GameCharacter.current.imageName)
            .resizable()
            .scaledToFit()
            .scaleEffect(1 + 0.1 * push, anchor: .bottom)
            .background(alignment: .bottom) {
                Ellipse()
                    .fill(EllipticalGradient(colors: [.challengrYellow.opacity(0.35 + 0.4 * energy), .clear],
                                             center: .center))
                    .frame(width: 190, height: 40)
                    .offset(y: 14)
            }
            .animation(.easeOut(duration: 0.12), value: push)
            .accessibilityHidden(true)
    }
}

/// Dunkler Grund wie im Countdown davor; das gelbe Licht wächst mit der Leistung.
struct ChallengeLiveBackground: View {
    var energy: Double = 0

    var body: some View {
        ZStack {
            GameStyle.background
            EllipticalGradient(colors: [.challengrYellow, .challengrYellow.opacity(0)],
                               center: UnitPoint(x: 0.5, y: 0.42))
                .opacity(0.12 + 0.38 * energy)
        }
        .ignoresSafeArea()
        .accessibilityHidden(true)
    }
}

/// Ring mit der Restzeit, oben die Sekunden, in der Mitte beliebiger Inhalt (bekommt den Durchmesser).
struct ChallengeTimeRing<Content: View>: View {
    /// nil = Messung vorbei: voller Ring ohne Sekunden
    let secondsLeft: Int?
    let total: Int
    var color: Color = .challengrYellow
    @ViewBuilder let content: (CGFloat) -> Content

    @State private var started = false
    private let badge: CGFloat = 60

    private var fill: Double {
        guard let secondsLeft else { return 1 }
        return started ? ChallengeLive.ringFill(secondsLeft: secondsLeft, total: total) : 1
    }
    private var ringColor: Color {
        guard let secondsLeft, secondsLeft <= 3 else { return color }
        return ChallengeCountdown.color(left: max(1, secondsLeft))
    }

    var body: some View {
        GeometryReader { geo in
            let side = max(0, min(geo.size.width, geo.size.height - badge / 2, 320))
            ZStack {
                Circle().fill(Color.black.opacity(0.35))
                Circle().stroke(Color.white.opacity(0.12), lineWidth: 12)
                Circle()
                    .trim(from: 0, to: fill)
                    .stroke(ringColor, style: StrokeStyle(lineWidth: 12, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                    .animation(.linear(duration: secondsLeft == nil ? 0.3 : 1), value: fill)
                content(side)
            }
            .frame(width: side, height: side)
            .overlay(alignment: .top) {
                if let secondsLeft {
                    Text(verbatim: "\(secondsLeft)")
                        .font(.game(.hero, .black))
                        .monospacedDigit()
                        .foregroundColor(ChallengeLive.color(secondsLeft: secondsLeft))
                        .frame(width: badge, height: badge)
                        .background(Circle().fill(Color.challengrDark))
                        .overlay(Circle().stroke(ringColor, lineWidth: 4))
                        .offset(y: -badge / 2)
                        .accessibilityLabel("Noch \(secondsLeft) Sekunden")
                }
            }
            .padding(.top, badge / 2)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        // Der Strich steht über den Kreis hinaus
        .padding(.bottom, 8)
        .onAppear { started = true }
    }
}

/// Der Messwert in der Mitte des Rings.
struct ChallengeValue: View {
    let label: String
    let value: String
    var unit: String? = nil
    /// Durchmesser des Rings
    let side: CGFloat

    var body: some View {
        VStack(spacing: 0) {
            Text(label)
                .gameFont(.small, .black).tracking(1)
                .foregroundColor(GameStyle.secondaryText)
                .multilineTextAlignment(.center)
            Text(value)
                .font(.system(size: side * 0.27, weight: .black, design: .rounded))
                .monospacedDigit()
                .foregroundColor(.challengrYellow)
            if let unit {
                Text(unit)
                    .gameFont(.headline, .black)
                    .foregroundColor(.white)
            }
        }
        .lineLimit(1)
        .minimumScaleFactor(0.5)
        .dynamicTypeSize(...DynamicTypeSize.xLarge)
        .padding(.horizontal, side * 0.12)
        .accessibilityElement(children: .combine)
    }
}

/// Unten nach der Messung: Hier wartet man auf den Gegner. Nach ein paar Sekunden kann man zur Karte.
struct ChallengeWaitingFooter: View {
    /// Solange noch gemessen wird, bleibt nur der Platz frei
    let isDone: Bool
    let onClose: () -> Void
    @State private var canLeave = false

    var body: some View {
        // Platz bleibt frei, damit beim Erscheinen nichts springt
        ZStack {
            Color.clear.frame(height: 52)
            if canLeave {
                GamePrimaryButton(title: String(localized: "Zurück zur Map"), quiet: true, action: onClose)
                    .transition(.opacity)
            }
        }
        .task(id: isDone) {
            guard isDone else { return }
            try? await Task.sleep(for: .seconds(5))
            guard !Task.isCancelled else { return }
            withAnimation(.easeOut(duration: 0.3)) { canLeave = true }
        }
    }
}
