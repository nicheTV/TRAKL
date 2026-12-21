package org.traccar.api.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.traccar.storage.StorageException;
import org.traccar.trakl.domain.TraklIdentityResolver;
import org.traccar.trakl.domain.TraklIdentityResolver.Classification;
import org.traccar.trakl.domain.TraklPlatformAuthorizationService;
import org.traccar.trakl.domain.TraklPlatformCapability;

import jakarta.annotation.Priority;
import jakarta.inject.Inject;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import java.io.IOException;

/**
 * Enforces explicit platform-staff capability checks on annotated routes.
 * The Traccar administrator flag is never accepted as staff authority.
 */
@Provider
@TraklPlatformAccess(TraklPlatformCapability.PLATFORM_CONFIGURATION_READ)
@Priority(Priorities.AUTHORIZATION)
public final class TraklPlatformAccessFilter implements ContainerRequestFilter {

    public static final String PLATFORM_STAFF_PROPERTY =
            TraklPlatformAccessFilter.class.getName() + ".platformStaff";

    private static final Logger LOGGER = LoggerFactory.getLogger(TraklPlatformAccessFilter.class);

    private final TraklIdentityResolver identityResolver;
    private final TraklPlatformAuthorizationService authorizationService;

    @Inject
    public TraklPlatformAccessFilter(
            TraklIdentityResolver identityResolver,
            TraklPlatformAuthorizationService authorizationService) {
        this.identityResolver = identityResolver;
        this.authorizationService = authorizationService;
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

        TraklPlatformAccess access = request.getUriInfo().getMatchedResourceMethod()
                .getInvocable().getHandlingMethod().getAnnotation(TraklPlatformAccess.class);
        if (access == null) {
            access = request.getUriInfo().getMatchedResourceMethod().getInvocable()
                    .getHandler().getHandlerClass().getAnnotation(TraklPlatformAccess.class);
        }
        if (access == null) {
            request.abortWith(Response.status(Response.Status.FORBIDDEN).build());
            return;
        }

        final TraklIdentityResolver.Identity identity;
        try {
            identity = identityResolver.resolve(principal.getUserId(), principal.isAdministrator());
        } catch (StorageException | RuntimeException error) {
            LOGGER.warn("Failed to resolve TRAKL identity for platform-protected route", error);
            request.abortWith(Response.status(Response.Status.SERVICE_UNAVAILABLE)
                    .entity("TRAKL identity could not be verified").build());
            return;
        }

        if (identity.classification() != Classification.PLATFORM_STAFF || identity.platformStaff() == null) {
            request.abortWith(Response.status(Response.Status.FORBIDDEN).build());
            return;
        }

        TraklPlatformCapability capability = access.value();
        if (!authorizationService.hasCapability(identity.platformStaff(), capability)) {
            request.abortWith(Response.status(Response.Status.FORBIDDEN).build());
            return;
        }

        request.setProperty(PLATFORM_STAFF_PROPERTY, identity.platformStaff());
    }
}
