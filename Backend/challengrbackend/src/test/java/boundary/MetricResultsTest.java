package boundary;

import org.junit.jupiter.api.Test;

import static boundary.MetricResults.Kind.*;
import static boundary.MetricResults.Outcome.*;
import static org.junit.jupiter.api.Assertions.*;

class MetricResultsTest {

    @Test
    void waitsForBothPlayers() {
        MetricResults results = new MetricResults();

        assertFalse(results.record(1L, SPRINT, "a", 12.0, "a", "b"), "Nach dem ersten Wert noch nicht auswerten");
        assertTrue(results.record(1L, SPRINT, "b", 8.0, "a", "b"));
        assertEquals(FROM_WINS, results.decide(1L, "a", "b"));
    }

    @Test
    void firstValueOfAPlayerCounts() {
        MetricResults results = new MetricResults();

        results.record(1L, SHAKE, "a", 10, "a", "b");
        results.record(1L, SHAKE, "a", 99, "a", "b"); // doppelt geschickt

        assertEquals(10.0, results.value(1L, "a"));
    }

    @Test
    void missingPlayerLosesAfterTimeout() {
        MetricResults results = new MetricResults();
        results.record(1L, LOUDNESS, "b", -20.0, "a", "b");

        assertEquals(TO_WINS, results.decide(1L, "a", "b"));
    }

    @Test
    void compassLowerDeviationWins() {
        assertEquals(FROM_WINS, MetricResults.decide(COMPASS, 5, 40));
        assertEquals(TO_WINS, MetricResults.decide(COMPASS, 40, 5));
    }

    @Test
    void compassMissingPlayerLoses() {
        MetricResults results = new MetricResults();
        results.record(1L, COMPASS, "a", 170.0, "a", "b");

        assertEquals(FROM_WINS, results.decide(1L, "a", "b"));
    }

    @Test
    void tiesFollowTheRules() {
        assertEquals(DRAW, MetricResults.decide(SPRINT, 10, 10));
        assertEquals(CONFLICT, MetricResults.decide(PUSHUP, 20, 20), "Liegestütz-Gleichstand = Konflikt wie bisher");
    }

    @Test
    void impossibleValuesAreCapped() {
        assertEquals(150, MetricResults.clamp(SPRINT, 9999));
        assertEquals(0, MetricResults.clamp(LOUDNESS, 500));
        assertEquals(-60, MetricResults.clamp(LOUDNESS, -200));
        assertEquals(1, MetricResults.clamp(CAMERA, 7));
        assertEquals(8000, MetricResults.clamp(SHAKE, 1e9));
        assertEquals(60, MetricResults.clamp(PUSHUP, 9999));
        assertEquals(0, MetricResults.clamp(PUSHUP, -3));
        assertEquals(42.5, MetricResults.clamp(SPRINT, 42.5), "echte Werte bleiben");
    }

    private static MetricResults.Kind kindOf(String category, String text) {
        var c = new entity.ChallengeCategory();
        c.setName(category);
        return MetricResults.Kind.forChallenge(new entity.Challenges(text, c));
    }

    @Test
    void everyChallengeHasItsOwnMetric() {
        assertEquals(SPRINT, kindOf("iPhone", "Sprint-Challenge: Laufe in 15 Sekunden so weit wie möglich."));
        assertEquals(LOUDNESS, kindOf("iPhone", "Schrei-Challenge: Sei in 10 Sekunden so laut wie möglich."));
        assertEquals(COMPASS, kindOf("iPhone", "Kompass-Präzision: Richte dich auf einen zufälligen Zielwinkel aus."));
        assertEquals(MetricResults.Kind.COUNTRY, kindOf("iPhone", "Länder-Kompass: Zeig in die Richtung des Landes – wer genauer zeigt, gewinnt."));
        assertEquals(MetricResults.Kind.REACTION, kindOf("iPhone", "Reaktions-Test: Tippe sofort, wenn der Bildschirm grün wird."));
        assertEquals(MetricResults.Kind.TIMING, kindOf("iPhone", "Zeitgefühl: Stoppe genau nach der Zielzeit – ohne Uhr."));
        assertEquals(SHAKE, kindOf("iPhone", "Shake-Challenge: Schüttle das iPhone 5 Sekunden lang maximal."));
        assertEquals(PUSHUP, kindOf("iPhone", "Liegestütz-Zähler: Zähle deine Push-Ups mit der Nase auf dem Screen."));
        assertEquals(CAMERA, kindOf("iPhone", "Foto-Beweis: Finde ein rotes Auto und fotografiere es."));
        assertNull(kindOf("iPhone", "Check-In-Spot: Erreiche den Zielpunkt auf der Karte."));
        assertNull(kindOf("Fitness", "Wer schafft mehr Liegestütze?"), "normale Battles werden nicht gemessen");
    }

    @Test
    void clearRemovesBattle() {
        MetricResults results = new MetricResults();
        results.record(1L, CAMERA, "a", 0.5, "a", "b");
        results.clear(1L);

        assertNull(results.kind(1L));
    }
}
