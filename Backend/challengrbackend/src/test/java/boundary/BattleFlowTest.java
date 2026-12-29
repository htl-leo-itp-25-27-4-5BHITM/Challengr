package boundary;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import control.BattleRepository;
import control.ChallengeRepository;
import control.ChallengeCategoriesRepository;
import entity.Battle;
import entity.Challenges;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Battle-Ablauf: Anfrage → Annehmen/Ablehnen/Abbrechen/Ablaufen, plus das JSON,
 * das der Empfänger bekommt.
 */
@QuarkusTest
class BattleFlowTest {

    private static final String FROM = "demo-1";
    private static final String TO = "demo-2";

    @Inject
    control.FriendshipRepository friendships;

    @Inject
    BattleService battleService;

    @Inject
    BattleRepository battleRepository;

    @Inject
    ChallengeRepository challengeRepository;

    @Inject
    ChallengeCategoriesRepository categoriesRepository;

    @Inject
    control.PlayerRepository playerRepository;

    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * Jeder Test startet ohne offene Anfragen (pro Spielerpaar ist nur eine erlaubt)
     * und ohne laufende Battles (wer im Battle ist, kann nicht herausgefordert werden).
     */
    @BeforeEach
    void closeOpenRequests() {
        // Freunde: die Regeln für Fremde (Nähe, Limits) prüft StrangerRulesTest
        friendships.createIfMissing(FROM, TO);
        QuarkusTransaction.requiringNew().run(() -> battleRepository.update(
                "status = 'EXPIRED' where status not in ('DONE','EXPIRED','CANCELLED','DECLINED','ABANDONED')"));
    }

    private Battle newRequest() {
        return battleService.createRequestedBattle(FROM, TO, 1L);
    }

    private String statusOf(Long battleId) {
        return battleService.findById(battleId).getStatus();
    }

    private void ageBattle(Long battleId, int seconds) {
        QuarkusTransaction.requiringNew().run(() ->
                battleRepository.findById(battleId)
                        .setCreatedAt(LocalDateTime.now().minusSeconds(seconds)));
    }

    // ---------------------------------------------------------------- payload

    @Test
    void requestPayloadContainsTheStoredChallenge() throws Exception {
        Battle battle = newRequest();
        Challenges stored = challengeRepository.findById(1L);

        JsonNode json = mapper.readTree(GameSocket.buildBattleRequestedPayload(battle, null));

        assertEquals("battle-requested", json.get("type").asText());
        assertEquals(battle.getId().longValue(), json.get("battleId").asLong());
        assertEquals(1L, json.get("challengeId").asLong());
        assertEquals(stored.getText(), json.get("challengeText").asText());
        assertEquals("Fitness", json.get("challengeCategory").asText());
        assertEquals(FROM, json.get("fromPlayerId").asText());
        assertEquals(TO, json.get("toPlayerId").asText());
        assertTrue(json.get("expiresInSeconds").asLong() > 0);
    }

    @Test
    void requestPayloadStaysValidJsonWithSpecialCharacters() throws Exception {
        String text = "Sag \"Hallo\"\nund dann \\ rennen\t los";
        Long challengeId = QuarkusTransaction.requiringNew().call(() -> {
            Challenges ch = new Challenges();
            ch.setText(text);
            ch.setChallengeCategory(categoriesRepository.findByName("Customer"));
            return challengeRepository.create(ch).getId();
        });

        Battle battle = battleService.createRequestedBattle(FROM, TO, challengeId);
        JsonNode json = mapper.readTree(GameSocket.buildBattleRequestedPayload(battle, null));

        assertEquals(text, json.get("challengeText").asText());
        assertEquals("Customer", json.get("challengeCategory").asText());
    }

    @Test
    void disabledPhotoChallengeCannotBeChosenForAFriendly() {
        Long photoId = QuarkusTransaction.requiringNew().call(() -> challengeRepository.getAllChallenges().stream()
                .filter(c -> c.getText().startsWith("Foto-Beweis")).findFirst().orElseThrow().getId());
        BattleRejectedException e = assertThrows(BattleRejectedException.class,
                () -> battleService.createRequestedBattle(FROM, TO, photoId));
        assertTrue(e.getMessage().contains("nicht verfügbar"));
    }

    @Test
    void trophiesNeverGoBelowZero() {
        entity.Player p = new entity.Player("x", 0, 0);
        p.setTrophies(-15);
        assertEquals(0, p.getTrophies());
    }

    // ------------------------------------------------------------- transitions

    @Test
    void receiverCanAcceptFreshRequest() {
        Battle battle = newRequest();

        assertNotNull(battleService.transitionFromRequested(battle.getId(), "ACCEPTED", TO));
        assertEquals("ACCEPTED", statusOf(battle.getId()));
    }

