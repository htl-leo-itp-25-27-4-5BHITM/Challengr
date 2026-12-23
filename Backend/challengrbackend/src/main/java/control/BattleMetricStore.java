package control;

import entity.BattleMetric;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.jboss.logging.Logger;

/** Hebt die Messwerte der Challenges dauerhaft auf. Ein Fehler hier darf ein laufendes Battle nie aufhalten. */
@ApplicationScoped
public class BattleMetricStore {

    private static final Logger LOG = Logger.getLogger(BattleMetricStore.class);

    @Inject
    EntityManager em;

    /** Nur der erste Wert eines Spielers zählt, wie bei der Auswertung. */
    public void save(Long battleId, String playerId, String kind, double value) {
        if (value == Double.MAX_VALUE) return; // Platzhalter für „nichts Brauchbares gemessen“
        try {
            QuarkusTransaction.requiringNew().run(() -> {
                long n = em.createQuery("SELECT COUNT(m) FROM BattleMetric m WHERE m.battleId = :b AND m.playerId = :p", Long.class)
                        .setParameter("b", battleId).setParameter("p", playerId).getSingleResult();
                if (n == 0) em.persist(new BattleMetric(battleId, playerId, kind, value));
            });
        } catch (RuntimeException e) {
            LOG.warnf("Messwert %s von Battle %d nicht gespeichert: %s", kind, battleId, e.getMessage());
        }
    }
}
