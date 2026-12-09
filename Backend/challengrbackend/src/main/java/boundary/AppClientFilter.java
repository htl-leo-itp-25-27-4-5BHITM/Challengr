package boundary;

import control.AppClients;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.ext.Provider;

/** Merkt sich Plattform und Version der App aus den Headern {@code X-App-Platform} und {@code X-App-Version}. */
@Provider
@ApplicationScoped
public class AppClientFilter implements ContainerRequestFilter {

    @Inject
    SecurityIdentity identity;

    @Inject
    AppClients clients;

    @Override
    public void filter(ContainerRequestContext ctx) {
        String platform = ctx.getHeaderString("X-App-Platform");
        if (platform == null || identity == null || identity.isAnonymous()) return;
        clients.remember(identity.getPrincipal().getName(), platform, ctx.getHeaderString("X-App-Version"));
    }
}