    @Test
    void acceptingWithdrawsOtherOwnRequests() {
        String third = "withdraw-" + System.nanoTime();
        QuarkusTransaction.requiringNew().run(() -> {
            entity.Player p = new entity.Player(third, 48.2683, 14.2514);
            p.setId(third);
            playerRepository.save(p);
        });
        friendships.createIfMissing(TO, third);
        Battle other = battleService.createRequestedBattle(TO, third, 1L);
        Battle accepted = newRequest();
        battleService.transitionFromRequested(accepted.getId(), "ACCEPTED", TO);

        assertEquals(java.util.List.of(other.getId()),
                battleService.withdrawOtherRequests(battleService.findById(accepted.getId())).stream().map(Battle::getId).toList());
        assertEquals("CANCELLED", statusOf(other.getId()));
        assertEquals("ACCEPTED", statusOf(accepted.getId()));
    }

    @Test
    void senderCannotAcceptOwnRequest() {
        Battle battle = newRequest();

        assertNull(battleService.transitionFromRequested(battle.getId(), "ACCEPTED", FROM));
        assertEquals("REQUESTED", statusOf(battle.getId()));
    }

    @Test
    void senderCanCancelAndReceiverCanNoLongerAccept() {
        Battle battle = newRequest();

        assertNotNull(battleService.transitionFromRequested(battle.getId(), "CANCELLED", FROM));
        assertNull(battleService.transitionFromRequested(battle.getId(), "ACCEPTED", TO));
        assertEquals("CANCELLED", statusOf(battle.getId()));
    }

    @Test
    void receiverCannotCancel() {
        Battle battle = newRequest();

        assertNull(battleService.transitionFromRequested(battle.getId(), "CANCELLED", TO));
        assertEquals("REQUESTED", statusOf(battle.getId()));
    }

    @Test
    void cannotCancelAfterAccept() {
        Battle battle = newRequest();
        battleService.transitionFromRequested(battle.getId(), "ACCEPTED", TO);

        assertNull(battleService.transitionFromRequested(battle.getId(), "CANCELLED", FROM));
        assertEquals("ACCEPTED", statusOf(battle.getId()));
    }

    @Test
    void acceptingExpiredRequestFails() {
        Battle battle = newRequest();
        ageBattle(battle.getId(), (int) BattleService.REQUEST_TIMEOUT.toSeconds() + 5);

        assertNull(battleService.transitionFromRequested(battle.getId(), "ACCEPTED", TO));
        assertEquals("EXPIRED", statusOf(battle.getId()));
    }

    // ------------------------------------------------------ expiry + delivery

    @Test
    void staleRequestsExpire() {
        Battle stale = newRequest();
        ageBattle(stale.getId(), (int) BattleService.REQUEST_TIMEOUT.toSeconds() + 5);
        Battle fresh = newRequest();

        battleService.expireStaleRequests(LocalDateTime.now());

        // (der Scheduler kann schon vorher gelaufen sein – Ergebnis ist dasselbe)
        assertEquals("EXPIRED", statusOf(stale.getId()));
        assertEquals("REQUESTED", statusOf(fresh.getId()));
    }

    @Test
    void pendingRequestsAreRedeliveredOnlyWhileValid() {
        Battle old = newRequest();
        ageBattle(old.getId(), (int) BattleService.REQUEST_TIMEOUT.toSeconds() + 5);
        Battle cancelled = newRequest();
        battleService.transitionFromRequested(cancelled.getId(), "CANCELLED", FROM);
        Battle fresh = newRequest();

        var pendingIds = battleService.findPendingRequestsFor(TO, LocalDateTime.now())
                .stream().map(Battle::getId).toList();

        assertTrue(pendingIds.contains(fresh.getId()));
        assertFalse(pendingIds.contains(old.getId()));
        assertFalse(pendingIds.contains(cancelled.getId()));
        assertTrue(battleService.findPendingRequestsFor(FROM, LocalDateTime.now()).stream()
                .noneMatch(b -> b.getId().equals(fresh.getId())), "Nur an den Empfänger");
    }

    // ------------------------------------------------------ Regeln (Punkt 4)

    @Test
    void cannotChallengeYourself() {
        BattleRejectedException e = assertThrows(BattleRejectedException.class,
                () -> battleService.createRequestedBattle(FROM, FROM, 1L));
        assertTrue(e.getMessage().contains("selbst"));
    }

    @Test
    void onlyOneOpenRequestPerPair() {
        newRequest();

        assertThrows(BattleRejectedException.class, () -> battleService.createRequestedBattle(FROM, TO, 1L));
        assertThrows(BattleRejectedException.class, () -> battleService.createRequestedBattle(TO, FROM, 1L),
                "Auch in die andere Richtung");
    }

    @Test
    void newRequestAllowedAfterCancelOrExpiry() {
        Battle first = newRequest();
        battleService.transitionFromRequested(first.getId(), "CANCELLED", FROM);
        Battle second = newRequest();

        ageBattle(second.getId(), (int) BattleService.REQUEST_TIMEOUT.toSeconds() + 5);
        assertNotNull(newRequest(), "Abgelaufene Anfrage blockiert nicht");
    }

    // ------------------------------------------------ Ergebnis (Punkte 2 + 3)

