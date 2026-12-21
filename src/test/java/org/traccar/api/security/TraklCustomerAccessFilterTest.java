package org.traccar.api.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.traccar.trakl.domain.TraklCustomerContext;
import org.traccar.trakl.domain.TraklCustomerType;
import org.traccar.trakl.domain.TraklIdentityResolver;
import org.traccar.trakl.domain.TraklRole;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import java.util.Date;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

public class TraklCustomerAccessFilterTest {

    private TraklIdentityResolver resolver;
    private TraklCustomerAccessFilter filter;
    private ContainerRequestContext request;

    @BeforeEach
    public void setUp() {
        resolver = mock(TraklIdentityResolver.class);
        filter = new TraklCustomerAccessFilter(resolver);
        request = mock(ContainerRequestContext.class);
        SecurityContext securityContext = mock(SecurityContext.class);
        when(request.getSecurityContext()).thenReturn(securityContext);
        when(request.getMethod()).thenReturn("GET");
    }

    @Test
    public void acceptsVerifiedOrdinaryCustomerAndSetsContext() throws Exception {
        var principal = new UserPrincipal(100, new Date(), 1L, false);
        when(request.getSecurityContext().getUserPrincipal()).thenReturn(principal);
        TraklCustomerContext context = context();
        when(resolver.resolve(100, false)).thenReturn(new TraklIdentityResolver.Identity(
                TraklIdentityResolver.Classification.CUSTOMER, context, null));

        filter.filter(request);

        verify(request).setProperty(TraklCustomerAccessFilter.CUSTOMER_CONTEXT_PROPERTY, context);
    }

    @Test
    public void rejectsCustomerWithLegacyAdministratorFlag() throws Exception {
        when(request.getSecurityContext().getUserPrincipal()).thenReturn(new UserPrincipal(100, new Date(), 1L, true));
        when(resolver.resolve(100, true)).thenReturn(new TraklIdentityResolver.Identity(
                TraklIdentityResolver.Classification.CUSTOMER_ADMIN_FLAGGED, context(), null));

        filter.filter(request);

        verify(request).abortWith(org.mockito.ArgumentMatchers.argThat(
                response -> response.getStatus() == Response.Status.FORBIDDEN.getStatusCode()));
    }

    @Test
    public void rejectsUnassignedAdministrator() throws Exception {
        when(request.getSecurityContext().getUserPrincipal()).thenReturn(new UserPrincipal(200, new Date(), 2L, true));
        when(resolver.resolve(200, true)).thenReturn(new TraklIdentityResolver.Identity(
                TraklIdentityResolver.Classification.UNASSIGNED_ADMIN, null, null));

        filter.filter(request);

        verify(request).abortWith(org.mockito.ArgumentMatchers.argThat(
                response -> response.getStatus() == Response.Status.FORBIDDEN.getStatusCode()));
    }

    @Test
    public void rejectsMissingPrincipal() throws Exception {
        filter.filter(request);

        verify(request).abortWith(org.mockito.ArgumentMatchers.argThat(
                response -> response.getStatus() == Response.Status.UNAUTHORIZED.getStatusCode()));
    }

    @Test
    public void returnsServiceUnavailableWhenIdentityCannotBeResolved() throws Exception {
        var principal = new UserPrincipal(100, new Date(), 1L, false);
        when(request.getSecurityContext().getUserPrincipal()).thenReturn(principal);
        when(resolver.resolve(100, false)).thenThrow(new IllegalStateException("database unavailable"));

        filter.filter(request);

        verify(request).abortWith(org.mockito.ArgumentMatchers.argThat(
                response -> response.getStatus() == Response.Status.SERVICE_UNAVAILABLE.getStatusCode()));
    }

    @Test
    public void skipsIdentityResolutionForOptionsRequest() throws Exception {
        when(request.getMethod()).thenReturn("OPTIONS");

        filter.filter(request);

        verifyNoInteractions(resolver);
        verify(request, org.mockito.Mockito.never()).abortWith(org.mockito.ArgumentMatchers.any());
    }

    private static TraklCustomerContext context() {
        return new TraklCustomerContext(1, 10, 100, TraklCustomerType.FLEET, TraklRole.FLEET_OWNER);
    }
}
