package boundary;

import control.BannedException;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.ext.Provider;
import org.jboss.logging.Logger;

import java.time.Instant;
import java.util.List;

/**
 * Blocks banned players from using the API.
 *
 * Der Spieler kommt aus dem Login (Keycloak-Token bzw. in Dev/Test aus dem X-Player-Id-Login),
 * nicht mehr aus einem frei setzbaren Header. Ist er gesperrt, gibt es 403 mit JSON-Body.
 */
@Provider
@Priority(Priorities.AUTHORIZATION)
@ApplicationScoped
public class BanEnforcementFilter implements ContainerRequestFilter {

    private static final Logger LOG = Logger.getLogger(BanEnforcementFilter.class);

    @Inject
    EntityManager em;

    @Inject
    io.quarkus.security.identity.SecurityIdentity identity;

    @Override
    public void filter(ContainerRequestContext ctx) {
        String path = ctx.getUriInfo().getPath();
        if (path == null) {
            return;
        }
        // Quarkus liefert "/api/…" – ohne das griff der Filter nie (aufgefallen über die Testabdeckung)
        if (path.startsWith("/")) {
            path = path.substring(1);
        }

        if (LOG.isDebugEnabled()) {
            LOG.debugf("BanEnforcementFilter path=%s", path);
        }

        // Only enforce on API routes.
        if (!path.startsWith("api/")) {
            return;
        }

        // Allow-list: endpoints used before the app knows the player id.
        if (path.startsWith("api/admin/")) {
            return;
        }
        // Gesperrte dürfen ihr Konto trotzdem löschen (App-Store-Regel 5.1.1(v), DSGVO).
        if (path.equals("api/players/me") && "DELETE".equals(ctx.getMethod())) {
            return;
        }
        // No further allow-list here. We only enforce when a client presents a player id.

        String playerId = identity == null || identity.isAnonymous() ? null : trimToNull(identity.getPrincipal().getName());
        if (playerId == null) {
            return; // no user context presented
        }

        // Nur die Bann-Felder lesen, keinen Player laden: der läge sonst veraltet in der Session der Anfrage
        // und z. B. der Sticker-Kauf antwortete danach mit dem alten Coin-Stand.
        List<Object[]> rows = em.createQuery("SELECT p.banUntil, p.banReason FROM Player p WHERE p.id = :id", Object[].class)
                .setParameter("id", playerId)
                .getResultList();
        if (rows.isEmpty()) {
            return;
        }

        Instant banUntil = (Instant) rows.get(0)[0];
        if (banUntil != null && banUntil.isAfter(Instant.now())) {
            ctx.abortWith(new BannedExceptionMapper().toResponse(new BannedException(banUntil, (String) rows.get(0)[1])));
        }
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
