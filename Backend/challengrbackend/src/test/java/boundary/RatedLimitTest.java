package boundary;

import com.fasterxml.jackson.databind.JsonNode;
import control.BattleMode;
import control.BattleRepository;
import control.PlayerRepository;
import control.PracticeBot;
import entity.Battle;
import entity.Player;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.*;

/** Höchstens drei gewertete Liga-Battles pro Paar und Tag, danach gibt es nichts mehr. */
@QuarkusTest
class RatedLimitTest {

    @TestHTTPResource("/ws/game")
    URI wsUri;

    @Inject
    BattleService battleService;

    @Inject
    BattleRepository battles;

    @Inject
    PlayerRepository players;

    @Inject
    control.FriendshipRepository friendships;

    private String a;
    private String b;
    private final List<WsTestClient> clients = new ArrayList<>();

    /** Für Tests mit festen Spielern: frühere Battles des Paars zählen nicht mehr zum heutigen Limit. */
    static void forgetRated(BattleRepository battles, String a, String b) {
        QuarkusTransaction.requiringNew().run(() -> battles.update(
                "createdAt = ?1 where status = 'DONE' and fromPlayer.id in ?2 and toPlayer.id in ?2",
                LocalDateTime.now().minusDays(2), List.of(a, b)));
    }

    @BeforeEach
    void newPair() {
        a = newPlayer("limit-a");
        b = newPlayer("limit-b");
        friendships.createIfMissing(a, b);
    }

    @AfterEach
    void close() throws Exception {
        for (WsTestClient c : clients) c.close();
    }

    private static String newPlayer(String prefix) {
        String id = prefix + "-" + System.nanoTime();
        Login.as(id).contentType("application/json")
                .body("{\"id\":\"" + id + "\",\"name\":\"" + id + "\",\"latitude\":48.3,\"longitude\":14.3}")
                .when().post("/api/players").then().statusCode(200);
        return id;
    }

    private Battle win(String from, String to, String winner, BattleMode mode) {
        Battle battle = accepted(from, to, mode);
        return finish(battle, winner);
    }

    private Battle accepted(String from, String to, BattleMode mode) {
        Battle battle = battleService.createRequestedBattle(from, to, mode == BattleMode.FRIENDLY ? 1L : null, mode);
        assertNotNull(battleService.transitionFromRequested(battle.getId(), "ACCEPTED", to));
        return battle;
    }

    private Battle finish(Battle battle, String winner) {
        assertTrue(battleService.markDone(battle.getId()));
        if (winner != null) battleService.finalizeResult(battle.getId(), winner);
        return battleService.findById(battle.getId());
    }

    private Player player(String id) {
        return QuarkusTransaction.requiringNew().call(() -> players.findById(id));
    }

    private void threeRated() {
        // Richtung, Sieger und Liga sind egal, gezählt wird das Paar
        assertTrue(win(a, b, a, BattleMode.RANKED_REALLIFE).getWinnerPointsDelta() > 0);
        assertTrue(win(b, a, b, BattleMode.RANKED_KNOWLEDGE).getWinnerPointsDelta() > 0);
        assertTrue(win(a, b, a, BattleMode.RANKED_KNOWLEDGE).getWinnerPointsDelta() > 0);
    }

    @Test
    void fourthBattleOfThePairGivesNothing() {
        threeRated();
        Player aBefore = player(a), bBefore = player(b);

        Battle fourth = win(b, a, a, BattleMode.RANKED_REALLIFE);

        assertEquals(a, fourth.getWinner().getId(), "der Sieger steht trotzdem fest");
        assertEquals(0, fourth.getWinnerPointsDelta());
        assertEquals(0, fourth.getLoserPointsDelta());
        assertNull(fourth.getWinnerLevelUp());
        assertEquals(aBefore.getTrophies(), player(a).getTrophies());
        assertEquals(aBefore.getPoints(), player(a).getPoints(), "keine Coins");
        assertEquals(aBefore.getCharacterLevel(), player(a).getCharacterLevel());
        assertEquals(bBefore.getTrophies(), player(b).getTrophies(), "der Verlierer verliert auch nichts");
    }

    @Test
    void otherOpponentsStillCount() {
        threeRated();
        String c = newPlayer("limit-c");
        friendships.createIfMissing(a, c);
        assertTrue(win(a, c, a, BattleMode.RANKED_REALLIFE).getWinnerPointsDelta() > 0);
    }

    @Test
    void drawsAndFriendliesDoNotUseUpTheLimit() {
        finish(accepted(a, b, BattleMode.RANKED_REALLIFE), null);
        win(a, b, a, BattleMode.FRIENDLY);
        assertEquals(3, battleService.ratedLeftToday(a, b));
        threeRated();
        assertEquals(0, battleService.ratedLeftToday(a, b));
        assertEquals(0, battleService.ratedLeftToday(b, a));
    }