    @Test
    void battleCanOnlyBeFinishedOnce() {
        Battle battle = newRequest();
        battleService.transitionFromRequested(battle.getId(), "ACCEPTED", TO);

        assertTrue(battleService.markDone(battle.getId()));
        assertFalse(battleService.markDone(battle.getId()), "Zweite Auswertung muss abgelehnt werden");
    }

    @Test
    void winnerIsChosenByIdEvenWithSameNames() {
        String[] ids = QuarkusTransaction.requiringNew().call(() -> {
            var a = new entity.Player("Max", 14.25, 48.26);
            a.setId("same-name-a");
            var b = new entity.Player("Max", 14.25, 48.26);
            b.setId("same-name-b");
            playerRepository.createPlayer(a);
            playerRepository.createPlayer(b);
            return new String[] { a.getId(), b.getId() };
        });

        friendships.createIfMissing(ids[0], ids[1]);
        Battle battle = battleService.createRequestedBattle(ids[0], ids[1], null, control.BattleMode.RANKED_REALLIFE);
        battleService.finalizeResult(battle.getId(), ids[1]);

        Battle done = battleService.findById(battle.getId());
        assertEquals(ids[1], done.getWinner().getId());
        assertTrue(done.getWinnerPointsDelta() > 0);
        assertTrue(done.getLoserPointsDelta() < 0);
    }

    @Test
    void leagueNeverDrawsSprintOrDisabledChallenges() {
        for (int i = 0; i < 40; i++) {
            Battle battle = battleService.createRequestedBattle(FROM, TO, null, control.BattleMode.RANKED_REALLIFE);
            String text = battle.getChallenge().getText();
            assertFalse(text.startsWith("Sprint-Challenge") || text.startsWith("Check-In-Spot") || text.startsWith("Foto-Beweis"), text);
            battleService.updateStatus(battle.getId(), "CANCELLED");
        }
    }

    @Test
    void requestCannotBeFinishedBeforeAccept() {
        Battle battle = newRequest();

        assertFalse(battleService.markDone(battle.getId()));
        assertEquals("REQUESTED", statusOf(battle.getId()));
    }

    // --------------------------------------------- hängende Battles (Punkt 3)

    private void setStatusChangedAgo(Long battleId, int minutes) {
        QuarkusTransaction.requiringNew().run(() ->
                battleRepository.findById(battleId).setStatusChangedAt(LocalDateTime.now().minusMinutes(minutes)));
    }

    @Test
    void stuckAcceptedBattleIsAbandoned() {
        Battle battle = newRequest();
        battleService.transitionFromRequested(battle.getId(), "ACCEPTED", TO);
        setStatusChangedAgo(battle.getId(), 11);

        battleService.abandonStaleBattles(LocalDateTime.now());

        assertEquals("ABANDONED", statusOf(battle.getId()));
        assertFalse(battleService.markDone(battle.getId()), "Abgebrochenes Battle bekommt kein Ergebnis mehr");
    }

    @Test
    void activeBattleWithRecentProgressStays() {
        Battle battle = newRequest();
        battleService.transitionFromRequested(battle.getId(), "ACCEPTED", TO);
        setStatusChangedAgo(battle.getId(), 11);
        battleService.updateStatus(battle.getId(), "CHECKIN_DONE"); // Fortschritt → Zeit neu

        battleService.abandonStaleBattles(LocalDateTime.now());

        assertEquals("CHECKIN_DONE", statusOf(battle.getId()));
    }

    @Test
    void finishedAndOpenBattlesAreNotAbandoned() {
        Battle done = newRequest();
        battleService.transitionFromRequested(done.getId(), "ACCEPTED", TO);
        battleService.markDone(done.getId());
        setStatusChangedAgo(done.getId(), 60);

        Battle open = newRequest();
        setStatusChangedAgo(open.getId(), 60);

        battleService.abandonStaleBattles(LocalDateTime.now());

        assertEquals("DONE", statusOf(done.getId()));
        assertNotEquals("ABANDONED", statusOf(open.getId()), "Anfragen laufen über ihr eigenes Timeout ab");
    }

    @Test
    void statusChangeUpdatesTimestamp() {
        Battle battle = newRequest();
        setStatusChangedAgo(battle.getId(), 30);

        battleService.transitionFromRequested(battle.getId(), "ACCEPTED", TO);

        LocalDateTime changed = battleService.findById(battle.getId()).getStatusChangedAt();
        assertTrue(changed.isAfter(LocalDateTime.now().minusMinutes(1)));
    }

    @Test
    void finalStatusesAreRecognized() {
        for (String s : java.util.List.of("DONE", "EXPIRED", "CANCELLED", "DECLINED", "ABANDONED")) {
            assertTrue(BattleService.isFinal(s), s);
        }
        for (String s : java.util.List.of("REQUESTED", "ACCEPTED", "CHECKIN_DONE", "DONE_SURRENDER")) {
            assertFalse(BattleService.isFinal(s), s);
        }
        assertFalse(BattleService.isFinal(null));
    }
}
