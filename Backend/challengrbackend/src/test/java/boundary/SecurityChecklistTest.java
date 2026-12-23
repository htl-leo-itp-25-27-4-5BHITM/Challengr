package boundary;

import control.PlayerRepository;
import entity.Player;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Abnahme der TestFlight-Checkliste (docs/audit/TESTFLIGHT_SECURITY_CHECKLIST.md):
 * A2 Login + eigene Daten, A3 Admin-Endpoints, A5 Standortschutz.
 */
@QuarkusTest
class SecurityChecklistTest {

    private static final double LAT = 47.5, LON = 13.5; // abseits der Demo-Spieler

    @Inject
    PlayerRepository playerRepository;

    private String newPlayer(String prefix, double lat, double lon) {
        String id = prefix + "-" + System.nanoTime();
        Login.as(id).contentType("application/json")
                .body("{\"id\":\"" + id + "\",\"name\":\"" + id + "\",\"latitude\":" + lat + ",\"longitude\":" + lon + "}")
                .when().post("/api/players").then().statusCode(200);
        return id;
    }

    private void setPoints(String id, int points) {
        QuarkusTransaction.requiringNew().run(() -> playerRepository.findById(id).setPoints(points));
    }

    private int points(String id) {
        return QuarkusTransaction.requiringNew().call(() -> playerRepository.findById(id).getPoints());
    }

    // ------------------------------------------------------------------ A2

    @Test
    void withoutLoginEverythingPersonalIs401() {
        String a = newPlayer("a2-anon", LAT, LON);
        given().contentType("application/json").body("{\"name\":\"x\",\"latitude\":1,\"longitude\":1}")
                .when().put("/api/players/" + a).then().statusCode(401);
        given().when().get("/api/players/nearby?radius=200").then().statusCode(401);
        given().when().get("/api/friends/list?playerId=" + a).then().statusCode(401);
        given().contentType("application/json").body("{\"itemCode\":\"x\"}")
                .when().post("/api/shop/players/" + a + "/purchase").then().statusCode(401);
        // bewusst öffentlich: Stammdaten
        given().when().get("/api/ranks").then().statusCode(200);
        given().when().get("/api/challenges/categories").then().statusCode(200);
        given().when().get("/api/shop/items").then().statusCode(200);
    }

    @Test
    void foreignAccountsCannotBeChanged() {
        String a = newPlayer("a2-a", LAT, LON);
        String b = newPlayer("a2-b", LAT, LON);

        Login.as(a).contentType("application/json").body("{\"name\":\"gehackt\",\"latitude\":1,\"longitude\":1}")
                .when().put("/api/players/" + b).then().statusCode(403);
        Login.as(a).contentType("application/json").body("{\"status\":\"x\",\"badges\":[]}")
                .when().put("/api/players/" + b + "/profile").then().statusCode(403);
        Login.as(a).contentType("application/json").body("{\"character\":\"junge\"}")
                .when().put("/api/players/" + b + "/character").then().statusCode(403);
        Login.as(a).contentType("application/json").body("{\"id\":\"" + b + "\",\"name\":\"x\"}")
                .when().post("/api/players").then().statusCode(403);
        Login.as(a).when().get("/api/friends/gifts/incoming?playerId=" + b).then().statusCode(403);
        Login.as(a).contentType("application/json").when().post("/api/friends/gifts/1/claim?playerId=" + b).then().statusCode(403);

        // eigenes Konto geht
        Login.as(a).contentType("application/json").body("{\"name\":\"" + a + "\",\"latitude\":" + LAT + ",\"longitude\":" + LON + "}")
                .when().put("/api/players/" + a).then().statusCode(200);
    }

    @Test
    void shoppingForSomeoneElseIsForbiddenAndCostsNothing() {
        String a = newPlayer("a2-shop-a", LAT, LON);
        String b = newPlayer("a2-shop-b", LAT, LON);
        setPoints(b, 5000);
        String item = given().when().get("/api/shop/items").then().statusCode(200).extract().path("[0].code");

        Login.as(a).contentType("application/json").body("{\"itemCode\":\"" + item + "\"}")
                .when().post("/api/shop/players/" + b + "/purchase").then().statusCode(403);
        assertEquals(5000, points(b), "Münzstand von B bleibt gleich");

        setPoints(a, 5000);
        Login.as(a).contentType("application/json").body("{\"itemCode\":\"" + item + "\"}")
                .when().post("/api/shop/players/" + a + "/purchase").then().statusCode(200);
        assertTrue(points(a) < 5000, "eigener Kauf funktioniert");
    }

