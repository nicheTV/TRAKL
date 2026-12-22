package org.traccar.api.security;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.mockito.ArgumentMatchers;
import org.traccar.Main;
import org.traccar.api.DateParameterConverterProvider;
import org.traccar.api.resource.PlatformTrackingResource;
import org.traccar.database.StatisticsManager;
import org.traccar.trakl.domain.PlatformTrackingRepository;
import org.traccar.trakl.domain.TraklIdentityResolver;
import org.traccar.trakl.domain.TraklPlatformAuthorizationService;
import org.traccar.model.User;
import org.traccar.trakl.domain.TraklPlatformStaff;
import org.traccar.trakl.domain.TraklPlatformStaffRole;
import org.traccar.web.McpApiInvoker;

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
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class TraklPlatformAccessRuntimeTest {

    private static final int ADMIN_USER_ID = 100;
    private static final int OPERATIONS_USER_ID = 200;

    private static Server server;
    private static int port;
    private static Field injectorField;
    private static Injector previousInjector;
    private static TraklIdentityResolver identityResolver;
    private static LoginService loginService;
    private static McpApiInvoker mcpApiInvoker;
    private static PlatformTrackingRepository trackingRepository;
    private static TraklPlatformStaff platformAdmin;
    private static TraklPlatformStaff platformOperations;
    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

    @BeforeAll
    public static void startJerseyRuntime() throws Exception {
        injectorField = Main.class.getDeclaredField("injector");
        injectorField.setAccessible(true);
        previousInjector = (Injector) injectorField.get(null);

        identityResolver = mock(TraklIdentityResolver.class);
        loginService = mock(LoginService.class);
        StatisticsManager statisticsManager = mock(StatisticsManager.class);
        User operationsUser = new User();
        operationsUser.setId(OPERATIONS_USER_ID);
        operationsUser.setAdministrator(false);
        when(loginService.login("Bearer", "valid-token")).thenReturn(new LoginResult(operationsUser));
        mcpApiInvoker = new McpApiInvoker(new ObjectMapper());
        trackingRepository = mock(PlatformTrackingRepository.class);
        platformAdmin = new TraklPlatformStaff(1, ADMIN_USER_ID, TraklPlatformStaffRole.PLATFORM_ADMIN);
        platformOperations = new TraklPlatformStaff(2, OPERATIONS_USER_ID,
                TraklPlatformStaffRole.PLATFORM_OPERATIONS);

        when(identityResolver.resolve(ADMIN_USER_ID, false)).thenReturn(identity(platformAdmin));
        when(identityResolver.resolve(OPERATIONS_USER_ID, false)).thenReturn(identity(platformOperations));
        when(trackingRepository.readDevicePositions(
                eq(platformAdmin), eq(1L), eq(22), any(Instant.class), any(Instant.class),
                eq(200), eq(0), eq("runtime authorization test"))).thenReturn(List.of());

        Injector injector = Guice.createInjector(new AbstractModule() {
            @Override
            protected void configure() {
                bind(TraklIdentityResolver.class).toInstance(identityResolver);
                bind(LoginService.class).toInstance(loginService);
                bind(StatisticsManager.class).toInstance(statisticsManager);
                bind(TraklPlatformAuthorizationService.class).toInstance(new TraklPlatformAuthorizationService());
                bind(PlatformTrackingRepository.class).toInstance(trackingRepository);
            }
        });
        injectorField.set(null, injector);

        ResourceConfig resourceConfig = new ResourceConfig();
        resourceConfig.register(PlatformTrackingResource.class);
        resourceConfig.register(TraklPlatformAccessDynamicFeature.class);
        resourceConfig.register(TestPrincipalFilter.class);
        resourceConfig.register(DateParameterConverterProvider.class);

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
        clearInvocations(trackingRepository);
    }

    @Test
    public void platformOperationsCannotReadCustomerTracking() throws Exception {
        HttpResponse<String> response = get(OPERATIONS_USER_ID);

        assertEquals(403, response.statusCode());
        verify(trackingRepository, never()).readDevicePositions(
                ArgumentMatchers.any(), ArgumentMatchers.anyLong(), ArgumentMatchers.anyInt(),
                ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.anyInt(),
                ArgumentMatchers.anyInt(), ArgumentMatchers.anyString());
    }

    @Test
    public void platformAdminCanReachAuditedTrackingResource() throws Exception {
        HttpResponse<String> response = get(ADMIN_USER_ID);

        assertEquals(200, response.statusCode());
        verify(trackingRepository).readDevicePositions(
                eq(platformAdmin), eq(1L), eq(22), any(Instant.class), any(Instant.class),
                eq(200), eq(0), eq("runtime authorization test"));
    }

    @Test
    public void mcpInvokerInheritsPlatformRouteAuthorization() throws Exception {
        Map<String, Object> arguments = Map.of(
                "from", "2026-12-20T00:00:00Z",
                "to", "2026-12-21T00:00:00Z");

        RuntimeException error = assertThrows(RuntimeException.class, () -> mcpApiInvoker.invoke(
                "GET", "/platform/customers/1/devices/22/positions", arguments, "Bearer valid-token"));

        verify(loginService).login("Bearer", "valid-token");
        System.out.println("MCP authorization diagnostic: " + error.getMessage());
        assertTrue(error.getMessage().contains("status 403"),
                "Unexpected MCP authorization response: " + error.getMessage());
        verify(trackingRepository, never()).readDevicePositions(
                ArgumentMatchers.any(), ArgumentMatchers.anyLong(), ArgumentMatchers.anyInt(),
                ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.anyInt(),
                ArgumentMatchers.anyInt(), ArgumentMatchers.anyString());
    }

    private static HttpResponse<String> get(long userId) throws Exception {
        String query = "from=2026-12-20T00:00:00Z&to=2026-12-21T00:00:00Z";
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port
                        + "/platform/customers/1/devices/22/positions?" + query))
                .header("X-Test-User", Long.toString(userId))
                .header("X-TRAKL-Access-Reason", "runtime authorization test")
                .GET()
                .build();
        return HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static TraklIdentityResolver.Identity identity(TraklPlatformStaff staff) {
        return new TraklIdentityResolver.Identity(
                TraklIdentityResolver.Classification.PLATFORM_STAFF, null, staff);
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
