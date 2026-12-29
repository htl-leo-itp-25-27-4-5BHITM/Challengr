package boundary;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Letztes Battle-Ergebnis je Spieler, falls es nicht angekommen ist: beim nächsten Verbinden kommt es nach.
 * Nur im Speicher, nach einem Neustart des Servers fehlt es (die Trophäen sind trotzdem gebucht).
 */
class MissedResults {
    /** Später wäre das Ergebnis nur noch verwirrend; im Profil steht es ohnehin. */
    static final Duration KEEP = Duration.ofMinutes(30);

    /** @param sessionId Verbindung, über die es rausging; {@code null} = gar nicht verschickt */
    private record Result(String payload, String sessionId, Instant at) {}

    private final Map<String, Result> results = new ConcurrentHashMap<>();

    void sent(String playerId, String payload, String sessionId, Instant now) {
        results.values().removeIf(r -> r.at().isBefore(now.minus(KEEP)));
        results.put(playerId, new Result(payload, sessionId, now));
    }

    /** Senden fehlgeschlagen: gilt als nicht verschickt. */
    void failed(String playerId, String payload) {
        results.computeIfPresent(playerId, (id, r) -> r.payload().equals(payload) ? new Result(payload, null, r.at()) : r);
    }

    /**
     * Was beim Verbinden nachgeliefert werden muss, sonst {@code null}. Jedes Ergebnis höchstens einmal.
     *
     * @param lostSessionId alte Verbindung, die der Server noch für offen hielt: Was zuletzt darüber lief, kam vermutlich nicht an
     */
    String take(String playerId, String lostSessionId, Instant now) {
        Result r = results.get(playerId);
        if (r == null || !(r.sessionId() == null || r.sessionId().equals(lostSessionId))) return null;
        return results.remove(playerId, r) && !r.at().isBefore(now.minus(KEEP)) ? r.payload() : null;
    }

    void forget(String playerId) {
        results.remove(playerId);
    }
}