    @Test
    void createIgnoresPointsAndBansFromTheClient() {
        String id = "a2-cheat-" + System.nanoTime();
        Login.as(id).contentType("application/json")
                .body("{\"id\":\"" + id + "\",\"name\":\"x\",\"points\":999999,\"trophies\":99999,\"latitude\":1,\"longitude\":1}")
                .when().post("/api/players").then().statusCode(200)
                .body("points", is(200)).body("trophies", is(200));
    }

    // ------------------------------------------------------------------ A3

    @Test
    void adminEndpointsNeedTheAdminRole() {
        String victim = newPlayer("a3-victim", LAT, LON);
        String ban = "{\"durationSeconds\":3600,\"reason\":\"test\"}";

        given().contentType("application/json").body(ban).when().post("/api/admin/players/" + victim + "/ban").then().statusCode(401);
        Login.as(victim).contentType("application/json").body(ban).when().post("/api/admin/players/" + victim + "/ban").then().statusCode(403);
        given().when().get("/api/admin/erd").then().statusCode(401);
        Login.as(victim).when().get("/api/admin/erd").then().statusCode(403);
        Login.as(victim).when().get("/api/admin/erd/table/player").then().statusCode(403);

        Login.admin().when().get("/api/admin/erd").then().statusCode(200);
    }

    // ------------------------------------------------------------------ A5

    @Test
    void nearbyIsLimitedToTheOwnSurroundingsWithRoundedCoordinates() {
        String me = newPlayer("a5-me", 46.60000, 14.30000);
        String close = newPlayer("a5-close", 46.60031, 14.30017);   // ~38 m
        String far = newPlayer("a5-far", 46.62000, 14.30000);       // ~2,2 km

        // riesiger Radius und fremder Mittelpunkt werden ignoriert
        List<Map<String, Object>> list = Login.as(me)
                .when().get("/api/players/nearby?playerId=" + far + "&latitude=46.62&longitude=14.3&radius=100000")
                .then().statusCode(200).extract().jsonPath().getList("$");

        assertTrue(list.stream().anyMatch(p -> close.equals(p.get("id"))), "Spieler in 300 m sichtbar");
        assertTrue(list.stream().noneMatch(p -> far.equals(p.get("id"))), "Spieler in 2 km nicht sichtbar");
        Map<String, Object> c = list.stream().filter(p -> close.equals(p.get("id"))).findFirst().orElseThrow();
        double lat = ((Number) c.get("latitude")).doubleValue();
        double lon = ((Number) c.get("longitude")).doubleValue();
        assertEquals(Math.round(lat * 1000), lat * 1000, 0.01, "auf 0.001° gerundet (JSON als float gelesen)");
        assertEquals(Math.round(lon * 1000), lon * 1000, 0.01, "auf 0.001° gerundet (JSON als float gelesen)");
        assertNotEquals(46.60031, lat, 1e-7, "nicht metergenau");
        assertNotEquals(14.30017, lon, 1e-7);
    }

    @Test
    void invisibleAndInactivePlayersDoNotShowUp() {
        String me = newPlayer("a5-me2", 46.70000, 14.40000);
        String hidden = newPlayer("a5-hidden", 46.70010, 14.40010);
        String gone = newPlayer("a5-gone", 46.70020, 14.40020);

        Login.as(hidden).contentType("application/json").body("{\"invisible\":true}")
                .when().put("/api/players/" + hidden + "/visibility").then().statusCode(200).body("invisible", is(true));
        Login.as(me).contentType("application/json").body("{\"invisible\":true}")
                .when().put("/api/players/" + hidden + "/visibility").then().statusCode(403);
        QuarkusTransaction.requiringNew().run(() ->
                playerRepository.findById(gone).setLastSeenAt(Instant.now().minus(Duration.ofMinutes(6))));

        List<String> ids = Login.as(me).when().get("/api/players/nearby?radius=300")
                .then().statusCode(200).extract().jsonPath().getList("id");
        assertFalse(ids.contains(hidden), "unsichtbar");
        assertFalse(ids.contains(gone), "seit über 5 Minuten inaktiv");
    }

