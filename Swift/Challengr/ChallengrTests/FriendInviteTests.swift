import XCTest
@testable import Challengr

@MainActor final class FriendInviteTests: XCTestCase {
    func testOwnCodeRoundTrip() {
        let id = "3f2a9c10-7b1e-4c55-9d2e-0a1b2c3d4e5f"
        XCTAssertEqual(FriendInvitePayload.parse(FriendInvitePayload.v1(fromPlayerId: id).asURLString()), id)
        XCTAssertEqual(FriendInvitePayload.parse("  challengr://friend-invite?from=abc_1\n"), "abc_1")
    }

    /// Fremde QR-Codes (z. B. WLAN mit Passwort) dürfen nie als Spieler-ID gelten
    func testForeignCodesAreRejected() {
        for raw in ["", "WIFI:T:WPA;S:Netz;P:geheim;;", "Hallo", "3f2a9c10", "https://example.com/?from=abc", "challengr://auth?from=abc",
                    "challengr://friend-invite", "challengr://friend-invite?from=", "challengr://friend-invite?from=a%20b", "BEGIN:VCARD\nFN:Mia"] {
            XCTAssertNil(FriendInvitePayload.parse(raw), raw)
        }
    }
}
