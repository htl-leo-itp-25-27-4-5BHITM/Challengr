package control;

import entity.Player;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Standort-Meldungen kommen alle paar Sekunden und dürfen nichts überschreiben, was gleichzeitig gespeichert wird. */
@QuarkusTest
class PlayerConcurrentUpdateTest {

    private static final String ID = "gleichzeitig-1";

    @Inject
    EntityManager em;

    @BeforeEach
    void create() {
        QuarkusTransaction.requiringNew().run(() -> {
            Player p = new Player("Gleichzeitig", 14.0, 48.0);
            p.setId(ID);
            em.persist(p);
        });
    }

    @AfterEach
    void delete() {
        QuarkusTransaction.requiringNew().run(() -> em.remove(em.find(Player.class, ID)));
    }

    @Test
    void positionUpdateKeepsTrophiesCoinsAndCharacterSavedMeanwhile() {
        QuarkusTransaction.requiringNew().run(() -> {
            Player moving = em.find(Player.class, ID); // Standort-Meldung liest den Spieler …
            QuarkusTransaction.requiringNew().run(() -> { // … inzwischen endet ein Battle
                Player winner = em.find(Player.class, ID);
                winner.setTrophies(230);
                winner.setPoints(260);
                winner.setCharacter("ragnar");
            });
            moving.setLatitude(48.3);
            moving.setLastSeenAt(Instant.now());
        });
        Player after = QuarkusTransaction.requiringNew().call(() -> em.find(Player.class, ID));
        assertEquals(230, after.getTrophies());
        assertEquals(260, after.getPoints());
        assertEquals("ragnar", after.getCharacter());
        assertEquals(48.3, after.getLatitude(), 1e-9);
    }
}
