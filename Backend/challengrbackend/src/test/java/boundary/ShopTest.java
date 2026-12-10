package boundary;

import control.PlayerRepository;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

/** Shop: Kauf zieht genau den Preis ab und zählt den Besitz hoch; ohne genug Coins passiert nichts. */
@QuarkusTest
class ShopTest {

    // Preise aus reference-data.sql
    private static final String TROPHY = "trophy";       // 100
    private static final String LEGENDARY = "full_stealth_potion"; // 800

    @Inject
    PlayerRepository playerRepository;

    private String newPlayer(String prefix) {
        String id = prefix + "-" + System.nanoTime();
        Login.as(id).contentType("application/json")
                .body("{\"id\":\"" + id + "\",\"name\":\"" + id + "\",\"latitude\":48.3,\"longitude\":14.3}")
                .when().post("/api/players").then().statusCode(200);
        return id;
    }

    private void setPoints(String id, int points) {
        QuarkusTransaction.requiringNew().run(() -> playerRepository.findById(id).setPoints(points));
    }

    private int points(String id) {
        return QuarkusTransaction.requiringNew().call(() -> playerRepository.findById(id).getPoints());
    }

    private io.restassured.response.ValidatableResponse buy(String p, String itemCode) {
        return Login.as(p).contentType("application/json").body("{\"itemCode\":\"" + itemCode + "\"}")
                .when().post("/api/shop/players/" + p + "/purchase").then();
    }

    @Test
    void buyingCostsThePriceAndCountsUp() {
        String p = newPlayer("shop-buy");
        setPoints(p, 250);

        buy(p, TROPHY).statusCode(200)
                .body("success", is(true)).body("remainingPoints", is(150)).body("newQuantity", is(1));
        buy(p, TROPHY).statusCode(200)
                .body("remainingPoints", is(50)).body("newQuantity", is(2));
        assertEquals(50, points(p));

        Login.as(p).when().get("/api/shop/players/" + p + "/items").then().statusCode(200)
                .body("size()", is(1))
                .body("[0].itemCode", is(TROPHY)).body("[0].quantity", is(2));
    }

    @Test
    void notEnoughCoinsBuysNothing() {
        String p = newPlayer("shop-broke");
        setPoints(p, 799);

        buy(p, LEGENDARY).statusCode(409)
                .body("success", is(false)).body("remainingPoints", is(799));
        assertEquals(799, points(p));
        Login.as(p).when().get("/api/shop/players/" + p + "/items").then().body("size()", is(0));

        setPoints(p, 800); // genau der Preis reicht
        buy(p, LEGENDARY).statusCode(200).body("remainingPoints", is(0));
    }

    @Test
    void badRequestsCostNothing() {
        String p = newPlayer("shop-bad");
        setPoints(p, 1000);

        buy(p, "gibts-nicht").statusCode(404).body("success", is(false));
        buy(p, "").statusCode(400);
        Login.as(p).contentType("application/json").body("{}")
                .when().post("/api/shop/players/" + p + "/purchase").then().statusCode(400);
        assertEquals(1000, points(p));
    }

    @Test
    void ownItemsArePrivate() {
        String a = newPlayer("shop-a"), b = newPlayer("shop-b");
        Login.as(a).when().get("/api/shop/players/" + b + "/items").then().statusCode(403);
        Login.as(a).when().get("/api/shop/items").then().statusCode(200)
                .body("code", hasItems(TROPHY, LEGENDARY));
    }
}
