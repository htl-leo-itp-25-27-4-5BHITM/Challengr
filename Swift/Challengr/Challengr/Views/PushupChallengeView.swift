import SwiftUI
import ARKit
import CoreMotion
import Combine

class PushupManager: NSObject, ObservableObject, ARSessionDelegate {
    nonisolated deinit {} // sonst Absturz beim Freigeben, siehe DeinitTests
    @Published var reps = 0
    @Published var isWarning = false
    @Published var warningMessage = ""
    /// Abstand zum Gesicht, gerundet; nil = noch kein Gesicht erkannt
    @Published private(set) var centimeters: Int?
    /// Unten angekommen, jetzt wieder hoch
    @Published private(set) var isDown = false

    /// 0 = weit weg (60 cm), 1 = tief genug (unter 25 cm)
    var closeness: Double {
        guard let centimeters else { return 0 }
        return min(1, max(0, Double(60 - centimeters) / 35))
    }
    
    private var session = ARSession()
    private var motionManager = CMMotionManager()
    
    func start() {
#if DEBUG
        if startDemo() { return }
#endif
        // Face Tracking starten
        guard ARFaceTrackingConfiguration.isSupported else {
            DispatchQueue.main.async {
                self.isWarning = true
                self.warningMessage = String(localized: "Dein iPhone unterstützt kein Face-Tracking (TrueDepth nötig).")
            }
            return
        }
        
        let config = ARFaceTrackingConfiguration()
        session.delegate = self
        session.run(config, options: [.resetTracking, .removeExistingAnchors])
        
        // Anti-Cheat: Geräte-Bewegung und Neigung (Pitch/Roll) überprüfen
        if motionManager.isDeviceMotionAvailable {
            motionManager.deviceMotionUpdateInterval = 0.1
            // Wenn man xArbitraryZVertical benutzt, muss das Gerät vorher wissen wie "Z" steht.
            // Es ist sicherer, das normale Device-Verhalten zu nehmen und gravity zu prüfen!
            motionManager.startDeviceMotionUpdates(to: .main) { [weak self] motion, error in
                guard let self = self, let motion = motion else { return }
                
                // Anstelle von Attitude prüfen wir direkt den 3D-Gravitations-Vektor der Erde:
                // Wenn das Handy flach am Boden auf dem Rücken liegt, ist die Gravitation primär auf der Z-Achse (~ -1.0)
                // x und y (Neigung) sollten relativ klein sein (nahe 0.0)
                let gravX = abs(motion.gravity.x)
                let gravY = abs(motion.gravity.y)
                let gravZ = motion.gravity.z  // Normal ist ca. -1.0 wenn screen oben ist
                
                // Beschleunigung überprüfen (sollte sich fast nicht bewegen)
                let accelX = abs(motion.userAcceleration.x)
                let accelY = abs(motion.userAcceleration.y)
                let accelZ = abs(motion.userAcceleration.z)
                
                DispatchQueue.main.async {
                    // Toleranz bei Gravitation: X und Y (kippen) maximal 0.65 G
                    // Toleranz Gravitation Z: weniger restriktiv (damit auch Hüllen nicht stören)
                    if gravX > 0.65 || gravY > 0.65 || gravZ > -0.2 {
                        self.isWarning = true
                        self.warningMessage = String(localized: "Leg das Handy flach auf den Boden, Display nach oben.")
                    } else if accelX > 0.8 || accelY > 0.8 || accelZ > 0.8 {
                        self.isWarning = true
                        self.warningMessage = String(localized: "Lass das Handy ruhig liegen.")
                    } else {
                        self.isWarning = false
                    }
                }
            }
        }
    }
    
    func stop() {
#if DEBUG
        demo?.invalidate()
#endif
        session.pause()
        motionManager.stopDeviceMotionUpdates()
    }
    
    func session(_ session: ARSession, didUpdate anchors: [ARAnchor]) {
        // Wir suchen das Gesicht
        guard let faceAnchor = anchors.compactMap({ $0 as? ARFaceAnchor }).first else { return }
        
        // Abstand vom Gesicht zur Kamera berechnen
        let transform = faceAnchor.transform
        let x = transform.columns.3.x
        let y = transform.columns.3.y
        let z = transform.columns.3.z
        
        let distance = sqrt(x*x + y*y + z*z) // Distanz in Metern
        
        DispatchQueue.main.async { self.measured(distance: distance) }
    }

