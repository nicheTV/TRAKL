package org.traccar.api.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.traccar.trakl.domain.TraklIdentityResolver;
import org.traccar.trakl.domain.TraklIdentityResolver.Classification;
import org.traccar.trakl.domain.TraklCustomerContext;
import org.traccar.storage.StorageException;

import jakarta.annotation.Priority;
import jakarta.inject.Inject;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import java.io.IOException;

/**
 * Applies TRAKL customer identity policy only to explicitly annotated routes.
 * Authentication remains the responsibility of SecurityRequestFilter.
 */
@Provider
@TraklCustomerAccess
@Priority(Priorities.AUTHORIZATION)
public final class TraklCustomerAccessFilter implements ContainerRequestFilter {

    public static final String CUSTOMER_CONTEXT_PROPERTY =
            TraklCustomerAccessFilter.class.getName() + ".customerContext";

    private static final Logger LOGGER = LoggerFactory.getLogger(TraklCustomerAccessFilter.class);

    private final TraklIdentityResolver identityResolver;

    @Inject
    public TraklCustomerAccessFilter(TraklIdentityResolver identityResolver) {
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
            LOGGER.warn("Failed to resolve TRAKL identity for customer-protected route", error);
            request.abortWith(Response.status(Response.Status.SERVICE_UNAVAILABLE)
                    .entity("TRAKL identity could not be verified").build());
            return;
        }

        if (identity.classification() != Classification.CUSTOMER || identity.customerContext() == null) {
            request.abortWith(Response.status(Response.Status.FORBIDDEN).build());
            return;
        }

        request.setProperty(CUSTOMER_CONTEXT_PROPERTY, identity.customerContext());
    }
}
