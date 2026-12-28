package org.traccar.api.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.traccar.storage.StorageException;
import org.traccar.trakl.domain.TraklIdentityResolver;
import org.traccar.trakl.domain.TraklIdentityResolver.Classification;

import jakarta.annotation.Priority;
import jakarta.inject.Inject;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import java.io.IOException;

/**
 * Keeps inherited Traccar resource behavior away from TRAKL-managed identities until
 * customer and platform-staff capabilities are explicitly defined for those resources.
 */
@Provider
@TraklLegacyResourceAccess
@Priority(Priorities.AUTHORIZATION)
public final class TraklLegacyResourceAccessFilter implements ContainerRequestFilter {

    private static final Logger LOGGER = LoggerFactory.getLogger(TraklLegacyResourceAccessFilter.class);

    private final TraklIdentityResolver identityResolver;

    @Inject
    public TraklLegacyResourceAccessFilter(TraklIdentityResolver identityResolver) {
        this.identityResolver = identityResolver;
    }

    @Override
    public void filter(ContainerRequestContext request) throws IOException {
        if (request.getMethod().equals("OPTIONS")) {
            return;
        }

        if (!(request.getSecurityContext().getUserPrincipal() instanceof UserPrincipal principal)) {
            request.abortWith(Response.status(Response.Status.UNAUTHORIZED).build());
            return;
        }

        final TraklIdentityResolver.Identity identity;
        try {
            identity = identityResolver.resolve(principal.getUserId(), principal.isAdministrator());
        } catch (StorageException | RuntimeException error) {
            LOGGER.warn("Failed to resolve TRAKL identity for legacy resource route", error);
            request.abortWith(Response.status(Response.Status.SERVICE_UNAVAILABLE)
                    .entity("TRAKL identity could not be verified").build());
            return;
        }

        if (identity == null) {
            request.abortWith(Response.status(Response.Status.SERVICE_UNAVAILABLE)
                    .entity("TRAKL identity could not be verified").build());
            return;
        }

        if (identity.classification() != Classification.UNASSIGNED_USER) {
            request.abortWith(Response.status(Response.Status.FORBIDDEN).build());
        }
    }
}
