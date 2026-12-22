package org.traccar.api.security;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.FeatureContext;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import java.lang.reflect.Method;
import java.util.Date;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.traccar.trakl.domain.TraklIdentityResolver;
import org.traccar.trakl.domain.TraklPlatformAuthorizationService;
import org.traccar.trakl.domain.TraklPlatformCapability;
import org.traccar.trakl.domain.TraklPlatformStaff;
import org.traccar.trakl.domain.TraklPlatformStaffRole;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.FeatureContext;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import java.lang.reflect.Method;
import java.util.Date;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.traccar.trakl.domain.TraklIdentityResolver;
import org.traccar.trakl.domain.TraklPlatformAuthorizationService;
import org.traccar.trakl.domain.TraklPlatformCapability;
import org.traccar.trakl.domain.TraklPlatformStaff;
import org.traccar.trakl.domain.TraklPlatformStaffRole;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class TraklPlatformAccessDynamicFeatureTest {

    @Test
    public void registersMethodCapabilityInPreferenceToClassCapability() throws Exception {
        TraklIdentityResolver resolver = mock(TraklIdentityResolver.class);
        TraklPlatformAccessDynamicFeature feature = new TraklPlatformAccessDynamicFeature(
                resolver, new TraklPlatformAuthorizationService());
        ResourceInfo resourceInfo = mock(ResourceInfo.class);
        FeatureContext featureContext = mock(FeatureContext.class);
        Method method = MethodProtectedResource.class.getDeclaredMethod("positions");
        doReturn(MethodProtectedResource.class).when(resourceInfo).getResourceClass();
        when(resourceInfo.getResourceMethod()).thenReturn(method);

        feature.configure(resourceInfo, featureContext);

        ArgumentCaptor<TraklPlatformAccessFilter> captor =
                ArgumentCaptor.forClass(TraklPlatformAccessFilter.class);
        verify(featureContext).register(captor.capture());

        TraklPlatformStaff operations = new TraklPlatformStaff(
                2, 200, TraklPlatformStaffRole.PLATFORM_OPERATIONS);
        when(resolver.resolve(200, false)).thenReturn(new TraklIdentityResolver.Identity(
                TraklIdentityResolver.Classification.PLATFORM_STAFF, null, operations));
        ContainerRequestContext request = request(200);
        captor.getValue().filter(request);

        verify(request).abortWith(org.mockito.ArgumentMatchers.argThat(
                response -> response.getStatus() == Response.Status.FORBIDDEN.getStatusCode()));
    }

    @Test
    public void registersClassCapabilityWhenMethodHasNoOverride() throws Exception {
        TraklIdentityResolver resolver = mock(TraklIdentityResolver.class);
        TraklPlatformAccessDynamicFeature feature = new TraklPlatformAccessDynamicFeature(
                resolver, new TraklPlatformAuthorizationService());
        ResourceInfo resourceInfo = mock(ResourceInfo.class);
        FeatureContext featureContext = mock(FeatureContext.class);
        Method method = ClassProtectedResource.class.getDeclaredMethod("diagnostics");
        doReturn(ClassProtectedResource.class).when(resourceInfo).getResourceClass();
        when(resourceInfo.getResourceMethod()).thenReturn(method);

        feature.configure(resourceInfo, featureContext);

        ArgumentCaptor<TraklPlatformAccessFilter> captor =
                ArgumentCaptor.forClass(TraklPlatformAccessFilter.class);
        verify(featureContext).register(captor.capture());

        TraklPlatformStaff operations = new TraklPlatformStaff(
                2, 200, TraklPlatformStaffRole.PLATFORM_OPERATIONS);
        when(resolver.resolve(200, false)).thenReturn(new TraklIdentityResolver.Identity(
                TraklIdentityResolver.Classification.PLATFORM_STAFF, null, operations));
        ContainerRequestContext request = request(200);
        captor.getValue().filter(request);

        verify(request).setProperty(TraklPlatformAccessFilter.PLATFORM_STAFF_PROPERTY, operations);
    }

    private static ContainerRequestContext request(long userId) {
        ContainerRequestContext request = mock(ContainerRequestContext.class);
        SecurityContext securityContext = mock(SecurityContext.class);
        when(request.getSecurityContext()).thenReturn(securityContext);
        when(request.getMethod()).thenReturn("GET");
        when(securityContext.getUserPrincipal()).thenReturn(
                new UserPrincipal(userId, new Date(), 1L, false));
        return request;
    }

    @TraklPlatformAccess(TraklPlatformCapability.INFRASTRUCTURE_DIAGNOSTICS_READ)
    private static final class MethodProtectedResource {

        @TraklPlatformAccess(TraklPlatformCapability.CUSTOMER_TRACKING_READ)
        public void positions() {
        }

    }

    @TraklPlatformAccess(TraklPlatformCapability.INFRASTRUCTURE_DIAGNOSTICS_READ)
    private static final class ClassProtectedResource {

        public void diagnostics() {
        }

    }

}
