package boundary;

import control.PushTokenRepository;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import security.CurrentPlayer;

/** Gerät für Push-Benachrichtigungen an- und abmelden. */
@Path("/api/push")
@Authenticated
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class PushResource {

    /** token = APNs-Gerätetoken (hex) bzw. FCM-Token, topic = Bundle-ID/Paketname, sandbox = Entwickler-Build,
     *  platform = "ios" (fehlt bei alten iOS-Builds) oder "android" */
    public record DeviceDTO(String token, String topic, boolean sandbox, String platform) {}

    @Inject
    CurrentPlayer me;

    @Inject
    PushTokenRepository tokens;

    @POST
    @Path("/token")
    public void register(DeviceDTO dto) {
        boolean android = dto != null && "android".equals(dto.platform());
        // FCM-Token: "<id>:<Schlüssel>", Groß-/Kleinschreibung zählt
        String format = android ? "[A-Za-z0-9_\\-]+:[A-Za-z0-9_\\-]{20,199}" : "[0-9a-fA-F]{32,200}";
        if (dto == null || dto.token() == null || dto.token().length() > 200 || !dto.token().matches(format)) {
            throw new WebApplicationException("Ungültiges Token", 400);
        }
        if (dto.topic() == null || !dto.topic().matches("[A-Za-z0-9._\\-]{3,100}")) {
            throw new WebApplicationException("Ungültige App", 400);
        }
        String platform = android ? "android" : "ios";
        try {
            tokens.register(me.id(), normalize(dto.token()), dto.topic(), dto.sandbox(), platform);
        } catch (jakarta.persistence.PersistenceException e) {
            // Beim ersten Start meldet sich die App fast gleichzeitig zweimal an: Das Token gibt es jetzt, also nur aktualisieren
            tokens.register(me.id(), normalize(dto.token()), dto.topic(), dto.sandbox(), platform);
        }
    }

    @DELETE
    @Path("/token/{token}")
    public void unregister(@PathParam("token") String token) {
        tokens.remove(me.id(), normalize(token));
    }

    /** APNs-Tokens klein geschrieben speichern; FCM-Tokens (mit ":") bleiben, wie sie sind. */
    private static String normalize(String token) {
        return token.contains(":") ? token : token.toLowerCase();
    }
}
