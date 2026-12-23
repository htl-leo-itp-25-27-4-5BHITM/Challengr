import XCTest
@testable import Challengr

final class MapVisibilityTests: XCTestCase {

    private func me(_ extra: String) throws -> PlayerDTO {
        let json = #"{"id":"a","name":"Mia","latitude":48.1,"longitude":14.2,"points":0,"rankName":"Quitter""# + extra + "}"
        return try JSONDecoder().decode(PlayerDTO.self, from: Data(json.utf8))
    }

    func testChosenLevelWinsOverTheOldSwitch() throws {
        // „Nur Freunde“ kommt vom Server mit invisible = true (für alte Apps)
        let friends = try me(#","invisible":true,"visibility":"FRIENDS""#)
        XCTAssertEqual(MapVisibility.current(of: friends), .friends)
        XCTAssertFalse(MapVisibility.needsAnswer(friends))
        XCTAssertEqual(MapVisibility.current(of: try me(#","invisible":false,"visibility":"EVERYONE""#)), .everyone)
        XCTAssertEqual(MapVisibility.current(of: try me(#","invisible":true,"visibility":"NOBODY""#)), .nobody)
    }

    func testPlayersWithoutAnAnswerKeepTheirSettingAndAreAsked() throws {
        let hidden = try me(#","invisible":true,"visibility":null"#)
        XCTAssertEqual(MapVisibility.current(of: hidden), .nobody)
        XCTAssertTrue(MapVisibility.needsAnswer(hidden))
        let visible = try me(#","invisible":false"#)
        XCTAssertEqual(MapVisibility.current(of: visible), .everyone)
        XCTAssertTrue(MapVisibility.needsAnswer(visible))
    }

    func testServerNamesStayStable() {
        XCTAssertEqual(MapVisibility.allCases.map(\.rawValue), ["EVERYONE", "FRIENDS", "NOBODY"])
    }
}
