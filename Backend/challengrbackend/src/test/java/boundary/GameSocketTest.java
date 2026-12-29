package boundary;

import com.fasterxml.jackson.databind.JsonNode;
import control.BattleRepository;
import control.ChallengeRepository;
import control.PlayerRepository;
import entity.Challenges;
import entity.Player;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-End über echte WebSocket-Verbindungen.
 * demo-1 fordert demo-2 heraus; Spieler "3" ist verbunden, aber unbeteiligt.
 */
@QuarkusTest
class GameSocketTest {

    private static final String A = "demo-1";
    private static final String B = "demo-2";
    private static final String BYSTANDER = "3";

    @Inject
    control.FriendshipRepository friendships;

    @Inject
    control.StickerRepository stickers;

    @TestHTTPResource("/ws/game")
    URI wsUri;

    @Inject
    BattleRepository battleRepository;

    @Inject
    ChallengeRepository challengeRepository;

    @Inject
    PlayerRepository playerRepository;

    @Inject
    BattleRequestExpiryJob expiryJob;

    private final List<WsTestClient> clients = new ArrayList<>();

    private WsTestClient connect(String playerId) throws Exception {
        WsTestClient client = WsTestClient.connect(wsUri, playerId);
        clients.add(client);
        return client;
    }

    @BeforeEach
    void cleanState() {
        // Freunde: die Regeln für Fremde (Nähe, Limits) prüft StrangerRulesTest
        friendships.createIfMissing(A, B);
        friendships.createIfMissing(A, BYSTANDER);
        friendships.createIfMissing(B, BYSTANDER);
        // Eine echte Chaos-Stunde (z. B. Mega-Quiz mit 6 Fragen) soll die Tests nicht ändern: Riesen-Stunde ist nur Optik
        control.ChaosService.override = control.ChaosService.Rule.GIANTS;
        GameSocket.resetPositionThrottle();
        GameSocket.resultWait = GameSocket.DEFAULT_RESULT_WAIT;
        GameSocket.knowledgeTimeLimit = GameSocket.DEFAULT_KNOWLEDGE_TIME_LIMIT;
        GameSocket.quizRoundTime = GameSocket.DEFAULT_QUIZ_ROUND_TIME;
        GameSocket.quizRevealPause = GameSocket.DEFAULT_QUIZ_REVEAL;
        GameSocket.quizIntro = GameSocket.DEFAULT_QUIZ_INTRO;
        // Keine offenen oder laufenden Battles aus anderen Tests
        QuarkusTransaction.requiringNew().run(() -> battleRepository.update(
                "status = 'EXPIRED' where status not in ('DONE','EXPIRED','CANCELLED','DECLINED','ABANDONED')"));
        // Das Tageslimit pro Paar (RatedLimitTest) soll hier nicht greifen: frühere Battles auf vorgestern legen
        RatedLimitTest.forgetRated(battleRepository, A, B);
    }

    @AfterEach
    void disconnect() throws Exception {
        control.ChaosService.override = null;
        GameSocket.resultWait = GameSocket.DEFAULT_RESULT_WAIT;
        for (WsTestClient c : clients) c.close();
    }

    // ---------------------------------------------------------------- A4: nur mit Login

    @Test
    void connectionWithoutLoginIsRefused() throws Exception {
        WsTestClient anonymous;
        try {
            anonymous = WsTestClient.connect(wsUri, null, B, "");
        } catch (Exception refused) {
            return; // schon das Upgrade wird mit 401 abgelehnt
        }
        clients.add(anonymous);
        long deadline = System.currentTimeMillis() + 3000;
        while (anonymous.session.isOpen() && System.currentTimeMillis() < deadline) Thread.sleep(50);
        assertFalse(anonymous.session.isOpen(), "ohne Login wird die Verbindung geschlossen");
    }

    @Test
    void foreignPlayerIdInTheUrlDoesNotTakeOverTheSession() throws Exception {
        WsTestClient realB = connect(B);
        WsTestClient bystander = connect(BYSTANDER);
        // Angemeldet als A, aber ?playerId=B in der URL
        WsTestClient attacker = WsTestClient.connect(wsUri, A, B, "?playerId=" + B);
        clients.add(attacker);
        Thread.sleep(300);
        assertTrue(realB.session.isOpen(), "die Session von B bleibt bestehen");

        // Was der Angreifer schickt, gilt als A – auch mit gefälschtem fromId wird abgelehnt
        attacker.send("{\"type\":\"create-battle\",\"fromId\":\"" + B + "\",\"toId\":\"" + BYSTANDER + "\",\"challengeId\":1}");
        assertNotNull(attacker.await("battle-rejected", 3), "fremder Absender wird abgelehnt");
        assertNull(bystander.await("battle-requested", 1), "keine Anfrage im Namen von B");

        attacker.send("{\"type\":\"create-battle\",\"toId\":\"" + BYSTANDER + "\",\"challengeId\":1}");
        var request = bystander.await("battle-requested", 3);
        assertNotNull(request);
        assertEquals(A, request.path("fromPlayerId").asText(), "Session gehört dem angemeldeten Spieler A");
    }

    // ---------------------------------------------------------------- helpers

    private String create(long challengeId) {
        return "{\"type\":\"create-battle\",\"fromId\":\"" + A + "\",\"toId\":\"" + B + "\",\"challengeId\":" + challengeId + "}";
    }

    private static String status(long battleId, String status) {
        return "{\"type\":\"update-battle-status\",\"battleId\":" + battleId + ",\"status\":\"" + status + "\"}";
    }

    private long request(WsTestClient attacker, WsTestClient defender, long challengeId) throws Exception {
        attacker.send(create(challengeId));
        JsonNode requested = defender.await("battle-requested", 5);
        assertNotNull(requested, "Empfänger bekommt die Anfrage");
        return requested.get("battleId").asLong();
    }

    private long createAcceptedBattle(WsTestClient attacker, WsTestClient defender, long challengeId) throws Exception {
        long battleId = request(attacker, defender, challengeId);
        defender.send(status(battleId, "ACCEPTED"));
        assertNotNull(attacker.awaitStatus("ACCEPTED", 5));
        return battleId;
    }

    private long createAcceptedBattle(WsTestClient attacker, WsTestClient defender) throws Exception {
        return createAcceptedBattle(attacker, defender, 1L);
    }

    private String createMode(String mode) {
        return "{\"type\":\"create-battle\",\"fromId\":\"" + A + "\",\"toId\":\"" + B + "\",\"mode\":\"" + mode + "\"}";
    }

    private long createAcceptedRanked(WsTestClient attacker, WsTestClient defender, String mode) throws Exception {
        attacker.send(createMode(mode));
        JsonNode requested = defender.await("battle-requested", 5);
        assertNotNull(requested);
        long battleId = requested.get("battleId").asLong();
        defender.send(status(battleId, "ACCEPTED"));
        assertNotNull(attacker.awaitStatus("ACCEPTED", 5));
        return battleId;
    }

