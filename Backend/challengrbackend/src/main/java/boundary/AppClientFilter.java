package boundary;

import control.AppClients;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.ext.Provider;

/** Merkt sich die App aus den Headern {@code X-App-Platform}, {@code X-App-Version} und {@code X-App-Features}. */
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
        clients.remember(identity.getPrincipal().getName(), platform, ctx.getHeaderString("X-App-Version"),
                ctx.getHeaderString("X-App-Features"));
    }
}
