package boundary;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.hamcrest.Matchers.*;

/** Roadmap im Dashboard: Stories anlegen, abhaken, verschieben, löschen, abgleichen, Dokumente – nur für Admins. */
@QuarkusTest
class AdminRoadmapTest {

    @Test
    void syncCreateCheckMoveAndDelete() {
        // Vorschau ändert nichts, danach übernehmen, ein zweiter Abgleich findet nichts mehr
        Login.admin().when().post("/api/admin/roadmap/sync?dryRun=true").then().statusCode(200)
                .body("applied", is(false))
                .body("newStories", greaterThan(40))
                .body("newDocs", greaterThan(20));
        Login.admin().when().get("/api/admin/roadmap").then().statusCode(200).body("size()", is(0));
        Login.admin().when().post("/api/admin/roadmap/sync").then().statusCode(200).body("applied", is(true));
        Login.admin().when().post("/api/admin/roadmap/sync?dryRun=true").then().statusCode(200)
                .body("changes.size()", is(0));

        Login.admin().when().get("/api/admin/roadmap").then().statusCode(200)
                .body("[0].lane", is("JETZT"))
                .body("title", hasItem("Englische Sprache"))
                .body("find { it.githubIssue == 28 }.sprint", startsWith("Sprint 3"))
                .body("find { it.githubIssue == 28 }.tags", hasItem("GitHub"))
                .body("find { it.githubIssue == 28 }.tasks[0].tag", is("Backend"))
                .body("find { it.githubIssue == 28 }.doneOn", is("2025-12-03"))
                .body("find { it.githubIssue == 28 }.ref", is("gh-28"));
        Login.admin().when().get("/api/admin/roadmap/commits").then().statusCode(200)
                .body("commits.size()", greaterThan(400))
                .body("commits.find { it.stories.contains('gh-28') }.hash", notNullValue())
                .body("commits[0].hours", nullValue()); // Stunden gibt es nicht mehr
        Login.as("roadmap-spieler").when().get("/api/admin/roadmap/commits").then().statusCode(403);
        Login.admin().when().get("/api/admin/roadmap/docs").then().statusCode(200)
                .body("find { it.title.startsWith('Protokoll Sprint 3') }.storyId", notNullValue())
                .body("find { it.title.startsWith('Protokoll Sprint 3') }.content", nullValue())
                .body("find { it.title.startsWith('Protokoll Sprint 3') }.excerpt", startsWith("Zweiten Spieler auf der Karte"));

        String body = """
                {"title":"Test-Story","story":"Als Tester möchte ich etwas, damit es klappt.","area":"Qualität",
                 "lane":"NAECHSTES","priority":"MUSS","target":"bald","points":3,"tags":["Test"," test ","Karte"],
                 "tasks":[{"title":"Erster Schritt","done":false,"tag":"Swift","issue":7},{"title":"  ","done":false},
                          {"title":"Zweiter","done":true}]}
                """;
        int id = Login.admin().contentType("application/json").body(body).when().post("/api/admin/roadmap")
                .then().statusCode(200)
                .body("tasks.size()", is(2)) // leere Unterpunkte fallen weg
                .body("tasks[1].done", is(true))
                .body("tags", contains("Test", "Karte")) // doppelte Tags fallen weg
                .body("doneOn", nullValue())
                .extract().path("id");

        Login.admin().contentType("application/json").body("{\"done\":true}")
                .when().put("/api/admin/roadmap/" + id + "/tasks/0").then().statusCode(200)
                .body("tasks[0].done", is(true)).body("tasks[0].tag", is("Swift")).body("tasks[0].issue", is(7));
        Login.admin().contentType("application/json").body("{\"done\":true}")
                .when().put("/api/admin/roadmap/" + id + "/tasks/5").then().statusCode(404);
        Login.admin().contentType("application/json").body("{\"lane\":\"ERLEDIGT\"}")
                .when().put("/api/admin/roadmap/" + id + "/lane").then().statusCode(200)
                .body("lane", is("ERLEDIGT")).body("doneOn", notNullValue());
        Login.admin().contentType("application/json").body("{\"lane\":\"IRGENDWO\"}")
                .when().put("/api/admin/roadmap/" + id + "/lane").then().statusCode(400);

        Login.admin().contentType("application/json").body(body.replace("\"MUSS\"", "\"WICHTIG\""))
                .when().put("/api/admin/roadmap/" + id).then().statusCode(400);
        Login.admin().contentType("application/json").body(body.replace("Test-Story", "Neu"))
                .when().put("/api/admin/roadmap/" + id).then().statusCode(200)
                .body("title", is("Neu")).body("lane", is("NAECHSTES")).body("doneOn", nullValue());

        Login.as("roadmap-spieler").when().get("/api/admin/roadmap").then().statusCode(403);
        Login.as("roadmap-spieler").when().get("/api/admin/roadmap/docs").then().statusCode(403);
        Login.admin().when().delete("/api/admin/roadmap/" + id).then().statusCode(204);
        Login.admin().when().get("/api/admin/roadmap").then().statusCode(200).body("id", not(hasItem(id)));
    }