    private static String quizAnswer(long battleId, int round, int index) {
        return "{\"type\":\"quiz-answer\",\"battleId\":" + battleId + ",\"round\":" + round + ",\"answerIndex\":" + index + "}";
    }

    private int correctIndexFor(long challengeId) {
        return QuarkusTransaction.requiringNew().call(() -> challengeRepository.findById(challengeId).getCorrectIndex());
    }

    private int trophies(String playerId) {
        return QuarkusTransaction.requiringNew().call(() -> playerRepository.findById(playerId).getTrophies());
    }

    private int points(String playerId) {
        return QuarkusTransaction.requiringNew().call(() -> playerRepository.findById(playerId).getPoints());
    }

    private long wissenChallengeId() {
        return challengeRepository.findChallengesByKat("Wissen").get(0).getId();
    }

    // ------------------------------------------------------- Ergebnis-Empfänger

    @Test
    void resultOnlyReachesTheTwoPlayers() throws Exception {
        WsTestClient attacker  = connect(A);
        WsTestClient defender  = connect(B);
        WsTestClient bystander = connect(BYSTANDER);

        long battleId = createAcceptedBattle(attacker, defender);

        // Angreifer gibt auf → Verteidiger gewinnt
        attacker.send(status(battleId, "DONE_SURRENDER"));

        JsonNode resultA = attacker.await("battle-result", 5);
        JsonNode resultD = defender.await("battle-result", 5);
        assertNotNull(resultA);
        assertNotNull(resultD);
        assertEquals(B, resultD.get("winnerId").asText());
        assertEquals(A, resultD.get("loserId").asText());

        assertNull(bystander.await("battle-result", 1), "Unbeteiligter Spieler darf kein Ergebnis bekommen");
    }

    @Test
    void resultIsDeliveredAfterReconnecting() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        long battleId = createAcceptedBattle(attacker, defender);

        defender.close();
        waitOffline(B);
        attacker.send(status(battleId, "DONE_SURRENDER"));
        assertNotNull(attacker.await("battle-result", 5));

        JsonNode late = connect(B).await("battle-result", 5);
        assertNotNull(late, "Ergebnis kommt nach dem Neuverbinden nach");
        assertEquals(battleId, late.get("battleId").asLong());
        assertEquals(B, late.get("winnerId").asText());