    /// Zählt eine Wiederholung, wenn man unter 25 cm war und wieder über 35 cm kommt (Abstand in Metern).
    func measured(distance: Float) {
        // Nur ganze Zentimeter melden, sonst baut sich die Ansicht 60-mal pro Sekunde neu
        let cm = Int((distance * 100).rounded(.down))
        if centimeters != cm { centimeters = cm }

        guard !isWarning else {
            // Wer beim Aufheben des Handys hoch oder runter geht, bekommt keine geschenkte Wiederholung
            if isDown { isDown = false }
            return
        }
        if distance < 0.25 && !isDown {
            isDown = true
        } else if distance > 0.35 && isDown {
            isDown = false
            reps += 1
        }
    }

#if DEBUG
    /// Simulator hat keine Gesichtserkennung: AUDIT_PUSHUP_DEMO=1 spielt eine Liegestütze alle 2 s vor.
    private var demo: Timer?
    private func startDemo() -> Bool {
        guard ProcessInfo.processInfo.environment["AUDIT_PUSHUP_DEMO"] == "1" else { return false }
        let start = Date()
        demo = Timer.scheduledTimer(withTimeInterval: 0.05, repeats: true) { [weak self] _ in
            self?.measured(distance: 0.4 + 0.2 * Float(cos(Date().timeIntervalSince(start) * .pi)))
        }
        return true
    }
#endif
}

/// Liegestütze: 30 Sekunden, das Handy liegt unter dem Gesicht und misst den Abstand.
struct PushupChallengeView: View {
    let battleId: Int64
    let socket: GameSocketService
    let onClose: () -> Void

    static let seconds = 30

    @StateObject private var manager = PushupManager()
    @StateObject private var timer = ChallengeTimer()
    @State private var isDone = false

    var body: some View {
        ChallengeLiveScreen(
            title: String(localized: "Liegestütze"),
            icon: "figure.strengthtraining.traditional",
            headline: headline,
            hint: hint,
            energy: isDone ? 0 : manager.closeness,
            fighterShare: 0.17,
            isWarning: showsWarning
        ) {
            VStack(spacing: GameScreen.isSmall ? 8 : 14) {
                ChallengeTimeRing(secondsLeft: isDone ? nil : timer.left, total: Self.seconds) { side in
                    ChallengeValue(label: String(localized: "GESCHAFFT"), value: "\(manager.reps)",
                                   unit: String(localized: "Liegestütze"), side: side)
                }
                PushupDistanceBar(centimeters: manager.centimeters, closeness: manager.closeness)
                    .opacity(isDone || (showsWarning && manager.centimeters == nil) ? 0 : 1)
            }
        } footer: {
            if isDone {
                ChallengeWaitingFooter(isDone: true, onClose: onClose)
            } else {
                ChallengeSurrenderButton(battleId: battleId, socket: socket, onSurrendered: onClose)
            }
        }
        .onAppear { start() }
        .onDisappear {
            manager.stop()
            timer.stop()
        }
    }

    private var showsWarning: Bool { manager.isWarning && !isDone }

    private var headline: String {
        if isDone { return String(localized: "GESCHAFFT!") }
        if manager.isWarning { return String(localized: "ZÄHLT NICHT!") }
        return manager.isDown ? String(localized: "HOCH!") : String(localized: "RUNTER!")
    }

    private var hint: String {
        if isDone { return String(localized: "Deine Liegestütze werden mit deinem Gegner verglichen …") }
        return manager.isWarning ? manager.warningMessage
                                 : String(localized: "Bis unter 25 cm über das Handy, dann ganz hoch.")
    }

    private func start() {
        guard !isDone else { return }
        manager.start()
        timer.start(Self.seconds) {
            manager.stop()
            withAnimation { isDone = true }
            socket.sendPushupResult(battleId: battleId, reps: manager.reps)
        }
    }
}

/// Abstand zum Handy: Der Balken füllt sich beim Runtergehen, grün = tief genug.
struct PushupDistanceBar: View {
    /// nil = noch kein Gesicht erkannt
    let centimeters: Int?
    let closeness: Double

    private var isDeep: Bool { (centimeters ?? 100) < 25 }

    var body: some View {
        VStack(spacing: 6) {
            Text(centimeters.map { String(localized: "Abstand: \($0) cm") } ?? String(localized: "Gesicht noch nicht erkannt"))
                .gameFont(.headline, .black)
                .monospacedDigit()
                .foregroundColor(isDeep ? .challengrGreen : .white)
                .lineLimit(1)
                .minimumScaleFactor(0.7)
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule().fill(Color.white.opacity(0.2))
                    Capsule().fill(isDeep ? Color.challengrGreen : .challengrYellow)
                        .frame(width: geo.size.width * closeness)
                }
            }
            .frame(height: 10)
        }
        .frame(maxWidth: 260)
        .accessibilityElement(children: .combine)
    }
}
