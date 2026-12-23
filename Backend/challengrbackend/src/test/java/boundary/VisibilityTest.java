package boundary;

import control.FriendshipRepository;
import control.PlayerRepository;
import entity.MapVisibility;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

/** Sichtbarkeit auf der Karte: alle in der Nähe, nur Freunde, niemand. */
@QuarkusTest
class VisibilityTest {

    private static final double LAT = 47.2, LON = 12.7;

    @TestHTTPResource("/ws/game")
    URI wsUri;

    @Inject
    FriendshipRepository friendships;

    @Inject
    PlayerRepository players;

    @Inject
    BattleService battleService;

    private String newPlayer() {
        String id = "vis-" + System.nanoTime();
        Login.as(id).contentType("application/json")
                .body("{\"id\":\"" + id + "\",\"name\":\"" + id + "\",\"latitude\":" + LAT + ",\"longitude\":" + LON + "}")
                .when().post("/api/players").then().statusCode(200);
        return id;
    }

    private io.restassured.response.ValidatableResponse put(String id, String body) {
        return Login.as(id).contentType("application/json").body(body).when().put("/api/players/" + id + "/visibility").then();
    }

    private void choose(String id, String visibility) {
        put(id, "{\"visibility\":\"" + visibility + "\"}").statusCode(200).body("visibility", is(visibility));
    }

    private boolean sees(String viewer, String target) {
        List<String> ids = Login.as(viewer).when().get("/api/players/nearby?radius=300")
                .then().statusCode(200).extract().jsonPath().getList("id");
        return ids.contains(target);
    }

    @Test
    void eachLevelShowsThePlayerToTheRightPeople() {
        String target = newPlayer(), friend = newPlayer(), stranger = newPlayer();
        friendships.createIfMissing(target, friend);

        choose(target, "EVERYONE");
        assertTrue(sees(friend, target));
        assertTrue(sees(stranger, target));
        choose(target, "FRIENDS");
        assertTrue(sees(friend, target), "Freund sieht mich");
        assertFalse(sees(stranger, target), "Fremder sieht mich nicht");
        choose(target, "NOBODY");
        assertFalse(sees(friend, target));
        assertFalse(sees(stranger, target));
    }

    @Test
    void strangersCannotChallengeSomeoneVisibleToFriendsOnly() {
        String target = newPlayer(), stranger = newPlayer();
        choose(target, "FRIENDS");
        assertFalse(PlayerRessources.isVisibleNow(players.findById(target), false, java.time.Instant.now()));
        assertThrows(BattleRejectedException.class, () -> battleService.createRequestedBattle(stranger, target, null, control.BattleMode.FRIENDLY_QUIZ));
    }

    @Test
    void nobodyIsMarkedAsAskedUntilTheyChoose() {
        String id = newPlayer();
        Login.as(id).when().get("/api/players/" + id).then().body("visibility", nullValue()).body("invisible", is(false));
        // alter Schalter: wirkt, zählt aber nicht als Antwort
        put(id, "{\"invisible\":true}").statusCode(200).body("invisible", is(true)).body("visibility", nullValue());
        assertEquals(MapVisibility.NOBODY, players.findById(id).effectiveVisibility());
        choose(id, "FRIENDS");
    }

    @Test
    void oldAppsShowFriendsOnlyAsInvisibleAndCanSwitchItOff() {
        String id = newPlayer();
        put(id, "{\"visibility\":\"FRIENDS\"}").statusCode(200).body("invisible", is(true));
        put(id, "{\"invisible\":false}").statusCode(200).body("invisible", is(false)).body("visibility", is("EVERYONE"));
        put(id, "{\"invisible\":true}").statusCode(200).body("visibility", is("NOBODY"));
    }

    @Test
    void unknownValuesAreRejectedAndChangeNothing() {
        String id = newPlayer();
        choose(id, "FRIENDS");
        for (String bad : List.of("\"ALL\"", "\"\"", "null", "1")) put(id, "{\"visibility\":" + bad + "}").statusCode(400);
        assertEquals(MapVisibility.FRIENDS, players.findById(id).effectiveVisibility());
    }

    @Test
    void foreignProfilesDoNotRevealTheChoice() {
        String target = newPlayer(), other = newPlayer();
        friendships.createIfMissing(target, other);
        choose(target, "FRIENDS");
        Login.as(other).when().get("/api/players/" + target).then().statusCode(200)
                .body("visibility", nullValue()).body("invisible", nullValue());
        Login.as(other).when().get("/api/players/nearby?radius=300").then().statusCode(200)
                .body("find { it.id == '" + target + "' }.visibility", nullValue());
    }

    @Test
    void movementIsAnnouncedOnlyToThoseWhoMaySeeThePlayer() throws Exception {
        String target = newPlayer(), friend = newPlayer(), stranger = newPlayer();
        friendships.createIfMissing(target, friend);
        choose(target, "FRIENDS");
        WsTestClient friendWs = WsTestClient.connect(wsUri, friend);
        WsTestClient strangerWs = WsTestClient.connect(wsUri, stranger);
        try {
            Thread.sleep(500);
            Login.as(target).contentType("application/json")
                    .body("{\"name\":\"x\",\"latitude\":" + LAT + ",\"longitude\":" + LON + "}")
                    .when().put("/api/players/" + target).then().statusCode(200);
            assertTrue(announced(friendWs, target), "Freund wird informiert");
            assertFalse(announced(strangerWs, target), "Fremder nicht");
        } finally {
            friendWs.close();
            strangerWs.close();
        }
    }

    private boolean announced(WsTestClient client, String target) throws InterruptedException {
        return client.awaitMatching("player-position-updated", m -> target.equals(m.path("playerId").asText()), 2) != null;
    }
}
