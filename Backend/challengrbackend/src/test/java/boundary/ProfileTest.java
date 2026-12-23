package boundary;

import entity.Battle;
import entity.Challenges;
import entity.Player;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.hamcrest.Matchers.*;

/** Profil-Panel der App: Abzeichen, Status, Statistik, Serie, Kampf-Verlauf, Lautstärke-Rekord. */
@QuarkusTest
class ProfileTest {

    @Inject
    EntityManager em;

    private String newPlayer(String prefix) {
        String id = prefix + "-" + System.nanoTime();
        Login.as(id).contentType("application/json")
                .body("{\"id\":\"" + id + "\",\"name\":\"" + id + "\",\"latitude\":48.3,\"longitude\":14.3}")
                .when().post("/api/players").then().statusCode(200);
        return id;
    }

    /** Fertiges Battle zwischen a und b vor {@code daysAgo} Tagen; winner null = unentschieden. */
    private void battle(String a, String b, String winner, int daysAgo) {
        QuarkusTransaction.requiringNew().run(() -> {
            Challenges c = em.find(Challenges.class, 1L);
            Battle x = new Battle();
            x.setFromPlayer(em.find(Player.class, a));
            x.setToPlayer(em.find(Player.class, b));
            x.setChallenge(c);
            x.setCategory(c.getChallengeCategory());
            x.setType("RANKED_REALLIFE");
            x.setStatus("DONE");
            x.setWinner(winner == null ? null : em.find(Player.class, winner));
            x.setWinnerPointsDelta(30);
            x.setLoserPointsDelta(-20);
            x.setCreatedAt(LocalDateTime.now().minusDays(daysAgo));
            em.persist(x);
        });
    }

    @Test
    void newPlayerStartsEmpty() {
        String p = newPlayer("prof-new");
        Login.as(p).when().get("/api/players/" + p + "/profile").then().statusCode(200)
                .body("status", is("Noch keine Aktivität")).body("badges", empty());
        Login.as(p).when().get("/api/players/" + p + "/stats").then().statusCode(200)
                .body("totalChallenges", is(0)).body("wonChallenges", is(0));
        Login.as(p).when().get("/api/players/" + p + "/streak").then().statusCode(200).body(is("0"));
        Login.as(p).when().get("/api/players/" + p + "/battles").then().statusCode(200).body("size()", is(0));
        Login.as(p).when().get("/api/players/" + p + "/loudness-best").then().statusCode(200)
                .body("bestLoudness", nullValue());
    }

    @Test
    void badgesAndStatsFollowTheBattles() {
        String me = newPlayer("prof-me"), other = newPlayer("prof-other");
        battle(me, other, other, 4);
        battle(me, other, other, 3);
        battle(me, other, me, 2);
        battle(other, me, me, 1);
        battle(me, other, me, 0);

        Login.as(me).when().get("/api/players/" + me + "/profile").then().statusCode(200)
                .body("status", is("Online"))
                .body("badges", containsInAnyOrder("first_win", "wins_3", "battles_5", "win_streak_3"));
        Login.as(me).when().get("/api/players/" + me + "/stats").then()
                .body("totalChallenges", is(5)).body("wonChallenges", is(3));
        // der Gegner: 2 Siege, zuletzt 3 Niederlagen
        Login.as(other).when().get("/api/players/" + other + "/profile").then()
                .body("badges", containsInAnyOrder("first_win", "battles_5"));
    }

    @Test
    void lossBreaksTheWinStreakDrawDoesNot() {
        String me = newPlayer("prof-ws"), other = newPlayer("prof-ws-o");
        battle(me, other, me, 3);
        battle(me, other, me, 2);
        battle(me, other, null, 1); // unentschieden zählt nicht
        battle(me, other, me, 0);
        Login.as(me).when().get("/api/players/" + me + "/profile").then()
                .body("badges", hasItem("win_streak_3"));

        battle(me, other, other, 0);
        Login.as(me).when().get("/api/players/" + me + "/profile").then()
                .body("badges", not(hasItem("win_streak_3")));
    }

    @Test
    void statusShowsTheLastActiveDay() {
        String me = newPlayer("prof-last"), other = newPlayer("prof-last-o");
        battle(me, other, me, 3);
        Login.as(me).when().get("/api/players/" + me + "/profile").then()
                .body("status", is("Zuletzt aktiv: " + LocalDateTime.now().minusDays(3).toLocalDate()));
    }

    @Test
    void streakCountsDaysInARowUpToToday() {
        String me = newPlayer("prof-str"), other = newPlayer("prof-str-o");
        battle(me, other, me, 0);
        battle(me, other, other, 0); // zwei am selben Tag zählen einmal
        battle(me, other, other, 1);
        battle(me, other, null, 2);
        battle(me, other, me, 4); // Lücke an Tag 3
        Login.as(me).when().get("/api/players/" + me + "/streak").then().body(is("3"));
    }

    @Test
    void streakHoldsUntilTheDayIsOver() {
        String me = newPlayer("prof-hold"), other = newPlayer("prof-hold-o");
        battle(me, other, me, 1);
        battle(me, other, other, 2);
        // heute noch nicht gespielt: zählt ab gestern
        Login.as(me).when().get("/api/players/" + me + "/streak").then().body(is("2"));

        battle(me, other, me, 0);
        Login.as(me).when().get("/api/players/" + me + "/streak").then().body(is("3"));

        // ein ganzer Tag ohne Battle: gerissen
        String gap = newPlayer("prof-gap");
        battle(gap, other, gap, 2);
        Login.as(gap).when().get("/api/players/" + gap + "/streak").then().body(is("0"));
    }

    @Test
    void battleHistoryIsNewestFirstWithResult() {
        String me = newPlayer("prof-hist"), other = newPlayer("prof-hist-o");
        battle(me, other, other, 1);
        battle(other, me, me, 0);
        Login.as(me).when().get("/api/players/" + me + "/battles").then().statusCode(200)
                .body("size()", is(2))
                .body("[0].won", is(true)).body("[0].pointsDelta", is(30)).body("[0].opponentName", is(other))
                .body("[1].won", is(false)).body("[1].pointsDelta", is(-20)).body("[1].winnerName", is(other));
    }

    @Test
    void loudnessRecordOnlyGoesUpAndOnlyForYourself() {
        String p = newPlayer("prof-loud"), other = newPlayer("prof-loud-o");
        putLoudness(p, p, 80.5).statusCode(200).body("bestLoudness", is(80.5f));
        putLoudness(p, p, 70.0).statusCode(200).body("bestLoudness", is(80.5f));
        putLoudness(p, p, 91.0).statusCode(200).body("bestLoudness", is(91.0f));
        putLoudness(other, p, 120.0).statusCode(403);
        Login.as(other).when().get("/api/players/" + p + "/loudness-best").then().statusCode(403);
        Login.as(p).when().get("/api/players/" + p + "/loudness-best").then().body("bestLoudness", is(91.0f));
    }

    private io.restassured.response.ValidatableResponse putLoudness(String as, String target, double value) {
        return Login.as(as).contentType("application/json").body("{\"bestLoudness\":" + value + "}")
                .when().put("/api/players/" + target + "/loudness-best").then();
    }

    @Test
    void unknownPlayerIs404() {
        String p = newPlayer("prof-404");
        for (String path : new String[]{"profile", "stats", "points", "streak", "battles", "loudness-best"}) {
            Login.as("gibts-nicht").when().get("/api/players/gibts-nicht/" + path).then().statusCode(404);
        }
        Login.as(p).when().get("/api/players/gibts-nicht/stats").then().statusCode(404);
    }
}
