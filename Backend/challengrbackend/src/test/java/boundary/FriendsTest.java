package boundary;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

/** Freunde: Anfrage schicken, annehmen, ablehnen, entfernen – alles nur im eigenen Namen. */
@QuarkusTest
class FriendsTest {

    @jakarta.inject.Inject
    control.FriendshipRepository friendships;

    private String newPlayer(String prefix) {
        String id = prefix + "-" + System.nanoTime();
        Login.as(id).contentType("application/json")
                .body("{\"id\":\"" + id + "\",\"name\":\"" + id + "\",\"latitude\":48.3,\"longitude\":14.3}")
                .when().post("/api/players").then().statusCode(200);
        return id;
    }

    private io.restassured.response.ValidatableResponse sendRequest(String from, String to) {
        return Login.as(from).contentType("application/json")
                .body("{\"fromPlayerId\":\"" + from + "\",\"toPlayerId\":\"" + to + "\"}")
                .when().post("/api/friends/requests").then();
    }

    private long request(String from, String to) {
        return ((Number) sendRequest(from, to).statusCode(200).extract().path("id")).longValue();
    }

    private io.restassured.response.ValidatableResponse answer(String as, long requestId, String action) {
        return Login.as(as).contentType("application/json")
                .when().post("/api/friends/requests/" + requestId + "/" + action).then();
    }

    private List<String> friendsOf(String p) {
        return Login.as(p).when().get("/api/friends/list?playerId=" + p).then().statusCode(200)
                .extract().jsonPath().getList("playerId", String.class);
    }

    @Test
    void requestShowsUpOnBothSides() {
        String a = newPlayer("fr-a"), b = newPlayer("fr-b");
        long id = request(a, b);

        Login.as(a).when().get("/api/friends/requests/outgoing?playerId=" + a).then().statusCode(200)
                .body("id", hasItem((int) id)).body("[0].status", is("PENDING"));
        Login.as(b).when().get("/api/friends/requests/incoming?playerId=" + b).then().statusCode(200)
                .body("fromPlayerId", hasItem(a));
        Login.as(b).when().get("/api/friends/requests/incoming/count?playerId=" + b).then().statusCode(200)
                .body(is("1"));
        // fremde Listen sind tabu
        Login.as(a).when().get("/api/friends/requests/incoming?playerId=" + b).then().statusCode(403);
        Login.as(a).when().get("/api/friends/list?playerId=" + b).then().statusCode(403);
    }

    @Test
    void noRequestToYourselfOrInSomeoneElsesName() {
        String a = newPlayer("fr-self"), b = newPlayer("fr-other");
        sendRequest(a, a).statusCode(400);
        // als b im Namen von a
        Login.as(b).contentType("application/json")
                .body("{\"fromPlayerId\":\"" + a + "\",\"toPlayerId\":\"" + b + "\"}")
                .when().post("/api/friends/requests").then().statusCode(403);
    }

    @Test
    void onlyTheRecipientMayAnswer() {
        String a = newPlayer("fr-ans-a"), b = newPlayer("fr-ans-b"), c = newPlayer("fr-ans-c");
        long id = request(a, b);
        answer(a, id, "accept").statusCode(403); // der Absender selbst
        answer(c, id, "accept").statusCode(403);
        answer(c, id, "decline").statusCode(403);
        answer(b, 999_999_999L, "accept").statusCode(404);
        assertTrue(friendsOf(a).isEmpty());
    }

    @Test
    void acceptMakesFriendsBothWays() {
        String a = newPlayer("fr-acc-a"), b = newPlayer("fr-acc-b");
        long id = request(a, b);
        answer(b, id, "accept").statusCode(200).body("status", is("ACCEPTED"));

        assertEquals(List.of(b), friendsOf(a));
        assertEquals(List.of(a), friendsOf(b));
        Login.as(b).when().get("/api/friends/requests/incoming/count?playerId=" + b).then().body(is("0"));
        sendRequest(a, b).statusCode(409); // schon Freunde
        sendRequest(b, a).statusCode(409);
    }

