package boundary;

import control.BanService;
import control.KeycloakAdminTokenClient;
import control.KeycloakAdminUserClient;
import entity.Player;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

/** Bann: Admin sperrt und entsperrt (Keycloak-Konto mit), Gesperrte kommen an keine API mehr, abgelaufene Banns lösen sich. */
@QuarkusTest
@TestProfile(BanTest.WithKeycloak.class)
class BanTest {

    /** Keycloak-Zugang gesetzt; Scheduler aus, sonst entbannt er mitten im Test. */
    public static class WithKeycloak implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "challengr.keycloak.admin.client-id", "test-client",
                    "challengr.keycloak.admin.client-secret", "test-secret",
                    "quarkus.scheduler.enabled", "false");
        }
    }

    /** Statt Keycloak: merkt sich, welche Konten an, aus oder gelöscht sind. */
    static class FakeKeycloak implements KeycloakAdminTokenClient, KeycloakAdminUserClient {
        final Map<String, Boolean> enabled = new ConcurrentHashMap<>();
        final Set<String> deleted = ConcurrentHashMap.newKeySet();
        volatile boolean down;

        @Override
        public KeycloakAdminTokenClient.TokenResponse token(String realm, String grantType, String clientId, String clientSecret) {
            if (down) throw new WebApplicationException(503);
            return new KeycloakAdminTokenClient.TokenResponse("fake-token", 60, "Bearer");
        }

        @Override
        public KeycloakAdminUserClient.UserRepresentation getUser(String authorization, String realm, String userId) {
            return new KeycloakAdminUserClient.UserRepresentation(userId, userId, enabled.getOrDefault(userId, true), true);
        }

        @Override
        public void updateUser(String authorization, String realm, String userId, KeycloakAdminUserClient.UserRepresentation body) {
            enabled.put(userId, body.enabled());
        }

        @Override
        public void deleteUser(String authorization, String realm, String userId) {
            deleted.add(userId);
        }
    }

    @TestHTTPResource("/ws/game")
    URI wsUri;

    @Inject
    BanService banService;

    @Inject
    EntityManager em;

    FakeKeycloak keycloak;

    @BeforeEach
    void fake() {
        keycloak = new FakeKeycloak();
        QuarkusMock.installMockForType(keycloak, KeycloakAdminTokenClient.class, RestClient.LITERAL);
        QuarkusMock.installMockForType(keycloak, KeycloakAdminUserClient.class, RestClient.LITERAL);
    }

    private String newPlayer(String prefix) {
        String id = prefix + "-" + System.nanoTime();
        Login.as(id).contentType("application/json")
                .body("{\"id\":\"" + id + "\",\"name\":\"" + id + "\",\"latitude\":48.3,\"longitude\":14.3}")
                .when().post("/api/players").then().statusCode(200);
        return id;
    }

    private void ban(String id, long seconds) {
        Login.admin().contentType("application/json").body("{\"durationSeconds\":" + seconds + ",\"reason\":\"Beleidigung\"}")
                .when().post("/api/admin/players/" + id + "/ban").then().statusCode(200);
    }

    /** Irgendein Endpunkt ohne eigene Bann-Prüfung – hier greift nur der Filter. */
    private int ownItemsStatus(String id) {
        return Login.as(id).when().get("/api/shop/players/" + id + "/items").statusCode();
    }

    private Instant banUntil(String id) {
        return QuarkusTransaction.requiringNew().call(() -> em.find(Player.class, id).getBanUntil());
    }

    private void seedExpiredBan(String id) {
        QuarkusTransaction.requiringNew().run(() -> {
            Player p = em.find(Player.class, id);
            p.setBanUntil(Instant.now().minusSeconds(60));
            p.setBanReason("abgelaufen");
        });
        keycloak.enabled.put(id, false);
    }

    @Test
    void onlyAdminsMayBan() {
        String p = newPlayer("ban-no");
        given().contentType("application/json").body("{\"durationSeconds\":60}")
                .when().post("/api/admin/players/" + p + "/ban").then().statusCode(401);
        Login.as(p).contentType("application/json").body("{\"durationSeconds\":60}")
                .when().post("/api/admin/players/" + p + "/ban").then().statusCode(403);
        Login.as(p).contentType("application/json").when().post("/api/admin/players/" + p + "/unban").then().statusCode(403);
    }

    @Test
    void banLocksOutOfApiAndKeycloak() {
        String p = newPlayer("ban-lock");
        assertEquals(200, ownItemsStatus(p));

        Login.admin().contentType("application/json").body("{\"durationSeconds\":3600,\"reason\":\"Beleidigung\"}")
                .when().post("/api/admin/players/" + p + "/ban").then().statusCode(200)
                .body("id", is(p)).body("banUntil", notNullValue()).body("banReason", is("Beleidigung"));

        assertEquals(false, keycloak.enabled.get(p));
        Login.as(p).when().get("/api/shop/players/" + p + "/items").then().statusCode(403)
                .body("error", is("banned")).body("banReason", is("Beleidigung"));
    }

    @Test
    void banNeedsPositiveDurationAndKnownPlayer() {
        String p = newPlayer("ban-bad");
        Login.admin().contentType("application/json").body("{\"durationSeconds\":0}")
                .when().post("/api/admin/players/" + p + "/ban").then().statusCode(400);
        Login.admin().contentType("application/json").body("{\"durationSeconds\":-5}")
                .when().post("/api/admin/players/" + p + "/ban").then().statusCode(400);
        Login.admin().contentType("application/json").body("{\"durationSeconds\":60}")
                .when().post("/api/admin/players/gibts-nicht/ban").then().statusCode(404);
        Login.admin().contentType("application/json").when().post("/api/admin/players/gibts-nicht/unban").then().statusCode(404);
        assertNull(banUntil(p));
    }

    @Test
    void unbanLetsPlayerBackIn() {
        String p = newPlayer("ban-un");
        ban(p, 3600);
        assertEquals(403, ownItemsStatus(p));

        Login.admin().contentType("application/json").when().post("/api/admin/players/" + p + "/unban").then().statusCode(200)
                .body("banUntil", nullValue()).body("banReason", nullValue());
        assertEquals(true, keycloak.enabled.get(p));
        assertEquals(200, ownItemsStatus(p));
    }

    @Test
    void banWithoutReasonStillBlocks() {
        String p = newPlayer("ban-noreason");
        Login.admin().contentType("application/json").body("{\"durationSeconds\":3600}")
                .when().post("/api/admin/players/" + p + "/ban").then().statusCode(200);
        Login.as(p).when().get("/api/shop/players/" + p + "/items").then().statusCode(403)
                .body("error", is("banned"));
    }

    @Test
    void keycloakDownMeansNoHalfBan() {
        String p = newPlayer("ban-down");
        keycloak.down = true;
        Login.admin().contentType("application/json").body("{\"durationSeconds\":3600}")
                .when().post("/api/admin/players/" + p + "/ban").then().statusCode(500)
                .body("error", is("ban_failed"));
        // Datenbank zurückgerollt: kein Bann, der nur halb gilt
        assertNull(banUntil(p));
        assertEquals(200, ownItemsStatus(p));
    }

    @Test
    void expiredBanNoLongerBlocksAndIsLifted() {
        String p = newPlayer("ban-exp");
        seedExpiredBan(p);
        assertEquals(200, ownItemsStatus(p));

        banService.unbanExpired();
        assertNull(banUntil(p));
        assertEquals(true, keycloak.enabled.get(p));
    }

    @Test
    void keycloakDownDuringUnbanKeepsBanForNextRun() {
        String p = newPlayer("ban-retry");
        seedExpiredBan(p);

        keycloak.down = true;
        banService.unbanExpired();
        assertNotNull(banUntil(p), "sonst bliebe das Keycloak-Konto für immer gesperrt");
        assertEquals(false, keycloak.enabled.get(p));

        keycloak.down = false;
        banService.unbanExpired();
        assertNull(banUntil(p));
        assertEquals(true, keycloak.enabled.get(p));
    }

    @Test
    void banClosesGameConnectionAndRefusesNewOnes() throws Exception {
        String p = newPlayer("ban-ws");
        WsTestClient ws = WsTestClient.connect(wsUri, p);
        assertTrue(ws.session.isOpen());

        ban(p, 3600);
        waitUntilClosed(ws);
        assertFalse(ws.session.isOpen(), "der Bann trennt die offene Verbindung");

        WsTestClient again = WsTestClient.connect(wsUri, p);
        waitUntilClosed(again);
        assertFalse(again.session.isOpen(), "eine neue Verbindung wird gleich wieder geschlossen");
    }

    private static void waitUntilClosed(WsTestClient c) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3000;
        while (c.session.isOpen() && System.currentTimeMillis() < deadline) Thread.sleep(50);
    }

    @Test
    void bannedPlayerMayStillDeleteAccount() {
        String p = newPlayer("ban-del");
        ban(p, 3600);
        Login.as(p).when().delete("/api/players/me").then().statusCode(204);
        assertTrue(keycloak.deleted.contains(p));
    }
}
