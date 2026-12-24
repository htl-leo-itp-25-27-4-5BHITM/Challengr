import XCTest
@testable import Challengr

final class ProfileBadgeTests: XCTestCase {
    func testServerEntscheidet() {
        let stats = ProfileBadge.Stats(battles: 9, wins: 9, winStreak: 9)
        XCTAssertTrue(ProfileBadge.firstWin.isEarned(codes: ["first_win"], stats: .init()))
        XCTAssertFalse(ProfileBadge.wins3.isEarned(codes: ["first_win"], stats: stats))
    }

    func testOhneServerZaehltDerVerlauf() {
        let stats = ProfileBadge.Stats(battles: 5, wins: 2, winStreak: 1)
        XCTAssertEqual(ProfileBadge.allCases.filter { $0.isEarned(codes: [], stats: stats) }, [.firstWin, .battles5])
    }

    func testFortschrittOffenerBadgesIstNieVoll() {
        XCTAssertEqual(ProfileBadge.battles5.progress(.init(battles: 3)), 3)
        XCTAssertEqual(ProfileBadge.firstWin.progress(.init()), 0)
        XCTAssertEqual(ProfileBadge.wins3.progress(.init(wins: 7)), 2)
    }
}
