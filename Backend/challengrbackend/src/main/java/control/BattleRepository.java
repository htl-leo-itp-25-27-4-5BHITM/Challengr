package control;

import entity.Battle;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.LocalDateTime;
import java.util.List;

@ApplicationScoped
public class BattleRepository implements PanacheRepository<Battle> {

    // All battles where given player is the target
    public List<Battle> findIncoming(String toPlayerId) {
        return find("toPlayer.id = ?1 ORDER BY createdAt DESC", toPlayerId).list();
    }

    // Open battles (REQUESTED) for a player
    public List<Battle> findOpen(String toPlayerId) {
        return find("toPlayer.id = ?1 AND status = ?2", toPlayerId, "REQUESTED").list();
    }

    // REQUESTED battles created before the given time (für Ablauf)
    public List<Battle> findRequestedOlderThan(LocalDateTime cutoff) {
        return find("status = ?1 AND createdAt < ?2", "REQUESTED", cutoff).list();
    }

    // REQUESTED battles for a target player created after the given time (für erneute Zustellung)
    public List<Battle> findRequestedForSince(String toPlayerId, LocalDateTime since) {
        return find("toPlayer.id = ?1 AND status = ?2 AND createdAt >= ?3 ORDER BY createdAt ASC",
                toPlayerId, "REQUESTED", since).list();
    }

    // REQUESTED battles sent by a player created after the given time (für erneute Zustellung an den Absender)
    public List<Battle> findRequestedFromSince(String fromPlayerId, LocalDateTime since) {
        return find("fromPlayer.id = ?1 AND status = ?2 AND createdAt >= ?3 ORDER BY createdAt ASC",
                fromPlayerId, "REQUESTED", since).list();
    }

    // Laufende Battles eines Spielers (für Wiederherstellung nach einem App-Neustart)
    public List<Battle> findRunningFor(String playerId, List<String> notRunningStatuses, LocalDateTime since) {
        return find("status NOT IN ?1 AND coalesce(statusChangedAt, createdAt) >= ?2 "
                        + "AND (fromPlayer.id = ?3 OR toPlayer.id = ?3) ORDER BY createdAt DESC",
                notRunningStatuses, since, playerId).list();
    }

    // Spieler steckt in einem laufenden Battle (angenommen, nicht beendet, seit since aktiv)
    public boolean existsRunningBattleFor(String playerId, List<String> notRunningStatuses, LocalDateTime since) {
        return count("status NOT IN ?1 AND coalesce(statusChangedAt, createdAt) >= ?2 "
                        + "AND (fromPlayer.id = ?3 OR toPlayer.id = ?3)",
                notRunningStatuses, since, playerId) > 0;
    }

    // Offene Anfrage zwischen zwei Spielern (egal in welche Richtung), jünger als since
    public boolean existsOpenRequestBetween(String a, String b, LocalDateTime since) {
        return count("status = ?1 AND createdAt >= ?2 AND "
                        + "((fromPlayer.id = ?3 AND toPlayer.id = ?4) OR (fromPlayer.id = ?4 AND toPlayer.id = ?3))",
                "REQUESTED", since, a, b) > 0;
    }

    // Anfragen eines Spielers seit since, ohne die an exceptIds (Freunde, Übungs-Bot); darf nicht leer sein
    public long countRequestsFromSince(String fromPlayerId, LocalDateTime since, List<String> exceptIds) {
        return count("fromPlayer.id = ?1 AND createdAt >= ?2 AND toPlayer.id NOT IN ?3", fromPlayerId, since, exceptIds);
    }

    // Hat to eine Anfrage von from seit since abgelehnt?
    public boolean existsDeclinedSince(String fromPlayerId, String toPlayerId, LocalDateTime since) {
        return count("fromPlayer.id = ?1 AND toPlayer.id = ?2 AND status = ?3 AND statusChangedAt >= ?4",
                fromPlayerId, toPlayerId, "DECLINED", since) > 0;
    }

    /**
     * Gewertete Liga-Battles zwischen zwei Spielern (egal wer herausgefordert hat), angelegt in [from, to).
     * Gewertet = es gab Trophäen, also ohne Unentschieden, Friendly und Battles über dem Tageslimit.
     */
    public long countRatedBetween(String a, String b, LocalDateTime from, LocalDateTime to, Long exceptBattleId) {
        return count("status = 'DONE' AND winnerPointsDelta > 0 AND type IN ?1 AND createdAt >= ?2 AND createdAt < ?3 AND id <> ?4 AND "
                        + "((fromPlayer.id = ?5 AND toPlayer.id = ?6) OR (fromPlayer.id = ?6 AND toPlayer.id = ?5))",
                List.of(BattleMode.RANKED_KNOWLEDGE.name(), BattleMode.RANKED_REALLIFE.name()),
                from, to, exceptBattleId == null ? -1L : exceptBattleId, a, b);
    }

    // Laufende Battles (angenommen, aber nicht fertig), deren Status sich seit cutoff nicht geändert hat
    public List<Battle> findActiveStaleSince(LocalDateTime cutoff, List<String> notActiveStatuses) {
        return find("status NOT IN ?1 AND coalesce(statusChangedAt, createdAt) < ?2",
                notActiveStatuses, cutoff).list();
    }

    // All battles between two players (optional helper)
    public List<Battle> findBetween(String fromId, String toId) {
        return find("fromPlayer.id = ?1 AND toPlayer.id = ?2", fromId, toId).list();
    }

    public long countDone() {
        return count("status = ?1", "DONE");
    }

    public long countDoneSince(LocalDateTime since) {
        return count("status = ?1 AND createdAt >= ?2", "DONE", since);
    }

    public List<Battle> findRecentDone(int limit) {
        return find("status = ?1 ORDER BY createdAt DESC", "DONE").page(0, limit).list();
    }

    /** Category name with the most DONE battles, or null if there are none yet. */
    public String mostPlayedCategoryName() {
        List<Object[]> rows = getEntityManager().createQuery(
                "SELECT b.category.name, COUNT(b) FROM Battle b WHERE b.status = 'DONE' " +
                        "GROUP BY b.category.name ORDER BY COUNT(b) DESC",
                Object[].class
        ).setMaxResults(1).getResultList();

        return rows.isEmpty() ? null : (String) rows.get(0)[0];
    }
}
