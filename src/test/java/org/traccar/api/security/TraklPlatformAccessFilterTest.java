package org.traccar.api.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.traccar.trakl.domain.TraklIdentityResolver;
import org.traccar.trakl.domain.TraklPlatformAuthorizationService;
import org.traccar.trakl.domain.TraklPlatformCapability;
import org.traccar.trakl.domain.TraklPlatformStaff;
import org.traccar.trakl.domain.TraklPlatformStaffRole;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import java.lang.reflect.Method;
import java.util.Date;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

public class TraklPlatformAccessFilterTest {

    private TraklIdentityResolver resolver;
    private TraklPlatformAuthorizationService authorization;
    private ContainerRequestContext request;
    private TraklPlatformAccessFilter filter;

    @BeforeEach
    public void setUp() throws Exception {
        resolver = mock(TraklIdentityResolver.class);
        authorization = new TraklPlatformAuthorizationService();
        filter = new TraklPlatformAccessFilter(
                resolver, authorization, TraklPlatformCapability.CUSTOMER_TRACKING_READ);
        request = mock(ContainerRequestContext.class);
        SecurityContext securityContext = mock(SecurityContext.class);
        when(request.getSecurityContext()).thenReturn(securityContext);
        when(request.getMethod()).thenReturn("GET");
        var uriInfo = mock(jakarta.ws.rs.core.UriInfo.class);
        var matched = mock(org.glassfish.jersey.server.model.ResourceMethod.class);
        var invocable = mock(org.glassfish.jersey.server.model.Invocable.class);
        when(request.getUriInfo()).thenReturn(uriInfo);
        when(uriInfo.getMatchedResourceMethod()).thenReturn(matched);
        when(matched.getInvocable()).thenReturn(invocable);
        when(invocable.getHandlingMethod()).thenReturn(ProtectedResource.class.getMethod("read"));
    }

    @Test
    public void acceptsPlatformAdminForDeclaredCapabilityAndSetsStaffIdentity() throws Exception {
        var staff = new TraklPlatformStaff(1, 100, TraklPlatformStaffRole.PLATFORM_ADMIN);
        when(request.getSecurityContext().getUserPrincipal()).thenReturn(principal(100, false));
        when(resolver.resolve(100, false)).thenReturn(identity(staff));

        filter.filter(request);

        verify(request).setProperty(TraklPlatformAccessFilter.PLATFORM_STAFF_PROPERTY, staff);
    }

    @Test
    public void deniesOperationsRoleCustomerTrackingCapability() throws Exception {
        var staff = new TraklPlatformStaff(2, 200, TraklPlatformStaffRole.PLATFORM_OPERATIONS);
        when(request.getSecurityContext().getUserPrincipal()).thenReturn(principal(200, false));
        when(resolver.resolve(200, false)).thenReturn(identity(staff));

        filter.filter(request);

        verifyForbidden();
    }

    @Test
    public void deniesSupportAgentWithoutScopedGrantEnforcement() throws Exception {
        var staff = new TraklPlatformStaff(3, 300, TraklPlatformStaffRole.SUPPORT_AGENT);
        when(request.getSecurityContext().getUserPrincipal()).thenReturn(principal(300, false));
        when(resolver.resolve(300, false)).thenReturn(identity(staff));

        filter.filter(request);

        verifyForbidden();
    }

    @Test
    public void rejectsCustomerStaffConflictAndUnassignedAdministrator() throws Exception {
        when(request.getSecurityContext().getUserPrincipal()).thenReturn(principal(400, true));
        when(resolver.resolve(400, true)).thenReturn(new TraklIdentityResolver.Identity(
                TraklIdentityResolver.Classification.IDENTITY_CONFLICT, null, null));

        filter.filter(request);

        verifyForbidden();
    }

    @Test
    public void rejectsMissingPrincipal() throws Exception {
        filter.filter(request);

        verify(request).abortWith(org.mockito.ArgumentMatchers.argThat(
                response -> response.getStatus() == Response.Status.UNAUTHORIZED.getStatusCode()));
        verifyNoInteractions(resolver);
    }

    @Test
    public void skipsOptionsRequest() throws Exception {
        when(request.getMethod()).thenReturn("OPTIONS");

        filter.filter(request);

        verifyNoInteractions(resolver);
        verify(request, org.mockito.Mockito.never()).abortWith(org.mockito.ArgumentMatchers.any());
    }

    private void verifyForbidden() {
        verify(request).abortWith(org.mockito.ArgumentMatchers.argThat(
                response -> response.getStatus() == Response.Status.FORBIDDEN.getStatusCode()));
    }

    private static UserPrincipal principal(long userId, boolean administrator) {
        return new UserPrincipal(userId, new Date(), 1L, administrator);
    }

    private static TraklIdentityResolver.Identity identity(TraklPlatformStaff staff) {
        return new TraklIdentityResolver.Identity(
                TraklIdentityResolver.Classification.PLATFORM_STAFF, null, staff);
    }

    @TraklPlatformAccess(TraklPlatformCapability.CUSTOMER_TRACKING_READ)
    public static class ProtectedResource {
        public void read() {
        }
    }
}
