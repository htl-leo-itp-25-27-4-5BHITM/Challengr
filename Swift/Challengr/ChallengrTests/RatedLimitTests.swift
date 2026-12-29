import XCTest
@testable import Challengr

/// Tageslimit der Liga: Anzeige vor dem Herausfordern, in der Anfrage und im Ergebnis.
final class RatedLimitTests: XCTestCase {

    private func result(rated: Bool?, mode: BattleMode = .rankedRealLife, trashTalk: String = "GG!") -> BattleResultData {
        var r = BattleResultData(winnerName: "Mia", winnerAvatar: "", winnerPointsDelta: 0,
                                 loserName: "Basti", loserAvatar: "", loserPointsDelta: 0,
                                 trashTalk: trashTalk, metrics: nil)
        r.outcome = "WIN"
        r.battleId = 4
        r.mode = mode
        r.rated = rated
        r.participants = BattleParticipants(fromId: "1", toId: "2", fromName: "Basti", toName: "Mia",
                                            fromCharacter: .junge, toCharacter: .kai)
        r.winnerId = "2"
        return r
    }

    func testServerAnswerDecodes() throws {
        let limit = try JSONDecoder().decode(RatedLimit.self, from: Data(#"{"left":2,"limit":3}"#.utf8))
        XCTAssertEqual(limit, RatedLimit(left: 2, limit: 3))
        XCTAssertFalse(limit.reached)
        XCTAssertTrue(RatedLimit(left: 0, limit: 3).reached)
    }

    func testPickerTexts() {
        XCTAssertEqual(RatedLimit(left: 3, limit: 3).pickerText, String(localized: "Heute noch \(3) von \(3) gewerteten Liga-Battles"))
        XCTAssertEqual(RatedLimit(left: 1, limit: 3).pickerText, String(localized: "Letztes gewertetes Liga-Battle heute"))
        XCTAssertEqual(RatedLimit(left: 0, limit: 3).pickerText, String(localized: "Ohne Wertung: Tageslimit erreicht"))
    }

    func testRequestHintOnlyWhenItMatters() {
        XCTAssertNil(RatedLimit.requestText(left: nil), "Friendly, Übung oder alter Server")
        XCTAssertNil(RatedLimit.requestText(left: 3))
        XCTAssertNil(RatedLimit.requestText(left: 2))
        XCTAssertNotNil(RatedLimit.requestText(left: 1))
        XCTAssertNotNil(RatedLimit.requestText(left: 0))
    }

    func testRematchHintNamesTheRematch() {
        XCTAssertNil(RatedLimit(left: 2, limit: 3).rematchText)
        XCTAssertEqual(RatedLimit(left: 1, limit: 3).rematchText, String(localized: "Die Revanche ist euer letztes gewertetes Liga-Battle heute"))
        XCTAssertEqual(RatedLimit(left: 0, limit: 3).rematchText, String(localized: "Revanche ohne Wertung: Tageslimit erreicht"))
    }

    func testUnratedResult() {
        XCTAssertTrue(result(rated: false).isUnrated)
        XCTAssertEqual(result(rated: false).deltaLabel(0), String(localized: "OHNE WERTUNG"))
        XCTAssertFalse(result(rated: true).isUnrated)
        XCTAssertFalse(result(rated: nil).isUnrated, "alter Server")
        XCTAssertFalse(result(rated: false, mode: .friendly).isUnrated)
    }

    func testUnratedResultKeepsVictoryQuote() {
        let hint = "Ohne Wertung: Ihr habt heute schon 3 gewertete Liga-Battles gespielt."
        XCTAssertEqual(result(rated: false, trashTalk: hint).victoryQuote?.speaker, .kai)
        XCTAssertNil(result(rated: true, trashTalk: "Gut trainiert!").victoryQuote)
    }

    func testHistoryMarksOnlyUnratedWins() {
        func entry(_ mode: String?, delta: Int, won: Bool) -> BattleHistoryDTO {
            BattleHistoryDTO(id: 1, createdAt: "", challengeText: "", category: "", opponentName: "Mia",
                             winnerName: won ? "Basti" : "Mia", status: "DONE", pointsDelta: delta, won: won, mode: mode)
        }
        XCTAssertTrue(entry("RANKED_REALLIFE", delta: 0, won: true).isUnratedWin)
        XCTAssertFalse(entry("RANKED_REALLIFE", delta: 28, won: true).isUnratedWin)
        XCTAssertFalse(entry("RANKED_REALLIFE", delta: 0, won: false).isUnratedWin, "0 Trophäen kann man nicht verlieren")
        XCTAssertFalse(entry("FRIENDLY_QUIZ", delta: 0, won: true).isUnratedWin)
        XCTAssertFalse(entry(nil, delta: 0, won: true).isUnratedWin)
    }

    // MARK: - Server-Nachrichten

    func testRequestCarriesRatedLeft() async {
        let socket = GameSocketService(playerId: "me")
        let exp = expectation(description: "zwei Anfragen")
        exp.expectedFulfillmentCount = 2
        socket.onChallengeReceived = { battleId, _, _, _, _, _, _, _ in
            // muss schon gesetzt sein, wenn das Popup aufgeht
            XCTAssertEqual(socket.ratedLeftByBattle[battleId], battleId == 5 ? 0 : nil)
            exp.fulfill()
        }
        socket.handleIncoming(text: #"{"type":"battle-requested","battleId":5,"fromPlayerId":"p","toPlayerId":"me","challengeId":0,"mode":"RANKED_KNOWLEDGE","rated":false,"ratedLeft":0}"#)
        socket.handleIncoming(text: #"{"type":"battle-requested","battleId":6,"fromPlayerId":"p","toPlayerId":"me","challengeId":0,"mode":"FRIENDLY"}"#)
        await fulfillment(of: [exp], timeout: 2)
    }

    func testResultCarriesRated() async {
        let socket = GameSocketService(playerId: "me")
        let exp = expectation(description: "Ergebnis")
        socket.onBattleResult = { data in
            XCTAssertTrue(data.isUnrated)
            exp.fulfill()
        }
        socket.handleIncoming(text: #"{"type":"battle-result","battleId":5,"outcome":"WIN","mode":"RANKED_KNOWLEDGE","winnerId":"me","winnerName":"Me","winnerPointsDelta":0,"loserId":"p","loserName":"P","loserPointsDelta":0,"trashTalk":"x","rated":false,"ratedLeft":0}"#)
        await fulfillment(of: [exp], timeout: 2)
    }
}
