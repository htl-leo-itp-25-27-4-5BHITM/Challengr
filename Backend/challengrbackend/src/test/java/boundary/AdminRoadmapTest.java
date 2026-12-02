package boundary;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.*;

/** Roadmap im Dashboard: Stories anlegen, abhaken, verschieben, löschen – nur für Admins. */
@QuarkusTest
class AdminRoadmapTest {

    @Test
    void starterPackCreateCheckMoveAndDelete() {
        // Startpaket nur in eine leere Roadmap
        Login.admin().when().post("/api/admin/roadmap/start").then().statusCode(200)
                .body("size()", greaterThan(10))
                .body("[0].lane", is("JETZT"))
                .body("title", hasItem("Englische Sprache"));
        Login.admin().when().post("/api/admin/roadmap/start").then().statusCode(409);

        String body = """
                {"title":"Test-Story","story":"Als Tester möchte ich etwas, damit es klappt.","area":"Qualität",
                 "lane":"NAECHSTES","priority":"MUSS","target":"bald","points":3,
                 "tasks":[{"title":"Erster Schritt","done":false},{"title":"  ","done":false},{"title":"Zweiter","done":true}]}
                """;
        int id = Login.admin().contentType("application/json").body(body).when().post("/api/admin/roadmap")
                .then().statusCode(200)
                .body("tasks.size()", is(2)) // leere Unterpunkte fallen weg
                .body("tasks[1].done", is(true))
                .extract().path("id");

        Login.admin().contentType("application/json").body("{\"done\":true}")
                .when().put("/api/admin/roadmap/" + id + "/tasks/0").then().statusCode(200).body("tasks[0].done", is(true));
        Login.admin().contentType("application/json").body("{\"done\":true}")
                .when().put("/api/admin/roadmap/" + id + "/tasks/5").then().statusCode(404);
        Login.admin().contentType("application/json").body("{\"lane\":\"ERLEDIGT\"}")
                .when().put("/api/admin/roadmap/" + id + "/lane").then().statusCode(200).body("lane", is("ERLEDIGT"));
        Login.admin().contentType("application/json").body("{\"lane\":\"IRGENDWO\"}")
                .when().put("/api/admin/roadmap/" + id + "/lane").then().statusCode(400);

        Login.admin().contentType("application/json").body(body.replace("\"MUSS\"", "\"WICHTIG\""))
                .when().put("/api/admin/roadmap/" + id).then().statusCode(400);
        Login.admin().contentType("application/json").body(body.replace("Test-Story", "Neu"))
                .when().put("/api/admin/roadmap/" + id).then().statusCode(200).body("title", is("Neu")).body("lane", is("NAECHSTES"));

        Login.as("roadmap-spieler").when().get("/api/admin/roadmap").then().statusCode(403);
        Login.admin().when().delete("/api/admin/roadmap/" + id).then().statusCode(204);
        Login.admin().when().get("/api/admin/roadmap").then().statusCode(200).body("id", not(hasItem(id)));
    }
}
