import XCTest
@testable import Challengr

/// Klassen mit Main-Actor-Isolation, die beim Schließen eines Bildschirms freigegeben werden. Ohne `nonisolated deinit`
/// läuft das Freigeben über den Back-Deploy-Shim von Swift 6.2 und kann abstürzen (malloc: pointer being freed was not allocated).
@MainActor final class DeinitTests: XCTestCase {
    func testKartenProjektor() async { await frei { ToonMapProjector() } }
    func testChallengeTimer() async { await frei { ChallengeTimer() } }
    func testBewegung() async { await frei { MotionManager() } }
    func testKompass() async { await frei { CompassManager() } }
    func testStandort() async { await frei { LocationHelper(playerId: "1", playerName: "T") } }

    func testOhneTask() {
        for make in [{ ToonMapProjector() as AnyObject }, { ChallengeTimer() }, { MotionManager() }, { CompassManager() }] {
            weak var ref: AnyObject?
            autoreleasepool { let o = make(); ref = o }
            XCTAssertNil(ref)
        }
    }

    private func frei(_ make: () -> AnyObject) async {
        weak var ref: AnyObject?
        for _ in 0..<20 {
            autoreleasepool { let o = make(); ref = o }
            await Task.yield()
        }
        XCTAssertNil(ref)
    }
}
