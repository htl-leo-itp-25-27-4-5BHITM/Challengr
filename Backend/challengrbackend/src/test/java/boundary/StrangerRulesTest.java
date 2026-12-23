package boundary;

import control.BattleMode;
import control.BattleRepository;
import control.FriendshipRepository;
import control.LocationPrivacy;
import control.PlayerRepository;
import control.PracticeBot;
import entity.Battle;
import entity.Player;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import io.quarkus.test.common.http.TestHTTPResource;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/** Schutz vor Fremden: nur aus der Nähe, höchstens 20 Anfragen pro Stunde, Pause nach Ablehnung, Mutproben nur unter Freunden. */
@QuarkusTest
class StrangerRulesTest {

    private static final double LAT = 47.5, LON = 15.5;
    private static final String UNREACHABLE = "Dieser Spieler ist nicht erreichbar";

    @TestHTTPResource("/ws/game")
    URI wsUri;

    @Inject
    BattleService battleService;

    @Inject
    BattleRepository battles;

    @Inject
    FriendshipRepository friendships;

    @Inject
    PlayerRepository players;

    @Inject
    EntityManager em;

    private String newPlayer(double lat, double lon) {
        String id = "stranger-" + System.nanoTime();
        Login.as(id).contentType("application/json")
                .body("{\"id\":\"" + id + "\",\"name\":\"" + id + "\",\"latitude\":" + lat + ",\"longitude\":" + lon + "}")
                .when().post("/api/players").then().statusCode(200);
        return id;
    }

    private void update(String id, Consumer<Player> change) {
        QuarkusTransaction.requiringNew().run(() -> change.accept(players.findById(id)));
    }

    private Battle challenge(String from, String to) {
        return battleService.createRequestedBattle(from, to, null, BattleMode.FRIENDLY_QUIZ);
    }

    private void assertUnreachable(String from, String to) {
        assertEquals(UNREACHABLE, assertThrows(BattleRejectedException.class, () -> challenge(from, to)).getMessage());
    }

    private void cancel(Battle battle) {
        battleService.updateStatus(battle.getId(), "CANCELLED");
    }

    @Test
    void strangersOnlyFromNearbyFriendsFromAnywhere() {
        String me = newPlayer(LAT, LON);
        cancel(challenge(me, newPlayer(LAT + 0.003, LON)));     // rund 330 m
        String far = newPlayer(LAT + 0.004, LON);               // rund 440 m
        assertUnreachable(me, far);
        friendships.createIfMissing(me, far);
        assertNotNull(challenge(me, far));
    }

    @Test
    void distanceUsesTheCoarsePositionOfTheOther() {
        String me = newPlayer(LAT, LON);
        // echt rund 383 m, gerundet auf 0,003° rund 334 m bzw. echt rund 395 m, gerundet auf 0,004° rund 445 m
        cancel(challenge(me, newPlayer(LAT + 0.00344, LON)));
        double lat = LAT + 0.00355;
        assertTrue(LocationPrivacy.distanceMeters(LAT, LON, lat, LON) < BattleService.STRANGER_MAX_DISTANCE_METERS);
        assertUnreachable(me, newPlayer(lat, LON));
    }

    @Test
    void invisibleInactiveOrUnlocatedPlayersAreUnreachableForStrangers() {
        String me = newPlayer(LAT, LON);
        String other = newPlayer(LAT, LON);
        update(other, p -> p.setInvisible(true));
        assertUnreachable(me, other);
        update(other, p -> { p.setInvisible(false); p.setLastSeenAt(Instant.now().minus(Duration.ofMinutes(6))); });
        assertUnreachable(me, other);
        update(other, p -> p.setLastSeenAt(Instant.now()));
        update(me, p -> { p.setLatitude(0); p.setLongitude(0); });
        assertUnreachable(me, other);
        update(me, p -> { p.setLatitude(LAT); p.setLongitude(LON); });
        assertNotNull(challenge(me, other));
    }

    @Test
    void playersStandingStillWithTheAppOpenStayReachable() throws Exception {
        String me = newPlayer(LAT, LON);
        String other = newPlayer(LAT, LON);
        WsTestClient online = WsTestClient.connect(wsUri, other);
        try {
            Thread.sleep(500);   // Verbinden setzt "zuletzt aktiv" im Hintergrund
            update(other, p -> p.setLastSeenAt(Instant.now().minus(Duration.ofMinutes(6))));
            cancel(challenge(me, other));
            update(other, p -> p.setInvisible(true));
            assertUnreachable(me, other);
        } finally {
            online.close();
        }
    }

    @Test
    void pauseAfterADeclineOnlyForTheChallengerAndOnlyForStrangers() {
        String me = newPlayer(LAT, LON);
        String other = newPlayer(LAT, LON);
        Battle battle = challenge(me, other);
        assertNotNull(battleService.transitionFromRequested(battle.getId(), "DECLINED", other));
        assertUnreachable(me, other);
        cancel(challenge(other, me));   // wer abgelehnt hat, darf selbst herausfordern

        QuarkusTransaction.requiringNew().run(() ->
                battles.findById(battle.getId()).setStatusChangedAt(LocalDateTime.now().minusMinutes(11)));
        Battle second = challenge(me, other);
        assertNotNull(battleService.transitionFromRequested(second.getId(), "DECLINED", other));
        friendships.createIfMissing(me, other);
        assertNotNull(challenge(me, other));
    }

    @Test
    void twentyRequestsPerHourToStrangersFriendsAndBotDoNotCount() {
        String me = newPlayer(LAT, LON);
        String other = newPlayer(LAT, LON);
        String friend = newPlayer(LAT, LON);
        friendships.createIfMissing(me, friend);
        cancel(challenge(me, friend));
        cancel(battleService.createRequestedBattle(me, PracticeBot.ID, null, BattleMode.RANKED_KNOWLEDGE));

        Battle first = challenge(me, other);
        cancel(first);
        for (int i = 1; i < BattleService.STRANGER_REQUESTS_PER_HOUR; i++) cancel(challenge(me, other));
        assertUnreachable(me, other);
        assertUnreachable(me, newPlayer(LAT, LON));
        cancel(challenge(me, friend));
        cancel(battleService.createRequestedBattle(me, PracticeBot.ID, null, BattleMode.RANKED_KNOWLEDGE));

        QuarkusTransaction.requiringNew().run(() ->
                battles.findById(first.getId()).setCreatedAt(LocalDateTime.now().minusMinutes(61)));
        assertNotNull(challenge(me, other));
    }

    @Test
    void daresOnlyBetweenFriends() {
        String me = newPlayer(LAT, LON);
        String other = newPlayer(LAT, LON);
        long dare = QuarkusTransaction.requiringNew().call(() -> em.createQuery(
                        "SELECT c FROM Challenges c WHERE c.challengeCategory.name = 'Mutprobe' ORDER BY c.id", entity.Challenges.class)
                .getResultStream().filter(c -> c.isActive() && !control.ChallengeRepository.isDisabled(c)).findFirst().orElseThrow().getId());
        assertEquals("Diese Challenge ist gerade nicht verfügbar", assertThrows(BattleRejectedException.class,
                () -> battleService.createRequestedBattle(me, other, dare, BattleMode.FRIENDLY)).getMessage());
        friendships.createIfMissing(me, other);
        assertNotNull(battleService.createRequestedBattle(me, other, dare, BattleMode.FRIENDLY));
    }
}
