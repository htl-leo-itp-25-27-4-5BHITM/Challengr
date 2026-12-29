package boundary;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Letztes Battle-Ergebnis je Spieler, solange offen ist, ob es ankam: beim nächsten Verbinden kommt es nach.
 * Neue Apps bestätigen den Empfang ({@code result-received}). Alte können das nicht und würden ein doppeltes
 * Ergebnis noch einmal zeigen; sie bekommen es deshalb nur nach, wenn es sicher nicht rausging.
 * Nur im Speicher, nach einem Neustart des Servers fehlt es (die Trophäen sind trotzdem gebucht).
 */
class MissedResults {
    /** Später wäre das Ergebnis nur noch verwirrend; im Profil steht es ohnehin. */
    static final Duration KEEP = Duration.ofMinutes(30);

    /** @param sent ging an eine App, die noch bestätigen muss; sonst sicher nicht zugestellt */
    private record Result(long battleId, String payload, boolean sent, Instant at) {}

    private final Map<String, Result> results = new ConcurrentHashMap<>();

    /** Verschickt an eine App, die den Empfang bestätigt. */
    void awaitConfirmation(String playerId, long battleId, String payload, Instant now) {
        put(playerId, new Result(battleId, payload, true, now), now);
    }

    /** Spieler war nicht verbunden, oder das Senden schlug fehl. */
    void missed(String playerId, long battleId, String payload, Instant now) {
        put(playerId, new Result(battleId, payload, false, now), now);
    }

    private void put(String playerId, Result result, Instant now) {
        results.values().removeIf(r -> expired(r, now));
        // Ein spät gemeldeter Fehler ersetzt kein neueres Ergebnis und verlängert die Frist nicht
        results.merge(playerId, result, (old, add) -> old.battleId() > add.battleId() ? old
                : old.battleId() == add.battleId() ? new Result(add.battleId(), add.payload(), add.sent(), old.at()) : add);
    }

    void confirmed(String playerId, long battleId) {
        results.computeIfPresent(playerId, (id, r) -> r.battleId() == battleId ? null : r);
    }

    /**
     * Was beim Verbinden nachgeliefert werden muss, sonst {@code null}.
     *
     * @param canConfirm die App bestätigt den Empfang; bis dahin bleibt das Ergebnis liegen
     */
    String take(String playerId, boolean canConfirm, Instant now) {
        Result r = results.get(playerId);
        if (r == null || expired(r, now)) return null;
        if (canConfirm) return r.payload();
        return !r.sent() && results.remove(playerId, r) ? r.payload() : null;
    }

    void forget(String playerId) {
        results.remove(playerId);
    }

    private static boolean expired(Result r, Instant now) {
        return r.at().isBefore(now.minus(KEEP));
    }
}
