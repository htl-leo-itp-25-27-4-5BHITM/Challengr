package boundary;

import control.PracticeBot;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import security.CurrentPlayer;

/**
 * Für die Auswahl vor dem Herausfordern: Wie viele Liga-Battles gegen diesen Spieler zählen heute noch?
 * Gerechnet wird nur mit den eigenen Battles, über fremde Paare verrät das nichts. Übungs-Bot: 204.
 */
@Path("/api/league/rated-left")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class RatedLeftResource {

    public record RatedLeft(int left, int limit) {}

    @Inject
    CurrentPlayer current;

    @Inject
    BattleService battles;

    @GET
    @Path("/{opponentId}")
    public Response get(@PathParam("opponentId") String opponentId) {
        if (PracticeBot.is(opponentId)) return Response.noContent().build();
        return Response.ok(new RatedLeft(battles.ratedLeftToday(current.id(), opponentId),
                BattleService.RATED_PER_PAIR_AND_DAY)).build();
    }
}