    @Test
    void battlesFromAnotherDayDoNotCount() {
        threeRated();
        forgetRated(battles, a, b);
        assertEquals(3, battleService.ratedLeftToday(a, b));
        assertTrue(win(a, b, a, BattleMode.RANKED_REALLIFE).getWinnerPointsDelta() > 0);
    }

    @Test
    void theDayOfTheRequestDecidesEvenAfterMidnight() {
        threeRated();
        Battle battle = accepted(a, b, BattleMode.RANKED_REALLIFE);
        assertEquals(0, battleService.ratedLeft(battle));
        // Alles auf gestern: Anfrage vor Mitternacht, Ergebnis danach
        QuarkusTransaction.requiringNew().run(() -> battles.update(
                "createdAt = ?1 where fromPlayer.id in ?2 and toPlayer.id in ?2", LocalDateTime.now().minusDays(1), List.of(a, b)));
        assertEquals(0, finish(battle, a).getWinnerPointsDelta());
    }

    @Test
    void dayStartsAtMidnightInViennaOnAUtcServer() {
        ZoneId utc = ZoneId.of("UTC");
        // Winter: Wien = UTC+1, 23:30 UTC ist schon der nächste Tag
        LocalDateTime[] winter = BattleService.viennaDay(LocalDateTime.of(2026, 12, 23, 23, 30), utc);
        assertEquals(LocalDateTime.of(2026, 12, 23, 23, 0), winter[0]);
        assertEquals(LocalDateTime.of(2026, 12, 24, 23, 0), winter[1]);
        // Tag der Zeitumstellung hat nur 23 Stunden
        LocalDateTime[] change = BattleService.viennaDay(LocalDateTime.of(2026, 3, 29, 12, 0), utc);
        assertEquals(LocalDateTime.of(2026, 3, 28, 23, 0), change[0]);
        assertEquals(LocalDateTime.of(2026, 3, 29, 22, 0), change[1]);
    }

    @Test
    void requestAndResultSayWhetherTheBattleCounts() throws Exception {
        win(a, b, a, BattleMode.RANKED_REALLIFE);
        win(a, b, a, BattleMode.RANKED_REALLIFE);

        JsonNode[] third = playOverSocket();
        assertTrue(third[0].get("rated").asBoolean());
        assertEquals(1, third[0].get("ratedLeft").asInt(), "dieses zählt noch");
        assertTrue(third[1].get("rated").asBoolean());
        assertTrue(third[1].get("winnerPointsDelta").asInt() > 0);

        JsonNode[] fourth = playOverSocket();
        assertFalse(fourth[0].get("rated").asBoolean());
        assertEquals(0, fourth[0].get("ratedLeft").asInt());
        assertFalse(fourth[1].get("rated").asBoolean());
        assertEquals("WIN", fourth[1].get("outcome").asText());
        assertEquals(0, fourth[1].get("winnerPointsDelta").asInt());
        assertTrue(fourth[1].get("winnerSticker").isNull(), "kein Sticker");
        assertEquals(GameSocket.OVER_LIMIT_TEXT, fourth[1].get("trashTalk").asText());
    }

    /** a fordert b in der Liga heraus und gibt auf. @return Anfrage und Ergebnis, wie b sie bekommt */
    private JsonNode[] playOverSocket() throws Exception {
        WsTestClient attacker = WsTestClient.connect(wsUri, a); clients.add(attacker);
        WsTestClient defender = WsTestClient.connect(wsUri, b); clients.add(defender);
        attacker.send("{\"type\":\"create-battle\",\"toId\":\"" + b + "\",\"mode\":\"RANKED_REALLIFE\"}");
        JsonNode request = defender.await("battle-requested", 5);
        assertNotNull(request);
        long id = request.get("battleId").asLong();
        defender.send("{\"type\":\"update-battle-status\",\"battleId\":" + id + ",\"status\":\"ACCEPTED\"}");
        assertNotNull(attacker.awaitStatus("ACCEPTED", 5));
        attacker.send("{\"type\":\"update-battle-status\",\"battleId\":" + id + ",\"status\":\"DONE_SURRENDER\"}");
        JsonNode result = defender.await("battle-result", 5);
        assertNotNull(result);
        attacker.close(); defender.close();
        return new JsonNode[] {request, result};
    }

    @Test
    void appCanAskBeforeChallenging() {
        String path = "/api/league/rated-left/";
        Login.as(a).when().get(path + b).then().statusCode(200).body("left", is(3)).body("limit", is(3));
        threeRated();
        Login.as(a).when().get(path + b).then().statusCode(200).body("left", is(0));
        Login.as(b).when().get(path + a).then().statusCode(200).body("left", is(0));
        Login.as(a).when().get(path + PracticeBot.ID).then().statusCode(204);
        given().when().get(path + b).then().statusCode(401);
    }
}
