package boundary;

import control.BattleMode;
import control.FriendshipRepository;
import control.PlayerRepository;
import entity.Battle;
import entity.Player;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Zwei Buchungen für denselben Spieler zur selben Zeit: keine darf verloren gehen. */
@QuarkusTest
class ParallelBookingTest {

    @Inject
    BattleService battleService;

    @Inject
    PlayerRepository players;

    @Inject
    FriendshipRepository friendships;

    private static String newPlayer(String prefix) {
        String id = prefix + "-" + System.nanoTime();
        Login.as(id).contentType("application/json")
                .body("{\"id\":\"" + id + "\",\"name\":\"" + id + "\",\"latitude\":48.3,\"longitude\":14.3}")
                .when().post("/api/players").then().statusCode(200);
        return id;
    }

    private Player player(String id) {
        return QuarkusTransaction.requiringNew().call(() -> players.findById(id));
    }

    @Test
    void battleResultKeepsCoinsBookedMeanwhile() {
        String a = newPlayer("buchung-a"), b = newPlayer("buchung-b");
        friendships.createIfMissing(a, b);
        Battle battle = battleService.createRequestedBattle(a, b, null, BattleMode.RANKED_REALLIFE);
        battleService.transitionFromRequested(battle.getId(), "ACCEPTED", b);
        battleService.markDone(battle.getId());
        int coins = player(a).getPoints();

        QuarkusTransaction.requiringNew().run(() -> {
            players.findById(a); // schon geladen, …
            QuarkusTransaction.requiringNew().run(() -> { // … dann kommt eine Belohnung dazwischen
                Player p = players.lockFresh(a);
                p.setPoints(p.getPoints() + 50);
            });
            battleService.finalizeResult(battle.getId(), a);
        });

        int won = battleService.findById(battle.getId()).getWinnerPointsDelta();
        assertEquals(coins + 50 + won, player(a).getPoints());
    }

    @Test
    void parallelConflictsAreAllCounted() throws Exception {
        String a = newPlayer("buchung-c");
        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<?>> jobs = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                jobs.add(pool.submit(() -> {
                    start.await();
                    return battleService.applyConflict(a);
                }));
            }
            start.countDown();
            for (Future<?> job : jobs) job.get(20, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        assertEquals(threads, player(a).getConsecutiveConflicts());
    }
}