    @Test
    void foreignProfilesHaveNoCoordinates() {
        String a = newPlayer("a5-prof-a", 46.8, 14.5);
        String b = newPlayer("a5-prof-b", 46.8, 14.5);
        Login.as(a).when().get("/api/players/" + b).then().statusCode(200)
                .body("latitude", nullValue()).body("longitude", nullValue());
        Login.as(b).when().get("/api/players/" + b).then().statusCode(200)
                .body("latitude", notNullValue());
    }

    // ------------------------------------------------------------------ N2: Standort trotz Rundung

    @Inject
    BattleService battleService;

    private void moveTo(String id, double lat, double lon) {
        Login.as(id).contentType("application/json").body("{\"name\":\"" + id + "\",\"latitude\":" + lat + ",\"longitude\":" + lon + "}")
                .when().put("/api/players/" + id).then().statusCode(200);
    }

    private boolean sees(String viewer, String target, double radius) {
        List<String> ids = Login.as(viewer).when().get("/api/players/nearby?radius=" + radius)
                .then().statusCode(200).extract().jsonPath().getList("id");
        return ids.contains(target);
    }

    /** Entfernung nur aus "sichtbar / nicht sichtbar" bei wechselndem Radius. */
    private double probeDistance(String viewer, String target, double lat, double lon) {
        moveTo(viewer, lat, lon);
        double lo = 1, hi = 300;
        while (hi - lo > 0.1) {
            double mid = (lo + hi) / 2;
            if (sees(viewer, target, mid)) hi = mid; else lo = mid;
        }
        return (lo + hi) / 2;
    }

    @Test
    void exactPositionCannotBeCalculatedFromNearbyQueries() {
        double cellLat = 46.9000, cellLon = 14.6000;                    // Mitte eines Rasterfelds
        double lat = cellLat + 0.00022, lon = cellLon + 0.00020;        // Opfer rund 29 m daneben
        String victim = newPlayer("n2-victim", lat, lon);
        String attacker = newPlayer("n2-attacker", 48.2, 16.37);        // sitzt in Wirklichkeit weit weg

        double mLat = 6371000 * Math.PI / 180, mLon = mLat * Math.cos(Math.toRadians(cellLat));
        double step = 100;                                              // Messpunkte: Mitte, 100 m östlich, 100 m nördlich
        double d0 = probeDistance(attacker, victim, cellLat, cellLon);
        double dE = probeDistance(attacker, victim, cellLat, cellLon + step / mLon);
        double dN = probeDistance(attacker, victim, cellLat + step / mLat, cellLon);
        double x = (d0 * d0 - dE * dE + step * step) / (2 * step);
        double y = (d0 * d0 - dN * dN + step * step) / (2 * step);
        double error = Math.hypot(x - 0.00020 * mLon, y - 0.00022 * mLat);

        System.out.printf("N2: Position aus nearby berechnet, Fehler %.2f m%n", error);
        assertTrue(error > 15, "Position lässt sich auf " + Math.round(error * 100) / 100.0 + " m genau berechnen");
    }

    // ------------------------------------------------------------------ N3: fremde Verläufe

    @Test
    void strangersCannotReadTheBattleHistory() {
        String owner = newPlayer("n3-owner", LAT, LON);
        String opponent = newPlayer("n3-opponent", LAT, LON);
        String stranger = newPlayer("n3-stranger", 48.2, 16.37);
        long challenge = given().when().get("/api/challenges/Fitness").then().statusCode(200).extract().jsonPath().getLong("[0].id");
        long battle = battleService.createRequestedBattle(owner, opponent, challenge).getId();
        battleService.updateStatus(battle, "DONE");

        Login.as(owner).when().get("/api/players/" + owner + "/battles").then().statusCode(200).body("size()", is(1));
        var foreign = Login.as(stranger).when().get("/api/players/" + owner + "/battles").then().extract();
        System.out.println("N3: Fremder bekommt " + foreign.statusCode() + " " + foreign.asString());
        assertEquals(403, foreign.statusCode());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"points-history", "streak", "log", "profile", "loudness-best", "points", "characters"})
    void strangersCannotReadPrivatePlayerData(String path) {
        String owner = newPlayer("n3-owner2", LAT, LON);
        String stranger = newPlayer("n3-stranger2", 48.2, 16.37);
        Login.as(owner).when().get("/api/players/" + owner + "/" + path).then().statusCode(200);
        Login.as(stranger).when().get("/api/players/" + owner + "/" + path).then().statusCode(403);
    }
}
