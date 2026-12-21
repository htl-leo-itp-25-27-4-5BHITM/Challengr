package boundary;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Datenbank-Schema im Dashboard: nur Admins, alle eigenen Tabellen, keine Keycloak-Tabellen, logische Beziehungen. */
@QuarkusTest
class AdminErdTest {

    @Test
    void onlyAdmins() {
        given().when().get("/api/admin/erd").then().statusCode(401);
        Login.as("normal-" + System.nanoTime()).when().get("/api/admin/erd").then().statusCode(403);
    }

    @Test
    void allDomainTablesWithRelations() {
        Login.admin().when().get("/api/admin/erd").then().statusCode(200)
                .body("tables.name", hasItems("player", "battle", "friendship", "sticker_stock", "quest_claim", "roadmap_doc", "admin_audit"))
                .body("tables.name", not(hasItem("realm")))
                .body("tables.find { it.name == 'player' }.primaryKey", contains("id"))
                .body("tables.find { it.name == 'challenge_categories' }.rowCount", greaterThan(0))
                // echter Fremdschlüssel
                .body("relations.findAll { it.fromTable == 'battle' && it.fromColumns[0] == 'challenge_id' }.logical", contains(false))
                // nur ID-Spalte, ohne Fremdschlüssel
                .body("relations.findAll { it.fromTable == 'friendship' && it.fromColumns[0] == 'player_a_id' }.toTable", contains("player"))
                .body("relations.findAll { it.fromTable == 'friendship' && it.fromColumns[0] == 'player_a_id' }.logical", contains(true));
    }

    @Test
    void tablePreviewOnlyForOwnTablesAndMasked() {
        Login.admin().when().get("/api/admin/erd/table/player?limit=5").then().statusCode(200)
                .body("table", is("player")).body("columns", hasItem("id"));
        Login.admin().when().get("/api/admin/erd/table/user_entity").then().statusCode(403);
        assertEquals("[3 Bytes]", AdminErdResource.preview("data", new byte[3]));
        assertEquals("••••wxyz", AdminErdResource.preview("token", "abcdefwxyz"));
    }
}
