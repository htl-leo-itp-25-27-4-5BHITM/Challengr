package boundary;

import control.FriendGiftRepository;
import control.FriendshipRepository;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Doppelt getippt oder zwei Handys: Sticker und Geschenke dürfen dabei weder doppelt noch verloren gehen. */
@QuarkusTest
class StickerRaceTest {
    private static final int THREADS = 6;

    @Inject FriendGiftRepository gifts;
    @Inject FriendshipRepository friendships;

    private String newPlayer(String prefix) {
        String id = prefix + "-" + System.nanoTime();
        Login.as(id).contentType("application/json")
                .body("{\"id\":\"" + id + "\",\"name\":\"" + id + "\",\"latitude\":48.3,\"longitude\":14.3}")
                .when().post("/api/players").then().statusCode(200);
        return id;
    }

    private int received(String player) {
        // Über HTTP: im Test-Thread liefe alles in einer Session, die schon geladene Bestände nicht neu liest
        return Login.as(player).when().get("/api/stickers").then().statusCode(200)
                .extract().jsonPath().getList("total", Integer.class).stream().mapToInt(i -> i).sum();
    }

    private static List<Integer> atOnce(Supplier<Response> call) throws Exception {
        CyclicBarrier start = new CyclicBarrier(THREADS);
        try (var pool = Executors.newFixedThreadPool(THREADS)) {
            List<Future<Integer>> all = IntStream.range(0, THREADS).mapToObj(i -> pool.submit(() -> {
                start.await();
                return call.get().statusCode();
            })).toList();
            List<Integer> out = new java.util.ArrayList<>();
            for (var f : all) out.add(f.get());
            return out;
        }
    }

    @RepeatedTest(3)
    void giftClaimedTwiceGivesOneSticker() throws Exception {
        String a = newPlayer("race-a"), b = newPlayer("race-b");
        int before = received(b);
        long gift = gifts.create(a, b).getId();

        List<Integer> codes = atOnce(() -> Login.as(b).contentType("application/json")
                .when().post("/api/friends/gifts/" + gift + "/claim?playerId=" + b));

        assertEquals(List.of(200), codes.stream().distinct().toList());
        assertEquals(before + 1, received(b));
    }

    @Test
    void onlyOneRandomGiftPerFriendAndDay() throws Exception {
        mostly(() -> {
            String a = newPlayer("race-a"), b = newPlayer("race-b");
            friendships.createIfMissing(a, b);
            List<Integer> codes = atOnce(() -> Login.as(a).contentType("application/json")
                    .body("{\"fromPlayerId\":\"" + a + "\",\"toPlayerId\":\"" + b + "\"}").when().post("/api/friends/gifts"));
            return codes.stream().filter(c -> c == 200).count() == 1
                    && codes.stream().filter(c -> c == 429).count() == THREADS - 1
                    && gifts.findIncomingPending(b).size() == 1;
        });
    }

    @Test
    void starterPackOnlyOnce() throws Exception {
        mostly(() -> {
            String a = newPlayer("race-a");
            List<Integer> codes = atOnce(() -> Login.as(a).when().get("/api/stickers"));
            return codes.stream().allMatch(c -> c == 200) && received(a) == control.StickerCatalog.STARTER_PACK;
        });
    }

    /**
     * H2 zeigt nach dem Warten auf eine Zeilensperre in etwa 0,5 % der Fälle noch den alten Stand, PostgreSQL nie
     * (gemessen am 29.12.2026: 270 von 51.012 gegen 0 von 1.852). Darum darf eine von zehn Runden danebengehen;
     * ohne die Sperre scheitern fast alle.
     */
    private static void mostly(Callable<Boolean> round) throws Exception {
        int ok = 0;
        for (int i = 0; i < 10; i++) if (round.call()) ok++;
        assertTrue(ok >= 9, "nur " + ok + " von 10 Runden richtig");
    }
}
