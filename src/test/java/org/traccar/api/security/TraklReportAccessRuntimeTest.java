package org.traccar.api.security;

import com.google.inject.AbstractModule;
import com.google.inject.Guice;
import com.google.inject.Injector;
import org.eclipse.jetty.ee10.servlet.ServletContextHandler;
import org.eclipse.jetty.ee10.servlet.ServletHolder;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.glassfish.jersey.server.ResourceConfig;
import org.glassfish.jersey.servlet.ServletContainer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.traccar.Main;
import org.traccar.api.resource.ReportResource;
import org.traccar.broadcast.BroadcastService;
import org.traccar.config.Config;
import org.traccar.helper.LogAction;
import org.traccar.model.UserRestrictions;
import org.traccar.reports.CombinedReportProvider;
import org.traccar.reports.DevicesReportProvider;
import org.traccar.reports.EventsReportProvider;
import org.traccar.reports.GeofenceReportProvider;
import org.traccar.reports.RouteReportProvider;
import org.traccar.reports.StopsReportProvider;
import org.traccar.reports.SummaryReportProvider;
import org.traccar.reports.TripsReportProvider;
import org.traccar.reports.common.ReportMailer;
import org.traccar.session.cache.CacheManager;
import org.traccar.storage.Storage;
import org.traccar.trakl.domain.TraklCustomerContext;
import org.traccar.trakl.domain.TraklCustomerType;
import org.traccar.trakl.domain.TraklIdentityResolver;
import org.traccar.trakl.domain.TraklReportDeviceAuthorizationService;
import org.traccar.trakl.domain.TraklRole;
import org.traccar.api.security.PermissionsService;