    @Test
    void declineMakesNoFriendsButAllowsAskingAgain() {
        String a = newPlayer("fr-dec-a"), b = newPlayer("fr-dec-b");
        long id = request(a, b);
        answer(b, id, "decline").statusCode(200).body("status", is("DECLINED"));

        assertTrue(friendsOf(a).isEmpty());
        Login.as(b).when().get("/api/friends/requests/incoming?playerId=" + b).then().body("size()", is(0));
        answer(b, id, "accept").statusCode(409); // abgelehnt ist abgelehnt

        long again = request(a, b);
        answer(b, again, "accept").statusCode(200);
        assertEquals(List.of(b), friendsOf(a));
    }

    @Test
    void removedFriendCannotComeBackWithTheOldRequest() {
        String a = newPlayer("fr-rm-a"), b = newPlayer("fr-rm-b");
        long id = request(a, b);
        answer(b, id, "accept").statusCode(200);

        Login.as(b).when().delete("/api/friends/remove?playerId=" + a + "&friendId=" + b).then().statusCode(403);
        Login.as(a).when().delete("/api/friends/remove?playerId=" + a + "&friendId=" + b).then().statusCode(204);
        assertTrue(friendsOf(a).isEmpty());
        assertTrue(friendsOf(b).isEmpty());
        Login.as(a).when().delete("/api/friends/remove?playerId=" + a + "&friendId=" + b).then().statusCode(404);

        answer(b, id, "accept").statusCode(409);
        assertTrue(friendsOf(a).isEmpty(), "ohne neue Anfrage von a keine Freundschaft");
    }

    @Test
    void mutualRequestsAreBothDoneAfterAccepting() {
        String a = newPlayer("fr-mu-a"), b = newPlayer("fr-mu-b");
        long ab = request(a, b), ba = request(b, a);
        answer(b, ab, "accept").statusCode(200);
        Login.as(a).when().get("/api/friends/requests/incoming/count?playerId=" + a).then().statusCode(200).body(is("0"));

        Login.as(b).when().delete("/api/friends/remove?playerId=" + b + "&friendId=" + a).then().statusCode(204);
        answer(a, ba, "accept").statusCode(409);
        assertTrue(friendsOf(b).isEmpty(), "ohne neue Zustimmung von b keine Freundschaft");
    }

    /** Anfragen aus der Zeit davor können noch offen sein, obwohl die beiden schon Freunde sind. */
    @Test
    void removingAFriendClosesLeftoverRequests() {
        String a = newPlayer("fr-lo-a"), b = newPlayer("fr-lo-b");
        long ba = request(b, a);
        friendships.createIfMissing(a, b);
        Login.as(b).when().delete("/api/friends/remove?playerId=" + b + "&friendId=" + a).then().statusCode(204);
        answer(a, ba, "accept").statusCode(409);
        assertTrue(friendsOf(b).isEmpty());
    }

    @Test
    void requestToUnknownPlayerIsNotStored() {
        String a = newPlayer("fr-unk");
        sendRequest(a, "WIFI:T:WPA;S:Netz;P:geheim;;").statusCode(404);
        Login.as(a).when().get("/api/friends/requests/outgoing?playerId=" + a).then().statusCode(200).body("size()", is(0));
    }

    @Test
    void missingPlayerIdIsABadRequest() {
        String a = newPlayer("fr-400");
        for (String path : new String[]{"/requests/outgoing", "/requests/incoming", "/requests/incoming/count", "/list"}) {
            Login.as(a).when().get("/api/friends" + path).then().statusCode(400);
        }
        Login.as(a).when().delete("/api/friends/remove?playerId=" + a).then().statusCode(400);
        given().when().get("/api/friends/list?playerId=" + a).then().statusCode(401);
    }
}