    @Test
    void docsWithTextAndFile() {
        int story = Login.admin().contentType("application/json")
                .body("{\"title\":\"Story für Dokumente\",\"lane\":\"SPAETER\",\"priority\":\"KANN\",\"points\":0}")
                .when().post("/api/admin/roadmap").then().statusCode(200).extract().path("id");

        int doc = Login.admin().contentType("application/json")
                .body("{\"title\":\"Entscheidung Test\",\"kind\":\"ENTSCHEIDUNG\",\"tags\":[\"Test\"],\"storyId\":" + story
                        + ",\"content\":\"# Überschrift\\n\\n**Fett** und eine Liste:\\n- eins\"}")
                .when().post("/api/admin/roadmap/docs").then().statusCode(200)
                .body("content", startsWith("# Überschrift"))
                .body("excerpt", is("Fett und eine Liste: eins")) // Überschriften fallen weg
                .extract().path("id");
        Login.admin().contentType("application/json").body("{\"title\":\"x\",\"kind\":\"ENTSCHEIDUNG\"}")
                .when().post("/api/admin/roadmap/docs").then().statusCode(400);
        Login.admin().contentType("application/json").body("{\"title\":\"Falsche Art\",\"kind\":\"ROMAN\"}")
                .when().post("/api/admin/roadmap/docs").then().statusCode(400);
        Login.admin().contentType("application/json").body("{\"title\":\"Ohne Story\",\"storyId\":999999}")
                .when().post("/api/admin/roadmap/docs").then().statusCode(400);

        // PDF wird direkt angezeigt, HTML nur als Download
        byte[] pdf = "%PDF-1.4 kleines Test-PDF".getBytes(StandardCharsets.US_ASCII);
        Login.admin().contentType("application/pdf").body(pdf)
                .when().put("/api/admin/roadmap/docs/" + doc + "/file?name=Protokoll März.pdf").then().statusCode(200)
                .body("fileName", is("Protokoll März.pdf")).body("fileSize", is(pdf.length))
                .body("contentType", is("application/pdf"));
        Login.admin().when().get("/api/admin/roadmap/docs/" + doc + "/file").then().statusCode(200)
                .contentType("application/pdf")
                .header("Content-Disposition", startsWith("inline"))
                .body(is("%PDF-1.4 kleines Test-PDF"));
        Login.admin().contentType("text/html").body("<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8))
                .when().put("/api/admin/roadmap/docs/" + doc + "/file?name=boese.html").then().statusCode(200)
                .body("contentType", is("application/octet-stream"));
        Login.admin().when().get("/api/admin/roadmap/docs/" + doc + "/file").then().statusCode(200)
                .header("Content-Disposition", startsWith("attachment"));

        // Story löschen → Dokument bleibt, ohne Story
        Login.admin().when().delete("/api/admin/roadmap/" + story).then().statusCode(204);
        Login.admin().when().get("/api/admin/roadmap/docs/" + doc).then().statusCode(200).body("storyId", nullValue());
        Login.admin().when().delete("/api/admin/roadmap/docs/" + doc).then().statusCode(204);
        Login.admin().when().get("/api/admin/roadmap/docs/" + doc).then().statusCode(404);
    }
}