import jakarta.annotation.Priority;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.core.SecurityContext;
import jakarta.ws.rs.ext.Provider;
import java.lang.reflect.Field;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.Principal;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class TraklReportAccessRuntimeTest {

    private static final long CUSTOMER_USER_ID = 100;
    private static final long NON_CUSTOMER_USER_ID = 200;

    private static Server server;
    private static int port;
    private static Field injectorField;
    private static Injector previousInjector;
    private static TraklIdentityResolver identityResolver;
    private static TraklReportDeviceAuthorizationService authorizationService;
    private static RouteReportProvider routeReportProvider;
    private static TraklCustomerContext customerContext;
    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

    @BeforeAll
    public static void startJerseyRuntime() throws Exception {
        injectorField = Main.class.getDeclaredField("injector");
        injectorField.setAccessible(true);
        previousInjector = (Injector) injectorField.get(null);

        identityResolver = mock(TraklIdentityResolver.class);
        authorizationService = mock(TraklReportDeviceAuthorizationService.class);
        routeReportProvider = mock(RouteReportProvider.class);
        customerContext = new TraklCustomerContext(
                1, 2, (int) CUSTOMER_USER_ID, TraklCustomerType.RETAIL, TraklRole.RETAIL_OWNER);

        when(identityResolver.resolve(CUSTOMER_USER_ID, false)).thenReturn(
                new TraklIdentityResolver.Identity(
                        TraklIdentityResolver.Classification.CUSTOMER, customerContext, null));
        when(identityResolver.resolve(NON_CUSTOMER_USER_ID, false)).thenReturn(
                new TraklIdentityResolver.Identity(
                        TraklIdentityResolver.Classification.PLATFORM_STAFF, null, null));
        when(authorizationService.findAuthorizedDeviceIds(
                eq(customerContext), eq(CUSTOMER_USER_ID), anyCollection(), anyCollection()))
                .thenReturn(Set.of(11L, 33L));
        when(routeReportProvider.getObjects(
                anyLong(), anyCollection(), anyCollection(), any(), any())).thenReturn(Stream.empty());

        Injector injector = Guice.createInjector(new AbstractModule() {
            @Override
            protected void configure() {
                bind(TraklIdentityResolver.class).toInstance(identityResolver);
                bind(TraklReportDeviceAuthorizationService.class).toInstance(authorizationService);
                bind(RouteReportProvider.class).toInstance(routeReportProvider);
                bind(Config.class).toInstance(mock(Config.class));
                bind(CombinedReportProvider.class).toInstance(mock(CombinedReportProvider.class));
                bind(EventsReportProvider.class).toInstance(mock(EventsReportProvider.class));
                bind(GeofenceReportProvider.class).toInstance(mock(GeofenceReportProvider.class));
                bind(StopsReportProvider.class).toInstance(mock(StopsReportProvider.class));
                bind(SummaryReportProvider.class).toInstance(mock(SummaryReportProvider.class));
                bind(TripsReportProvider.class).toInstance(mock(TripsReportProvider.class));
                bind(DevicesReportProvider.class).toInstance(mock(DevicesReportProvider.class));
                bind(ReportMailer.class).toInstance(mock(ReportMailer.class));
                bind(LogAction.class).toInstance(mock(LogAction.class));
                bind(CacheManager.class).toInstance(mock(CacheManager.class));
                bind(BroadcastService.class).toInstance(mock(BroadcastService.class));
                bind(Storage.class).toInstance(mock(Storage.class));
                bind(PermissionsService.class).toInstance(mock(PermissionsService.class));
            }
        });
        injectorField.set(null, injector);

        ResourceConfig resourceConfig = new ResourceConfig();
        resourceConfig.register(ReportResource.class);
        resourceConfig.register(TraklCustomerAccessFilter.class);
        resourceConfig.register(TestPrincipalFilter.class);

        server = new Server(0);
        ServletContextHandler context = new ServletContextHandler();
        context.setContextPath("/");
        context.addServlet(new ServletHolder(new ServletContainer(resourceConfig)), "/*");
        server.setHandler(context);
        server.start();
        port = ((ServerConnector) server.getConnectors()[0]).getLocalPort();
    }

    @AfterAll
    public static void stopJerseyRuntime() throws Exception {
        if (server != null) {
            server.stop();
        }
        if (injectorField != null) {
            injectorField.set(null, previousInjector);
        }
    }

    @BeforeEach
    public void clearRepositoryInvocations() {
        clearInvocations(authorizationService, routeReportProvider);
    }

    @Test
    public void customerReportUsesOnlyAuthorizedDeviceIntersection() throws Exception {
        HttpResponse<String> response = get(CUSTOMER_USER_ID);

        assertEquals(200, response.statusCode());
        var deviceIds = org.mockito.ArgumentCaptor.forClass(java.util.Collection.class);
        verify(authorizationService).findAuthorizedDeviceIds(
                eq(customerContext), eq(CUSTOMER_USER_ID), anyCollection(), anyCollection());
        verify(routeReportProvider).getObjects(
                eq(CUSTOMER_USER_ID), org.mockito.ArgumentMatchers.argThat(ids ->
                        Set.copyOf(ids).equals(Set.of(11L, 33L))),
                eq(List.of()), any(), any());
        assertTrue(response.body().isEmpty() || response.body().equals("[]"));
    }

    @Test
    public void platformIdentityCannotUseCustomerReports() throws Exception {
        HttpResponse<String> response = get(NON_CUSTOMER_USER_ID);

        assertEquals(403, response.statusCode());
        verify(authorizationService, never()).findAuthorizedDeviceIds(
                any(), anyLong(), anyCollection(), anyCollection());
        verify(routeReportProvider, never()).getObjects(
                anyLong(), anyCollection(), anyCollection(), any(), any());
    }

    private static HttpResponse<String> get(long userId) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port
                        + "/reports/route?deviceId=11&deviceId=22&deviceId=33"))
                .header("X-Test-User", Long.toString(userId))
                .GET()
                .build();
        return HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Provider
    @Priority(Priorities.AUTHENTICATION)
    public static class TestPrincipalFilter implements ContainerRequestFilter {

        @Override
        public void filter(ContainerRequestContext request) {
            long userId = Long.parseLong(request.getHeaderString("X-Test-User"));
            request.setSecurityContext(new SecurityContext() {
                @Override
                public Principal getUserPrincipal() {
                    return new UserPrincipal(userId, new Date(), 1L, false);
                }

                @Override
                public boolean isUserInRole(String role) {
                    return false;
                }

                @Override
                public boolean isSecure() {
                    return false;
                }

                @Override
                public String getAuthenticationScheme() {
                    return SecurityContext.BASIC_AUTH;
                }
            });
        }
    }
}
