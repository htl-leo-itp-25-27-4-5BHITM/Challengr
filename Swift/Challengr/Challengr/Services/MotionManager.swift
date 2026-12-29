import Foundation
import CoreMotion
import Combine

final class MotionManager: ObservableObject {
    nonisolated deinit {} // sonst Absturz beim Freigeben, siehe DeinitTests
    private let motionManager = CMMotionManager()
    private var timer: Timer?

    @Published private(set) var score: Double = 0
    /// Wie stark gerade geschüttelt wird (0 … 1), nur für die Anzeige
    @Published private(set) var intensity: Double = 0
    @Published var isMeasuring = false

    /// Gezählt wird 100-mal pro Sekunde, angezeigt nur jedes 6. Mal: So kostet das Zeichnen keine Messwerte.
    private var total: Double = 0
    private var peak: Double = 0
    private var ticks = 0
    private let ticksPerDisplay = 6

    private var startTime: Date?
    private let duration: TimeInterval = 10.0
    private let updateInterval: TimeInterval = 0.01
    private let threshold: Double = 0.2

    func startMeasuring() {
        score = 0
        total = 0
        peak = 0
        ticks = 0
        isMeasuring = true
        startTime = Date()

        guard motionManager.isAccelerometerAvailable else {
            isMeasuring = false
            return
        }

        motionManager.accelerometerUpdateInterval = updateInterval
        motionManager.startAccelerometerUpdates()

        timer?.invalidate()
        timer = Timer.scheduledTimer(withTimeInterval: updateInterval, repeats: true) { [weak self] _ in
            self?.update()
        }
    }

    func stopMeasuring() {
        motionManager.stopAccelerometerUpdates()
        timer?.invalidate()
        timer = nil
        if isMeasuring {
            score = total
            intensity = 0
        }
        isMeasuring = false
    }

    private func update() {
        guard let data = motionManager.accelerometerData else { return }

        let acc = data.acceleration
        let magnitude = sqrt(acc.x * acc.x + acc.y * acc.y + acc.z * acc.z)
        let adjusted = abs(magnitude - 1.0)

        if adjusted > threshold {
            total += adjusted
            peak = max(peak, adjusted)
        }
        ticks += 1
        if ticks % ticksPerDisplay == 0 {
            if score != total { score = total }
            // Ab 2,5 g voll; klingt weich aus
            let next = max(min(1, peak / 2.5), intensity * 0.8)
            if abs(next - intensity) > 0.01 { intensity = next }
            peak = 0
        }

        if let start = startTime, Date().timeIntervalSince(start) >= duration {
            stopMeasuring()
        }
    }
}
