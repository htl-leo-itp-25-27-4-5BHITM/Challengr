package boundary;

import control.AppClients;
import entity.Challenges;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Header X-App-Platform/X-App-Version: das Backend merkt sich die App und lost Android keine Schrei-, Liegestütz- oder Foto-Challenge zu. */
@QuarkusTest
class AppClientsTest {

    @Inject
    AppClients clients;

    private String newPlayer(String prefix, String platform, String version) {
        String id = prefix + "-" + System.nanoTime();
        var req = Login.as(id).contentType("application/json");
        if (platform != null) req.header("X-App-Platform", platform).header("X-App-Version", version);
        req.body("{\"id\":\"" + id + "\",\"name\":\"Client\",\"latitude\":46.9,\"longitude\":14.9}")
                .when().post("/api/players").then().statusCode(200);
        return id;
    }

    @Test
    void headersAreRemembered() {
        String android = newPlayer("client-and", "Android", "1.0 (3)");
        String old = newPlayer("client-old", null, null);
        String odd = newPlayer("client-odd", "windows", "1");
        assertEquals(new AppClients.Client("android", "1.0 (3)"), clients.of(android));
        assertTrue(clients.isAndroid(android));
        assertNull(clients.of(old), "alter iOS-Build ohne Header");
        assertNull(clients.of(odd), "unbekannte Plattform wird ignoriert");
    }

    @Test
    void androidGetsNoScreamPushUpsOrPhoto() {
        String ios = newPlayer("client-ios", "ios", "2612091527");
        String android = newPlayer("client-and2", "android", "1");
        Challenges scream = new Challenges("Schrei-Challenge: Sei in 10 Sekunden so laut wie möglich.", null);
        Challenges photo = new Challenges("Foto-Beweis: Finde ein rotes Auto und fotografiere es.", null);
        Challenges shake = new Challenges("Shake-Challenge: Schüttle das iPhone 5 Sekunden lang maximal.", null);
        assertTrue(clients.fitsBoth(scream, ios, ios));
        assertFalse(clients.fitsBoth(scream, ios, android));
        assertFalse(clients.fitsBoth(photo, android, ios));
        assertTrue(clients.fitsBoth(shake, ios, android));
    }
}