        // Wer es schon hat, bekommt es nicht noch einmal
        attacker.close();
        waitOffline(A);
        assertNull(connect(A).await("battle-result", 1));
    }

    @Test
    void newAppGetsTheResultAgainUntilItConfirms() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = WsTestClient.connect(wsUri, B, B, "?ack=1");
        clients.add(defender);
        long battleId = createAcceptedBattle(attacker, defender);
        attacker.send(status(battleId, "DONE_SURRENDER"));
        assertNotNull(defender.await("battle-result", 5));

        // Ohne Bestätigung könnte es unterwegs verloren gegangen sein
        defender.close();
        waitOffline(B);
        WsTestClient again = WsTestClient.connect(wsUri, B, B, "?ack=1");
        clients.add(again);
        assertNotNull(again.await("battle-result", 5));

        again.send("{\"type\":\"result-received\",\"battleId\":" + battleId + "}");
        Thread.sleep(300);
        again.close();
        waitOffline(B);
        WsTestClient last = WsTestClient.connect(wsUri, B, B, "?ack=1");
        clients.add(last);
        assertNull(last.await("battle-result", 1));
    }

    @Test
    void confirmedResultStaysAwayAfterRestart() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = WsTestClient.connect(wsUri, B, B, "?ack=1");
        clients.add(defender);
        long battleId = createAcceptedBattle(attacker, defender);
        attacker.send(status(battleId, "DONE_SURRENDER"));
        assertNotNull(defender.await("battle-result", 5));

        // Die App bestätigt sofort beim Empfang, nicht erst bei „Weiter“
        defender.send("{\"type\":\"result-received\",\"battleId\":" + battleId + "}");
        Thread.sleep(300);
        defender.close();
        waitOffline(B);
        WsTestClient restarted = WsTestClient.connect(wsUri, B, B, "?ack=1");
        clients.add(restarted);
        assertNull(restarted.await("battle-result", 1));
    }

    private static void waitOffline(String playerId) throws InterruptedException {
        for (int i = 0; i < 100 && GameSocket.isOnline(playerId); i++) Thread.sleep(50);
        assertFalse(GameSocket.isOnline(playerId));
    }

    @Test
    void surrenderInTheLeagueGivesTrophiesToTheOtherPlayer() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        int pointsBefore = points(B);
        int trophiesBefore = trophies(B);

        long battleId = createAcceptedRanked(attacker, defender, "RANKED_REALLIFE");
        attacker.send(status(battleId, "DONE_SURRENDER"));

        JsonNode result = defender.await("battle-result", 5);
        assertNotNull(result);
        assertEquals("RANKED_REALLIFE", result.get("mode").asText());
        int delta = result.get("winnerPointsDelta").asInt();
        assertTrue(delta > 0);
        assertEquals(trophiesBefore + delta, trophies(B), "Liga-Trophäen steigen");
        assertEquals(pointsBefore + delta, points(B), "Sieger bekommt den Gewinn auch als Punkte");
    }

    @Test
    void friendlyIsForNothing() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        int pointsBefore = points(B), trophiesBefore = trophies(B);

        long battleId = createAcceptedBattle(attacker, defender); // ohne Modus = Friendly
        attacker.send(status(battleId, "DONE_SURRENDER"));

        JsonNode result = defender.await("battle-result", 5);
        assertNotNull(result);
        assertEquals("FRIENDLY", result.get("mode").asText());
        assertEquals(B, result.get("winnerId").asText());
        assertEquals(0, result.get("winnerPointsDelta").asInt());
        assertEquals(pointsBefore, points(B));
        assertEquals(trophiesBefore, trophies(B));
    }

    @Test
    void friendlyBothFinishedIsADraw() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        long battleId = createAcceptedBattle(attacker, defender);

        attacker.send("{\"type\":\"friendly-finished\",\"battleId\":" + battleId + "}");
        assertNotNull(defender.await("opponent-finished", 5), "Gegner sieht, dass ich fertig bin");
        defender.send("{\"type\":\"friendly-finished\",\"battleId\":" + battleId + "}");

        JsonNode result = attacker.await("battle-result", 5);
        assertNotNull(result);
        assertEquals("DRAW", result.get("outcome").asText());
    }

    @Test
    void realLifeLeaguePicksAMeasuredChallenge() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        attacker.send(createMode("RANKED_REALLIFE"));
        JsonNode requested = defender.await("battle-requested", 5);
        assertNotNull(requested);
        assertEquals("RANKED_REALLIFE", requested.get("mode").asText());
        assertEquals("iPhone", requested.get("challengeCategory").asText(), "nur vom Handy gemessene Challenges");
    }

    @Test
    void knowledgeLeagueDoesNotRevealTheFirstQuestion() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        attacker.send(createMode("RANKED_KNOWLEDGE"));
        JsonNode requested = defender.await("battle-requested", 5);
        assertNotNull(requested);
        assertEquals("RANKED_KNOWLEDGE", requested.get("mode").asText());
        assertTrue(requested.get("challengeText").asText().startsWith("Quiz-Show"));
    }

    @Test
    void quizShowWithFourQuestionsAndSpeedPoints() throws Exception {
        GameSocket.quizIntro = Duration.ofMillis(50);
        GameSocket.quizRevealPause = Duration.ofMillis(50);
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        int knowledgeBefore = trophies(A);
        long battleId = createAcceptedRanked(attacker, defender, "RANKED_KNOWLEDGE");

        for (int round = 1; round <= 4; round++) {
            JsonNode qa = attacker.await("quiz-question", 5);
            JsonNode qb = defender.await("quiz-question", 5);
            assertNotNull(qa, "Frage " + round);
            assertNotNull(qb);
            assertEquals(round, qa.get("round").asInt());
            assertEquals(4, qa.get("rounds").asInt());
            assertFalse(qa.get("question").has("correctIndex"), "Antwort nicht mitschicken");
            int correct = correctIndexFor(qa.get("question").get("id").asLong());
            attacker.send(quizAnswer(battleId, round, correct));            // A immer richtig
            defender.send(quizAnswer(battleId, round, (correct + 1) % 4));  // B immer falsch
            JsonNode reveal = attacker.await("quiz-round-result", 5);
            assertNotNull(reveal);
            assertEquals(correct, reveal.get("correctIndex").asInt());
            assertTrue(reveal.get("answers").get(A).get("points").asInt() >= 100);
            assertEquals(0, reveal.get("answers").get(B).get("points").asInt());
            defender.await("quiz-round-result", 5);
        }

        JsonNode result = attacker.await("battle-result", 5);
        assertNotNull(result, "Nach 4 Fragen kommt das Ergebnis");
        assertEquals(A, result.get("winnerId").asText());
        assertEquals("RANKED_KNOWLEDGE", result.get("mode").asText());
        assertTrue(result.get("quiz").get("fromScore").asInt() >= 400);
        assertEquals(0, result.get("quiz").get("toScore").asInt());
        assertTrue(trophies(A) > knowledgeBefore, "Liga-Trophäen steigen (gemeinsamer Stand)");
    }

    @Test
    void repeatedQuizQuestionKnowsOwnAnswerButHidesOpponents() throws Exception {
        GameSocket.quizIntro = Duration.ofMillis(50);
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        long battleId = createAcceptedRanked(attacker, defender, "FRIENDLY_QUIZ");
        JsonNode first = attacker.await("quiz-question", 5);
        assertNotNull(first);
        assertFalse(first.has("ownAnswer"));
        assertNotNull(defender.await("quiz-question", 5));

        attacker.send(quizAnswer(battleId, 1, 2));
        assertNotNull(defender.await("quiz-opponent-answered", 5));

        attacker.close();
        JsonNode own = connect(A).await("quiz-question", 5);
        assertNotNull(own);
        assertEquals(2, own.path("ownAnswer").asInt(-1));
        assertFalse(own.get("opponentAnswered").asBoolean());

        defender.close();
        JsonNode other = connect(B).await("quiz-question", 5);
        assertNotNull(other);
        assertFalse(other.has("ownAnswer"), "die Antwort des Gegners bleibt geheim");
        assertTrue(other.get("opponentAnswered").asBoolean());
    }

    @Test
    void friendlyQuizShowCountsNoTrophies() throws Exception {
        GameSocket.quizIntro = Duration.ofMillis(50);
        GameSocket.quizRevealPause = Duration.ofMillis(50);
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        int before = trophies(A);
        long battleId = createAcceptedRanked(attacker, defender, "FRIENDLY_QUIZ");

        for (int round = 1; round <= 4; round++) {
            JsonNode qa = attacker.await("quiz-question", 5);
            assertNotNull(qa, "Frage " + round);
            assertNotNull(defender.await("quiz-question", 5));
            int correct = correctIndexFor(qa.get("question").get("id").asLong());
            attacker.send(quizAnswer(battleId, round, correct));
            defender.send(quizAnswer(battleId, round, (correct + 1) % 4));
            assertNotNull(attacker.await("quiz-round-result", 5));
            defender.await("quiz-round-result", 5);
        }

        JsonNode result = attacker.await("battle-result", 5);
        assertNotNull(result);
        assertEquals(A, result.get("winnerId").asText());
        assertEquals("FRIENDLY_QUIZ", result.get("mode").asText());
        assertEquals(0, result.get("winnerPointsDelta").asInt(), "Friendly: keine Trophäen");
        assertEquals(before, trophies(A));
    }

    @Test
    void quizShowInEnglishForEnglishAppSameAnswerOrder() throws Exception {
        GameSocket.quizIntro = Duration.ofMillis(50);
        GameSocket.quizRevealPause = Duration.ofMillis(50);
        WsTestClient attacker = WsTestClient.connect(wsUri, A, A, "?lang=en");
        clients.add(attacker);
        WsTestClient defender = connect(B);  // ältere App ohne lang → deutsch
        long battleId = createAcceptedRanked(attacker, defender, "FRIENDLY_QUIZ");

        int english = 0;
        for (int round = 1; round <= 4; round++) {
            JsonNode qa = attacker.await("quiz-question", 5).get("question");
            JsonNode qb = defender.await("quiz-question", 5).get("question");
            assertEquals(qb.get("id").asLong(), qa.get("id").asLong(), "dieselbe Frage");
            Challenges german = new Challenges(qb.get("text").asText(), null);
            german.setOptionA(qb.get("choices").get(0).asText());
            german.setOptionB(qb.get("choices").get(1).asText());
            german.setOptionC(qb.get("choices").get(2).asText());
            german.setOptionD(qb.get("choices").get(3).asText());
            var en = control.QuizTranslations.english(german);
            if (en != null) english++;
            assertEquals(en == null ? qb.get("text").asText() : en.text(), qa.get("text").asText());
            List<String> choices = new ArrayList<>();
            qa.get("choices").forEach(n -> choices.add(n.asText()));
            assertEquals(en == null ? List.of(german.getOptionA(), german.getOptionB(), german.getOptionC(), german.getOptionD())
                    : en.choices(), choices, "Antworten an derselben Stelle wie auf Deutsch");
            int correct = correctIndexFor(qa.get("id").asLong());
            attacker.send(quizAnswer(battleId, round, correct));
            defender.send(quizAnswer(battleId, round, (correct + 1) % 4));
            assertEquals(correct, attacker.await("quiz-round-result", 5).get("correctIndex").asInt());
            defender.await("quiz-round-result", 5);
        }
        assertTrue(english >= 3, "nur " + english + " von 4 Fragen auf Englisch");
        assertEquals(A, attacker.await("battle-result", 5).get("winnerId").asText());
    }

    @Test
    void quizRoundClosesWhenNobodyAnswers() throws Exception {
        GameSocket.quizIntro = Duration.ofMillis(50);
        GameSocket.quizRevealPause = Duration.ofMillis(50);
        GameSocket.quizRoundTime = Duration.ofMillis(200);
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        createAcceptedRanked(attacker, defender, "RANKED_KNOWLEDGE");
        JsonNode result = attacker.await("battle-result", 20);
        assertNotNull(result, "Quiz endet auch ohne Antworten");
        assertEquals("DRAW", result.get("outcome").asText());
    }

    @Test
    void quizPointsRewardSpeed() {
        assertEquals(150, GameSocket.quizPoints(true, 0, 15000));
        assertEquals(125, GameSocket.quizPoints(true, 7500, 15000));
        assertEquals(100, GameSocket.quizPoints(true, 20000, 15000));
        assertEquals(0, GameSocket.quizPoints(false, 100, 15000));
    }

    @Test
    void battleIsOnlyEvaluatedOnce() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        int before = points(B);

        long battleId = createAcceptedBattle(attacker, defender);

        // Beide geben gleichzeitig auf + Doppelklick
        attacker.send(status(battleId, "DONE_SURRENDER"));
        defender.send(status(battleId, "DONE_SURRENDER"));
        attacker.send(status(battleId, "DONE_SURRENDER"));

        JsonNode first = attacker.await("battle-result", 5);
        assertNotNull(first);
        Thread.sleep(1000);
        assertTrue(attacker.all("battle-result").isEmpty(), "Nur ein Ergebnis pro Battle");

        // Punkte genau einmal verbucht (egal wer gewonnen hat)
        int after = points(B);
        String winner = first.get("winnerId").asText();
        int expectedDelta = winner.equals(B) ? first.get("winnerPointsDelta").asInt() : first.get("loserPointsDelta").asInt();
        assertEquals(before + expectedDelta, after);
    }

    // ------------------------------------------------------------ Mess-Challenges

    @Inject
    jakarta.persistence.EntityManager em;

    /** Spieler → "Art Wert", so wie es dauerhaft gespeichert ist */
    private java.util.Map<String, String> savedMetrics(long battleId) {
        return QuarkusTransaction.requiringNew().call(() -> em
                .createQuery("SELECT m FROM BattleMetric m WHERE m.battleId = :b", entity.BattleMetric.class)
                .setParameter("b", battleId).getResultList().stream()
                .collect(java.util.stream.Collectors.toMap(entity.BattleMetric::getPlayerId, m -> m.getKind() + " " + m.getValue())));
    }

    @Test
    void onlyTheFirstPlausibleMetricIsSaved() throws Exception {
        GameSocket.resultWait = Duration.ofMillis(1500);
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        long battleId = createAcceptedBattle(attacker, defender, challengeStartingWith("Sprint-Challenge"));

        attacker.send("{\"type\":\"reaction-result\",\"battleId\":" + battleId + ",\"ms\":250}"); // falsche Art
        attacker.send("{\"type\":\"sprint-result\",\"battleId\":" + battleId + ",\"distance\":9999}");
        assertNotNull(attacker.await("battle-pending", 5));
        attacker.send("{\"type\":\"sprint-result\",\"battleId\":" + battleId + ",\"distance\":20}");

        assertNotNull(attacker.await("battle-result", 5));
        assertEquals(java.util.Map.of(A, "sprint 150.0"), savedMetrics(battleId), "begrenzt, einmal, nichts für den Stillen");
    }

    @Test
    void sprintWaitsForBothResults() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);

        long battleId = createAcceptedBattle(attacker, defender, challengeStartingWith("Sprint-Challenge"));

        attacker.send("{\"type\":\"sprint-result\",\"battleId\":" + battleId + ",\"distance\":5.0}");
        assertNotNull(attacker.await("battle-pending", 5), "Wer zuerst fertig ist, wartet");
        assertNull(defender.await("battle-result", 1), "Nach dem ersten Ergebnis wird noch nicht ausgewertet");

        defender.send("{\"type\":\"sprint-result\",\"battleId\":" + battleId + ",\"distance\":12.5}");
        JsonNode result = attacker.await("battle-result", 5);
        assertNotNull(result);
        assertEquals(B, result.get("winnerId").asText(), "Der Weitere gewinnt, nicht der Schnellere beim Senden");
        assertEquals(12.5, result.at("/metrics/sprint/winner").asDouble(), 0.001);
        assertEquals(5.0, result.at("/metrics/sprint/loser").asDouble(), 0.001);
        assertEquals(java.util.Map.of(A, "sprint 5.0", B, "sprint 12.5"), savedMetrics(battleId));
    }

    @Test
    void missingOpponentLosesAfterTimeout() throws Exception {
        GameSocket.resultWait = Duration.ofMillis(500);
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);

        long battleId = createAcceptedBattle(attacker, defender, challengeStartingWith("Kompass-Präzision"));
        attacker.send("{\"type\":\"compass-result\",\"battleId\":" + battleId + ",\"distance\":90.0}");

        JsonNode result = defender.await("battle-result", 5);
        assertNotNull(result, "Nach dem Timeout wird ausgewertet");
        assertEquals(A, result.get("winnerId").asText(), "Wer nichts schickt, verliert");
        assertTrue(result.path("metrics").isMissingNode(), "Ohne zweiten Wert keine Vergleichswerte");
    }

    @Test
    void equalShakesAreADrawWithoutPoints() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        int beforeA = points(A);
        int beforeB = points(B);

        long battleId = createAcceptedBattle(attacker, defender, challengeStartingWith("Shake-Challenge"));
        attacker.send("{\"type\":\"shake-result\",\"battleId\":" + battleId + ",\"shakes\":30}");
        defender.send("{\"type\":\"shake-result\",\"battleId\":" + battleId + ",\"shakes\":30}");

        JsonNode result = attacker.await("battle-result", 5);
        assertNotNull(result);
        assertTrue(result.get("winnerId").isNull());
        assertEquals("Unentschieden!", result.get("trashTalk").asText());
        assertEquals(beforeA, points(A));
        assertEquals(beforeB, points(B));
    }

    @Test
    void resultsForFinishedBattleAreIgnored() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);

        long battleId = createAcceptedBattle(attacker, defender, challengeStartingWith("Liegestütz"));
        attacker.send(status(battleId, "DONE_SURRENDER"));
        assertNotNull(attacker.await("battle-result", 5));

        attacker.send("{\"type\":\"pushup-result\",\"battleId\":" + battleId + ",\"reps\":50}");
        defender.send("{\"type\":\"pushup-result\",\"battleId\":" + battleId + ",\"reps\":10}");
        assertNull(attacker.await("battle-result", 1), "Fertiges Battle wird nicht nochmal ausgewertet");
    }

    // ------------------------------------------------------------------ Konflikt (Liegestütz-Gleichstand)

    @Test
    void equalPushupsAreAConflictThatNamesBothPlayers() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        int conflictsBefore = QuarkusTransaction.requiringNew().call(
                () -> playerRepository.findById(A).getConsecutiveConflicts());

        long battleId = createAcceptedBattle(attacker, defender, challengeStartingWith("Liegestütz"));
        attacker.send("{\"type\":\"pushup-result\",\"battleId\":" + battleId + ",\"reps\":20}");
        defender.send("{\"type\":\"pushup-result\",\"battleId\":" + battleId + ",\"reps\":20}");

        JsonNode result = attacker.await("battle-result", 5);
        assertNotNull(result);
        assertEquals("CONFLICT", result.get("outcome").asText());
        assertTrue(result.get("winnerId").isNull());
        assertEquals("Niemand", result.get("winnerName").asText());
        assertEquals(A, result.get("fromId").asText());
        assertEquals(B, result.get("toId").asText());
        assertNotEquals("Niemand", result.get("fromName").asText());
        assertNotEquals("Niemand", result.get("toName").asText());
        assertEquals(conflictsBefore + 1, (int) QuarkusTransaction.requiringNew().call(
                () -> playerRepository.findById(A).getConsecutiveConflicts()));
    }

    // ------------------------------------------------------------------ Wissen

    @Test
    void knowledgeQuestionDoesNotRevealTheAnswer() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);

        createAcceptedBattle(attacker, defender, wissenChallengeId());

        JsonNode question = defender.await("battle-question", 5);
        assertNotNull(question);
        assertEquals(4, question.at("/challenge/choices").size());
        assertTrue(question.at("/challenge/correctIndex").isMissingNode(), "Richtige Antwort darf nicht mitkommen");
    }

    @Test
    void wrongAnswerContinuesRightAnswerWins() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        long challengeId = wissenChallengeId();
        int correct = challengeRepository.findById(challengeId).getCorrectIndex();
        int wrong = (correct + 1) % 4;

        long battleId = createAcceptedBattle(attacker, defender, challengeId);

        attacker.send("{\"type\":\"battle-answer\",\"battleId\":" + battleId + ",\"answerIndex\":" + wrong + "}");
        assertNull(attacker.await("battle-result", 1), "Falsche Antwort beendet das Battle nicht");

        defender.send("{\"type\":\"battle-answer\",\"battleId\":" + battleId + ",\"answerIndex\":" + correct + "}");
        JsonNode result = attacker.await("battle-result", 5);
        assertNotNull(result);
        assertEquals(B, result.get("winnerId").asText());
    }

    private static String answer(long battleId, int index) {
        return "{\"type\":\"battle-answer\",\"battleId\":" + battleId + ",\"answerIndex\":" + index + "}";
    }

    @Test
    void bothWrongAnswersEndInADraw() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        long challengeId = wissenChallengeId();
        int correct = challengeRepository.findById(challengeId).getCorrectIndex();
        int before = points(A);

        long battleId = createAcceptedBattle(attacker, defender, challengeId);

        attacker.send(answer(battleId, (correct + 1) % 4));
        JsonNode feedback = attacker.await("battle-answer-feedback", 5);
        assertNotNull(feedback, "Spieler erfährt, dass seine Antwort falsch war");
        assertFalse(feedback.get("correct").asBoolean());

        defender.send(answer(battleId, (correct + 2) % 4));
        JsonNode result = defender.await("battle-result", 5);
        assertNotNull(result, "Beide falsch → das Battle endet trotzdem");
        assertTrue(result.get("winnerId").isNull(), "Unentschieden: kein Gewinner");
        assertEquals("DRAW", result.get("outcome").asText());
        assertEquals(0, result.get("winnerPointsDelta").asInt());
        assertNotNull(attacker.await("battle-result", 5));
        assertEquals(before, points(A), "Unentschieden ändert keine Punkte");
    }

    @Test
    void onlyTheFirstAnswerCounts() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        long challengeId = wissenChallengeId();
        int correct = challengeRepository.findById(challengeId).getCorrectIndex();

        long battleId = createAcceptedBattle(attacker, defender, challengeId);

        // Durchprobieren: erst falsch, dann richtig
        attacker.send(answer(battleId, (correct + 1) % 4));
        assertNotNull(attacker.await("battle-answer-feedback", 5));
        attacker.send(answer(battleId, correct));
        assertNull(attacker.await("battle-result", 1), "Zweite Antwort desselben Spielers wird ignoriert");

        defender.send(answer(battleId, correct));
        JsonNode result = attacker.await("battle-result", 5);
        assertNotNull(result);
        assertEquals(B, result.get("winnerId").asText());
    }

    @Test
    void knowledgeBattleEndsAfterTimeLimit() throws Exception {
        GameSocket.knowledgeTimeLimit = Duration.ofSeconds(1);
        try {
            WsTestClient attacker = connect(A);
            WsTestClient defender = connect(B);

            createAcceptedBattle(attacker, defender, wissenChallengeId());
            JsonNode question = defender.await("battle-question", 5);
            assertEquals(1, question.get("timeLimitSeconds").asInt(), "App bekommt das Zeitlimit für den Countdown");

            // Niemand antwortet
            JsonNode result = attacker.await("battle-result", 8);
            assertNotNull(result, "Nach dem Zeitlimit gibt es ein Ergebnis");
            assertTrue(result.get("winnerId").isNull());
        } finally {
            GameSocket.knowledgeTimeLimit = GameSocket.DEFAULT_KNOWLEDGE_TIME_LIMIT;
        }
    }

    // --------------------------------------------------- Anfragen / Status

    @Test
    void playerInABattleCannotBeChallenged() throws Exception {
        WsTestClient attacker  = connect(A);
        WsTestClient defender  = connect(B);
        WsTestClient third     = connect(BYSTANDER);

        long battleId = createAcceptedBattle(attacker, defender);

        // Dritter fordert den Verteidiger mitten im Battle heraus
        third.send("{\"type\":\"create-battle\",\"fromId\":\"" + BYSTANDER + "\",\"toId\":\"" + B + "\",\"challengeId\":1}");
        JsonNode rejected = third.await("battle-rejected", 5);
        assertNotNull(rejected, "Anfrage an einen Spieler im Battle wird abgelehnt");
        assertTrue(rejected.get("reason").asText().contains("Battle"));
        assertNull(defender.await("battle-requested", 1), "Verteidiger wird nicht gestört");

        // Das laufende Battle lässt sich normal beenden
        attacker.send(status(battleId, "DONE_SURRENDER"));
        JsonNode result = defender.await("battle-result", 5);
        assertNotNull(result);
        assertEquals(B, result.get("winnerId").asText());

        // Danach ist der Verteidiger wieder herausforderbar
        third.send("{\"type\":\"create-battle\",\"fromId\":\"" + BYSTANDER + "\",\"toId\":\"" + B + "\",\"challengeId\":1}");
        assertNotNull(defender.await("battle-requested", 5));
    }

    @Test
    void playerInABattleCannotChallengeOthers() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        connect(BYSTANDER);

        createAcceptedBattle(attacker, defender);

        attacker.send("{\"type\":\"create-battle\",\"fromId\":\"" + A + "\",\"toId\":\"" + BYSTANDER + "\",\"challengeId\":1}");
        assertNotNull(attacker.await("battle-rejected", 5));
    }

    @Test
    void runningBattleIsRestoredAfterReconnect() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);

        long battleId = createAcceptedBattle(attacker, defender);

        // Verteidiger beendet die App mitten im Battle und startet neu
        defender.close();
        WsTestClient restarted = connect(B);
        JsonNode running = restarted.await("battle-running", 5);
        assertNotNull(running, "Laufendes Battle wird nach dem Neustart gemeldet");
        assertEquals(battleId, running.get("battleId").asLong());
        assertEquals(A, running.get("fromPlayerId").asText());

        // Aufgeben nach dem Neustart beendet das Battle ganz normal
        restarted.send(status(battleId, "DONE_SURRENDER"));
        JsonNode result = attacker.await("battle-result", 5);
        assertNotNull(result);
        assertEquals(A, result.get("winnerId").asText());
    }

    @Test
    void knowledgeQuestionIsResentAfterReconnect() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);

        createAcceptedBattle(attacker, defender, wissenChallengeId());
        assertNotNull(defender.await("battle-question", 5));

        defender.close();
        WsTestClient restarted = connect(B);
        assertNotNull(restarted.await("battle-running", 5));
        assertNotNull(restarted.await("battle-question", 5), "Frage kommt nach dem Neustart erneut");
    }

    @Test
    void ownOpenRequestIsRestoredAfterReconnect() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);

        long battleId = request(attacker, defender, 1L);

        // Angreifer startet die App neu
        attacker.close();
        WsTestClient restarted = connect(A);
        JsonNode restored = restarted.await("battle-requested", 5);
        assertNotNull(restored, "Eigene offene Anfrage wird nach dem Neustart nachgeliefert");
        assertEquals(battleId, restored.get("battleId").asLong());
        assertEquals(A, restored.get("fromPlayerId").asText());

        // Annahme erreicht die neue Verbindung
        defender.send(status(battleId, "ACCEPTED"));
        assertNotNull(restarted.awaitStatus("ACCEPTED", 5), "Annahme kommt nach dem Neustart an");
    }

    private void setCharacter(String playerId, String character) {
        QuarkusTransaction.requiringNew().run(() -> playerRepository.findById(playerId).setCharacter(character));
    }

    @Test
    void battlePayloadsCarryNamesAndCharacters() throws Exception {
        setCharacter(A, "ragnar");
        setCharacter(B, "sir-brecht");
        try {
            WsTestClient attacker = connect(A);
            WsTestClient defender = connect(B);
            attacker.send(create(1L));
            JsonNode requested = defender.await("battle-requested", 5);
            assertNotNull(requested);
            assertEquals("ragnar", requested.get("fromCharacter").asText());
            assertEquals("sir-brecht", requested.get("toCharacter").asText());
            assertFalse(requested.get("fromName").asText().isEmpty(), "Name des Herausforderers fehlt");
        } finally {
            setCharacter(A, null);
            setCharacter(B, null);
        }
    }

    @Test
    void restoredBattleKnowsWhetherResultWasAlreadySent() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        long battleId = createAcceptedBattle(attacker, defender, challengeStartingWith("Shake-Challenge"));

        // Verteidiger schickt sein Ergebnis und startet dann neu
        defender.send("{\"type\":\"shake-result\",\"battleId\":" + battleId + ",\"shakes\":30}");
        Thread.sleep(300);
        defender.close();
        JsonNode running = connect(B).await("battle-running", 5);
        assertNotNull(running);
        assertTrue(running.get("submitted").asBoolean(), "Messwert ist schon da → Ergebnis abwarten");

        // Angreifer hat noch nichts geschickt
        attacker.close();
        JsonNode runningA = connect(A).await("battle-running", 5);
        assertNotNull(runningA);
        assertFalse(runningA.get("submitted").asBoolean());
    }

    private static String emote(String to, String emoji, Long battleId) {
        return "{\"type\":\"send-emote\",\"toId\":\"" + to + "\",\"emoji\":\"" + emoji + "\""
                + (battleId == null ? "" : ",\"battleId\":" + battleId) + "}";
    }

    @Test
    void emotesReachTheOpponentOnly() throws Exception {
        GameSocket.resetEmoteCooldowns();
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        long battleId = createAcceptedBattle(attacker, defender);

        attacker.send(emote(B, "🔥", battleId));
        JsonNode got = defender.await("emote", 5);
        assertNotNull(got, "Gegner bekommt das Emote");
        assertEquals("🔥", got.get("emoji").asText());
        assertEquals(A, got.get("fromId").asText());
        assertEquals(battleId, got.get("battleId").asLong());
    }

    @Test
    void unknownEmojiAndSpamAreIgnored() throws Exception {
        GameSocket.resetEmoteCooldowns();
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);

        attacker.send(emote(B, "du bist doof", null));
        assertNull(defender.await("emote", 1), "Freitext wird nicht weitergeleitet");

        attacker.send(emote(B, "👋", null));
        assertNotNull(defender.await("emote", 3), "Emote auf der Karte kommt an");
        attacker.send(emote(B, "👋", null));
        assertNull(defender.await("emote", 1), "zweites Emote sofort danach wird gedrosselt");
    }

    private static String sticker(String to, String emoji, String sticker, Long battleId) {
        return "{\"type\":\"send-emote\",\"toId\":\"" + to + "\",\"emoji\":\"" + emoji + "\",\"sticker\":\"" + sticker + "\""
                + (battleId == null ? "" : ",\"battleId\":" + battleId) + "}";
    }

    @Test
    void emotesAreACuratedListWithoutRudeOnes() {
        assertEquals(48, GameSocket.EMOTES.size());
        assertEquals(48, new java.util.HashSet<>(GameSocket.EMOTES).size(), "keine doppelten");
        for (String rude : List.of("🖕", "🍆", "🍑", "💩")) assertFalse(GameSocket.EMOTES.contains(rude), rude);
    }

    @Test
    void stickerFallbacksAreAllowedEmotes() {
        assertEquals(20, control.StickerCatalog.FALLBACK.size());
        control.StickerCatalog.FALLBACK.forEach((id, emoji) ->
                assertTrue(GameSocket.EMOTES.contains(emoji), id + " → " + emoji + " fehlt in EMOTES"));
    }

    @Test
    void stickerIsForwardedWithTheServersFallbackEmoji() throws Exception {
        GameSocket.resetEmoteCooldowns();
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        long battleId = createAcceptedBattle(attacker, defender);
        int owned = stickers.grant(A, "oida").getAmount();

        attacker.send(sticker(B, "👀", "oida", battleId)); // Absender schickt ein anderes Emoji mit
        JsonNode got = defender.await("emote", 5);
        assertNotNull(got, "Gegner bekommt den Sticker");
        assertEquals("oida", got.get("sticker").asText());
        assertEquals("😤", got.get("emoji").asText(), "Server setzt das Ersatz-Emoji für alte Apps");
        assertEquals(battleId, got.get("battleId").asLong());

        JsonNode stock = attacker.await("sticker-stock", 3);
        assertNotNull(stock, "Absender erfährt den neuen Stand");
        assertEquals(owned - 1, stock.get("count").asInt(), "ein Sticker verbraucht");
    }

    @Test
    void stickerThatIsNotOwnedIsNotSent() throws Exception {
        GameSocket.resetEmoteCooldowns();
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        while (stickers.consume(A, "naechste") >= 0) { } // sicher leer

        attacker.send(sticker(B, "👀", "naechste", null));
        assertNull(defender.await("emote", 1), "ohne Sticker in der Sammlung kommt nichts an");
    }

    @Test
    void unknownStickerIsIgnoredAndEmojisHaveNoSticker() throws Exception {
        GameSocket.resetEmoteCooldowns();
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);

        attacker.send(sticker(B, "🔥", "du-bist-doof", null));
        assertNull(defender.await("emote", 1), "unbekannter Sticker wird nicht weitergeleitet, auch nicht als Emoji");

        attacker.send(emote(B, "🔥", null));
        JsonNode got = defender.await("emote", 3);
        assertNotNull(got);
        assertTrue(got.get("sticker").isNull(), "normales Emoji ohne Sticker");
    }

    @Test
    void cancelledRequestCannotBeAccepted() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);

        long battleId = request(attacker, defender, 1L);
        attacker.send(status(battleId, "CANCELLED"));
        assertNotNull(defender.awaitStatus("CANCELLED", 5), "Empfänger erfährt vom Abbruch");

        defender.send(status(battleId, "ACCEPTED"));
        assertNotNull(defender.awaitStatus("CANCELLED", 5), "Annehmen wird mit aktuellem Status beantwortet");
        assertNull(attacker.awaitStatus("ACCEPTED", 1));
    }

    @Test
    void surrenderBeforeAcceptIsIgnored() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);

        long battleId = request(attacker, defender, 1L);
        attacker.send(status(battleId, "DONE_SURRENDER"));

        assertNull(defender.await("battle-result", 1), "Nicht angenommenes Battle kann nicht beendet werden");
    }

    @Test
    void pendingRequestIsDeliveredAfterReconnect() throws Exception {
        WsTestClient attacker = connect(A);

        attacker.send(create(1L));
        assertNotNull(attacker.await("battle-created", 5));

        // Empfänger kommt erst jetzt online
        WsTestClient defender = connect(B);
        JsonNode requested = defender.await("battle-requested", 5);
        assertNotNull(requested, "Offene Anfrage wird nachgeliefert");
        assertTrue(requested.get("expiresInSeconds").asInt() > 0);
    }

    @Test
    void expiryJobInformsBothPlayers() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);

        long battleId = request(attacker, defender, 1L);
        QuarkusTransaction.requiringNew().run(() -> battleRepository.findById(battleId)
                .setCreatedAt(LocalDateTime.now().minusMinutes(5)));

        expiryJob.expireStaleRequests();

        assertNotNull(attacker.awaitStatus("EXPIRED", 5));
        assertNotNull(defender.awaitStatus("EXPIRED", 5));
    }

    @Test
    void stuckBattleIsAbandonedWithoutPoints() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        int beforeA = points(A);

        long battleId = createAcceptedBattle(attacker, defender);
        QuarkusTransaction.requiringNew().run(() -> battleRepository.findById(battleId)
                .setStatusChangedAt(LocalDateTime.now().minusMinutes(30)));

        expiryJob.abandonStaleBattles();

        assertNotNull(attacker.awaitStatus("ABANDONED", 5));
        assertNotNull(defender.awaitStatus("ABANDONED", 5));

        // Wer den Abbruch verpasst hat und aufgibt, erfährt ihn so (sonst wartet die App ewig auf ein Ergebnis)
        attacker.send(status(battleId, "DONE_SURRENDER"));
        assertNotNull(attacker.awaitStatus("ABANDONED", 5));

        // Späteres Aufgeben ändert nichts mehr
        defender.send(status(battleId, "DONE_SURRENDER"));
        assertNull(attacker.await("battle-result", 1));
        assertEquals(beforeA, points(A));
    }

    @Test
    void invalidRequestsAreRejected() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);

        attacker.send("{\"type\":\"create-battle\",\"fromId\":\"" + A + "\",\"toId\":\"" + A + "\",\"challengeId\":1}");
        assertNotNull(attacker.await("battle-rejected", 5), "Sich selbst herausfordern");

        attacker.send("{\"type\":\"create-battle\",\"fromId\":\"" + B + "\",\"toId\":\"" + BYSTANDER + "\",\"challengeId\":1}");
        assertNotNull(attacker.await("battle-rejected", 5), "Im Namen eines anderen herausfordern");

        request(attacker, defender, 1L);
        attacker.send(create(1L));
        JsonNode rejected = attacker.await("battle-rejected", 5);
        assertNotNull(rejected, "Zweite offene Anfrage an denselben Spieler");
        assertFalse(rejected.get("reason").asText().isBlank());
    }

    @Test
    void messagesWithSpacesAreUnderstood() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);

        // Früher scheiterte die Erkennung an Leerzeichen nach dem Doppelpunkt
        attacker.send("{ \"type\": \"create-battle\", \"fromId\": \"" + A + "\", \"toId\": \"" + B + "\", \"challengeId\": 1 }");
        assertNotNull(defender.await("battle-requested", 5));
    }

    @Test
    void brokenMessagesGetAnErrorInsteadOfCrashing() throws Exception {
        WsTestClient attacker = connect(A);

        attacker.send("das ist kein json");
        assertNotNull(attacker.await("error", 5));

        attacker.send("{\"type\":\"gibts-nicht\"}");
        assertNotNull(attacker.await("error", 5));

        attacker.send("{\"type\":\"create-battle\",\"fromId\":\"" + A + "\"}");
        assertNotNull(attacker.await("battle-rejected", 5), "Fehlende Felder → Ablehnung statt Absturz");
    }

    // --------------------------------------------------------------- Positionen

    @Test
    void positionUpdatesOnlyReachNearbyPlayersWithoutCoordinates() throws Exception {
        QuarkusTransaction.requiringNew().run(() -> {
            if (playerRepository.findById("far-away") == null) {
                Player far = new Player("Weitweg", 13.0, 47.0); // ~150 km entfernt
                far.setId("far-away");
                playerRepository.createPlayer(far);
            }
        });

        WsTestClient nearby = connect(B);
        WsTestClient far    = connect("far-away");

        Login.as(A)
                .contentType("application/json")
                .body("{\"id\":\"" + A + "\",\"name\":\"EigenerSpieler\",\"latitude\":48.268340,\"longitude\":14.251390,\"points\":0}")
                .when().put("/api/players/" + A)
                .then().statusCode(200);

        JsonNode event = nearby.await("player-position-updated", 5);
        assertNotNull(event, "Spieler in der Nähe wird informiert");
        assertEquals(A, event.get("playerId").asText());
        assertTrue(event.path("latitude").isMissingNode() && event.path("longitude").isMissingNode(),
                "Keine genauen Koordinaten im Event");

        assertNull(far.await("player-position-updated", 1), "Weit entfernte Spieler bekommen nichts");
    }

    // ------------------------------------------------------- N1: nur was zum laufenden Battle passt

    private String statusInDb(long battleId) {
        return QuarkusTransaction.requiringNew().call(() -> battleRepository.findById(battleId).getStatus());
    }

    private long challengeStartingWith(String prefix) {
        return QuarkusTransaction.requiringNew().call(() -> challengeRepository.findChallengesByKat("iPhone").stream()
                .filter(c -> c.getText().startsWith(prefix)).findFirst().orElseThrow().getId());
    }

    @Test
    void checkinDoneDoesNotWinAQuizShow() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        int before = trophies(A);
        long battleId = createAcceptedRanked(attacker, defender, "RANKED_KNOWLEDGE");

        attacker.send(status(battleId, "CHECKIN_DONE"));

        assertNull(attacker.await("battle-result", 2), "CHECKIN_DONE gehört nur zum Check-In-Spot");
        assertEquals(before, trophies(A), "keine Trophäen ohne Spiel");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"DONE", "ABANDONED", "EXPIRED", "REQUESTED", "irgendwas"})
    void clientCannotEndARunningBattleWithoutResult(String forged) throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        long battleId = createAcceptedRanked(attacker, defender, "RANKED_REALLIFE");

        attacker.send(status(battleId, forged));

        assertNull(defender.awaitStatus(forged, 1), "der Gegner bekommt keinen erfundenen Status");
        assertEquals("ACCEPTED", statusInDb(battleId), "das Battle läuft weiter");
    }

    @Test
    void wrongMetricDoesNotDecideAQuizShow() throws Exception {
        GameSocket.resultWait = Duration.ofMillis(300);
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        long battleId = createAcceptedRanked(attacker, defender, "RANKED_KNOWLEDGE");

        attacker.send("{\"type\":\"pushup-result\",\"battleId\":" + battleId + ",\"reps\":9999}");

        assertNull(attacker.await("battle-result", 2), "Liegestütze entscheiden kein Quiz");
    }

    @Test
    void wrongMetricDoesNotChangeTheRulesOfAMeasuredChallenge() throws Exception {
        GameSocket.resultWait = Duration.ofMillis(800);
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        long battleId = createAcceptedBattle(attacker, defender, challengeStartingWith("Reaktions-Test"));

        // Zuerst ein Sprint-Wert: ab dann würde "höher gewinnt" gelten
        attacker.send("{\"type\":\"sprint-result\",\"battleId\":" + battleId + ",\"distance\":9999}");
        Thread.sleep(200);
        defender.send("{\"type\":\"reaction-result\",\"battleId\":" + battleId + ",\"ms\":250}");

        JsonNode result = defender.await("battle-result", 5);
        assertNotNull(result);
        assertEquals(B, result.path("winnerId").asText(), "nur B hat die gespielte Challenge gemessen");
    }

    @Test
    void readyForVotingDoesNotOpenAVoteInTheLeague() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        long battleId = createAcceptedRanked(attacker, defender, "RANKED_KNOWLEDGE");

        attacker.send(status(battleId, "READY_FOR_VOTING"));

        assertNull(defender.awaitStatus("READY_FOR_VOTING", 1), "die App des Gegners springt sonst aus dem Quiz in die Abstimmung");
    }

    @Test
    void oneVoteAloneDoesNotDecideALeagueBattle() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        long battleId = createAcceptedRanked(attacker, defender, "RANKED_KNOWLEDGE");
        String vote = "{\"type\":\"battle-vote\",\"battleId\":" + battleId + ",\"winnerId\":\"" + A + "\"}";

        attacker.send(vote);
        attacker.send(vote);

        assertNull(attacker.await("battle-result", 1), "eine Stimme reicht nicht, auch nicht doppelt geschickt");
    }

    @Test
    void votesDoNotDecideALeagueBattle() throws Exception {
        WsTestClient attacker = connect(A);
        WsTestClient defender = connect(B);
        long battleId = createAcceptedRanked(attacker, defender, "RANKED_KNOWLEDGE");
        String vote = "{\"type\":\"battle-vote\",\"battleId\":" + battleId + ",\"winnerId\":\"" + A + "\"}";

        attacker.send(vote);
        defender.send(vote);

        assertNull(attacker.await("battle-result", 1), "in der Liga wird nicht abgestimmt");
    }

    // ------------------------------------------------------- N2: Bewegungsmeldungen verraten nichts Genaueres als die Karte

    /** Bekommt der Beobachter eine Meldung, wenn der Spieler (frisch angelegt, ohne alte Position) dorthin geht? */
    private boolean watcherHearsMoveTo(WsTestClient watcher, double lat, double lon) throws Exception {
        String id = "n2-mover-" + System.nanoTime();
        Login.as(id).contentType("application/json").body("{\"id\":\"" + id + "\",\"name\":\"" + id + "\",\"latitude\":0,\"longitude\":0}")
                .when().post("/api/players").then().statusCode(200);
        Login.as(id).contentType("application/json").body("{\"name\":\"" + id + "\",\"latitude\":" + lat + ",\"longitude\":" + lon + "}")
                .when().put("/api/players/" + id).then().statusCode(200);
        return watcher.awaitMatching("player-position-updated", m -> id.equals(m.path("playerId").asText()), 1) != null;
    }

    @Test
    void movementEventsDoNotRevealThePositionInsideTheGridCell() throws Exception {
        double cellLat = 47.1000, cellLon = 14.8000;                       // Mitte eines Rasterfelds
        double border = cellLat + 300 / (6371000 * Math.PI / 180);         // Beobachter genau 300 m nördlich davon
        String watcherId = "n2-watcher-" + System.nanoTime();
        Login.as(watcherId).contentType("application/json")
                .body("{\"id\":\"" + watcherId + "\",\"name\":\"" + watcherId + "\",\"latitude\":" + border + ",\"longitude\":" + cellLon + "}")
                .when().post("/api/players").then().statusCode(200);
        WsTestClient watcher = connect(watcherId);

        boolean northernHalf = watcherHearsMoveTo(watcher, cellLat + 0.0002, cellLon);
        boolean southernHalf = watcherHearsMoveTo(watcher, cellLat - 0.0002, cellLon);
        assertEquals(northernHalf, southernHalf, "zwei Orte im selben Rasterfeld müssen gleich aussehen");
    }
}
