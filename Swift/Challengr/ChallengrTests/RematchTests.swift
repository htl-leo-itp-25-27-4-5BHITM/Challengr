import XCTest
@testable import Challengr

final class RematchTests: XCTestCase {

    private func result(mode: BattleMode, players: BattleParticipants? = BattleParticipants(fromId: "me", toId: "mia", fromName: "Basti", toName: "Mia")) -> BattleResultData {
        var data = BattleResultData(winnerName: "Basti", winnerAvatar: "", winnerPointsDelta: 28,
                                    loserName: "Mia", loserAvatar: "", loserPointsDelta: -20, trashTalk: "",
                                    metrics: BattleMetrics(sprint: nil, loudness: nil, compass: nil, shake: nil, pushup: nil,
                                                           reaction: BattleMetricPair(winner: 212, loser: 305)))
        data.mode = mode
        data.participants = players
        return data
    }

    // MARK: - Wer und womit

    func testLeagueRematchLetsTheServerPick() {
        let target = RematchTarget.make(result: result(mode: .rankedRealLife), ownPlayerId: "me", challengeId: 5)
        XCTAssertEqual(target, RematchTarget(opponentId: "mia", opponentName: "Mia", mode: .rankedRealLife, challengeId: nil))
    }

    func testRematchFromTheOtherSide() {
        let target = RematchTarget.make(result: result(mode: .rankedKnowledge), ownPlayerId: "mia", challengeId: nil)
        XCTAssertEqual(target?.opponentId, "me")
        XCTAssertEqual(target?.opponentName, "Basti")
    }

    func testFriendlyNeedsTheSameChallenge() {
        XCTAssertEqual(RematchTarget.make(result: result(mode: .friendly), ownPlayerId: "me", challengeId: 5)?.challengeId, 5)
        XCTAssertNil(RematchTarget.make(result: result(mode: .friendly), ownPlayerId: "me", challengeId: nil))
        XCTAssertNotNil(RematchTarget.make(result: result(mode: .friendlyQuiz), ownPlayerId: "me", challengeId: nil))
    }

    func testNoRematchWithoutPlayers() {
        XCTAssertNil(RematchTarget.make(result: result(mode: .rankedRealLife, players: nil), ownPlayerId: "me", challengeId: nil))
        XCTAssertNil(RematchTarget.make(result: result(mode: .rankedRealLife), ownPlayerId: "fremd", challengeId: nil))
    }

    func testCrossedRequestsMustBeTheSame() {
        let league = RematchTarget(opponentId: "mia", opponentName: "Mia", mode: .rankedRealLife, challengeId: nil)
        XCTAssertTrue(league.matches(fromId: "mia", mode: .rankedRealLife, challengeId: 9))
        XCTAssertFalse(league.matches(fromId: "tom", mode: .rankedRealLife, challengeId: 9))
        XCTAssertFalse(league.matches(fromId: "mia", mode: .friendly, challengeId: 9))
        let friendly = RematchTarget(opponentId: "mia", opponentName: "Mia", mode: .friendly, challengeId: 5)
        XCTAssertTrue(friendly.matches(fromId: "mia", mode: .friendly, challengeId: 5))
        XCTAssertFalse(friendly.matches(fromId: "mia", mode: .friendly, challengeId: 6))
    }

    // MARK: - Reihenfolge der Zustände

    func testPhaseOrder() {
        let notice = RematchNotice(text: "Nein", canRetry: false)
        XCTAssertEqual(RematchPhase.resolve(incoming: ("Schütteln", nil), hasOutgoing: true, sent: true, notice: notice),
                       .incoming(challenge: "Schütteln", hint: nil))
        XCTAssertEqual(RematchPhase.resolve(incoming: nil, hasOutgoing: true, sent: true, notice: notice), .waiting)
        XCTAssertEqual(RematchPhase.resolve(incoming: nil, hasOutgoing: false, sent: true, notice: notice), .sending)
        XCTAssertEqual(RematchPhase.resolve(incoming: nil, hasOutgoing: false, sent: false, notice: notice), .closed(text: "Nein", canRetry: false))
        XCTAssertEqual(RematchPhase.resolve(incoming: nil, hasOutgoing: false, sent: false, notice: nil), .idle)
    }

    // MARK: - Bild zum Teilen

    private func share(_ data: BattleResultData, _ outcome: ResultShareContent.Outcome, own: String) -> ResultShareContent {
        .make(result: data, outcome: outcome, ownPlayerId: own, ownName: own == "me" ? "Basti" : "Mia",
              ownCharacter: .sirBrecht, opponentCharacter: .lyra)
    }

    func testShareShowsOwnValueFirst() {
        let win = share(result(mode: .rankedRealLife), .win, own: "me")
        XCTAssertEqual([win.ownValue, win.opponentValue], ["212 ms", "305 ms"])
        XCTAssertEqual(win.trophies, 28)
        let lose = share(result(mode: .rankedRealLife), .lose, own: "mia")
        XCTAssertEqual([lose.ownValue, lose.opponentValue], ["305 ms", "212 ms"])
        XCTAssertEqual(lose.trophies, -20)
    }

    func testShareQuizScoreFollowsThePlayerNotTheWinner() {
        // Wer aufgibt, kann trotzdem mehr Punkte haben
        var data = result(mode: .rankedKnowledge)
        data.quizFromScore = 100
        data.quizToScore = 300
        XCTAssertEqual(share(data, .win, own: "me").ownValue, "100")
        XCTAssertEqual(share(data, .lose, own: "mia").ownValue, "300")
    }

    func testShareWithoutTrophies() {
        XCTAssertNil(share(result(mode: .friendly), .win, own: "me").trophies)
        XCTAssertNil(share(result(mode: .rankedRealLife), .draw, own: "me").trophies)
    }

    @MainActor
    func testShareImageSize() throws {
        let url = try XCTUnwrap(ResultShareCard.writeImage(share(result(mode: .rankedRealLife), .win, own: "me")))
        let image = try XCTUnwrap(UIImage(contentsOfFile: url.path)?.cgImage)
        XCTAssertEqual(image.width, 1080)
        XCTAssertEqual(image.height, 1350)
    }
}
