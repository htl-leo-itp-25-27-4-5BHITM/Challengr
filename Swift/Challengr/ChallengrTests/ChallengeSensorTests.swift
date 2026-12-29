import XCTest
@testable import Challengr

/// Mikrofon und Kamera fragt die Erklärung ab, nicht erst die laufende Messung.
@MainActor final class ChallengeSensorTests: XCTestCase {
    func testOnlyMicrophoneAndCameraChallengesAsk() {
        XCTAssertEqual(ChallengeIntro.for(.loudness)?.sensor, .microphone)
        XCTAssertEqual(ChallengeIntro.for(.pushup)?.sensor, .camera)
        for screen in [BattleScreen.sprint, .compass, .shake, .country, .reaction, .timing] {
            XCTAssertNil(ChallengeIntro.for(screen)?.sensor)
        }
    }
}
