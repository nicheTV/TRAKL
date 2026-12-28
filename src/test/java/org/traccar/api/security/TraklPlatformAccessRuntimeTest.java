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
import org.mockito.ArgumentMatchers;
import org.traccar.Main;
import org.traccar.api.DateParameterConverterProvider;
import org.traccar.api.resource.PlatformTrackingResource;
import org.traccar.api.resource.ServerResource;
import org.traccar.config.Config;
import org.traccar.database.OpenIdProvider;
import org.traccar.database.StatisticsManager;
import org.traccar.geocoder.Geocoder;
import org.traccar.helper.LogAction;
import org.traccar.mail.MailManager;
import org.traccar.session.cache.CacheManager;
import org.traccar.sms.SmsManager;
import org.traccar.storage.Storage;
import org.traccar.trakl.domain.PlatformTrackingRepository;
import org.traccar.trakl.domain.TraklIdentityResolver;
import org.traccar.trakl.domain.TraklPlatformAuthorizationService;
import org.traccar.trakl.domain.TraklPlatformStaff;
import org.traccar.trakl.domain.TraklPlatformStaffRole;
import org.traccar.web.McpToolRegistry;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    private static final int CUSTOMER_USER_ID = 300;
    private static final int LEGACY_ADMIN_USER_ID = 400;

    private static Server server;
    private static int port;
    private static Field injectorField;
    private static Injector previousInjector;
    private static TraklIdentityResolver identityResolver;
    private static PlatformTrackingRepository trackingRepository;
    private static TraklPlatformStaff platformAdmin;
    private static TraklPlatformStaff platformOperations;
    private static CacheManager cacheManager;
    private static Storage storage;
    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

    @BeforeAll
    public static void startJerseyRuntime() throws Exception {
        injectorField = Main.class.getDeclaredField("injector");
        injectorField.setAccessible(true);
        previousInjector = (Injector) injectorField.get(null);

        identityResolver = mock(TraklIdentityResolver.class);
        StatisticsManager statisticsManager = mock(StatisticsManager.class);
        trackingRepository = mock(PlatformTrackingRepository.class);
        platformAdmin = new TraklPlatformStaff(1, ADMIN_USER_ID, TraklPlatformStaffRole.PLATFORM_ADMIN);
        platformOperations = new TraklPlatformStaff(2, OPERATIONS_USER_ID,
                TraklPlatformStaffRole.PLATFORM_OPERATIONS);
        cacheManager = mock(CacheManager.class);
        storage = mock(Storage.class);

        when(identityResolver.resolve(ADMIN_USER_ID, false)).thenReturn(identity(platformAdmin));
        when(identityResolver.resolve(OPERATIONS_USER_ID, false)).thenReturn(identity(platformOperations));
        when(identityResolver.resolve(CUSTOMER_USER_ID, false)).thenReturn(new TraklIdentityResolver.Identity(
                TraklIdentityResolver.Classification.CUSTOMER, null, null));
        when(identityResolver.resolve(LEGACY_ADMIN_USER_ID, true)).thenReturn(new TraklIdentityResolver.Identity(
                TraklIdentityResolver.Classification.UNASSIGNED_ADMIN, null, null));
        when(cacheManager.toString()).thenReturn("cache diagnostics");
        when(trackingRepository.readDevicePositions(
                eq(platformAdmin), eq(1L), eq(22), any(Instant.class), any(Instant.class),
                eq(200), eq(0), eq("runtime authorization test"))).thenReturn(List.of());

        Injector injector = Guice.createInjector(new AbstractModule() {
            @Override
            protected void configure() {
                bind(TraklIdentityResolver.class).toInstance(identityResolver);
                bind(StatisticsManager.class).toInstance(statisticsManager);
                bind(TraklPlatformAuthorizationService.class).toInstance(new TraklPlatformAuthorizationService());
                bind(PlatformTrackingRepository.class).toInstance(trackingRepository);
                bind(Config.class).toInstance(mock(Config.class));
                bind(OpenIdProvider.class).toInstance(mock(OpenIdProvider.class));
                bind(Geocoder.class).toInstance(mock(Geocoder.class));
                bind(SmsManager.class).toInstance(mock(SmsManager.class));
                bind(CacheManager.class).toInstance(cacheManager);
                bind(MailManager.class).toInstance(mock(MailManager.class));
                bind(LogAction.class).toInstance(mock(LogAction.class));
                bind(Storage.class).toInstance(storage);
                bind(PermissionsService.class).toInstance(mock(PermissionsService.class));
            }
        });
        injectorField.set(null, injector);

        ResourceConfig resourceConfig = new ResourceConfig();
        resourceConfig.register(PlatformTrackingResource.class);
        resourceConfig.register(ServerResource.class);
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
        clearInvocations(trackingRepository, storage);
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
    public void customerCannotUpdateServerConfiguration() throws Exception {
        HttpResponse<String> response = request(CUSTOMER_USER_ID, "PUT", "/server", "{}");

        assertEquals(403, response.statusCode());
        verify(storage, never()).updateObject(any(), any());
    }

    @Test
    public void legacyTraccarAdministratorFlagDoesNotGrantServerConfigurationAccess() throws Exception {
        HttpResponse<String> response = request(LEGACY_ADMIN_USER_ID, true, "PUT", "/server", "{}");

        assertEquals(403, response.statusCode());
        verify(storage, never()).updateObject(any(), any());
    }

    @Test
    public void platformAdminCanUpdateServerConfiguration() throws Exception {
        HttpResponse<String> response = request(ADMIN_USER_ID, "PUT", "/server", "{}");

        assertEquals(200, response.statusCode());
        verify(storage).updateObject(any(), any());
    }

    @Test
    public void platformOperationsCannotManageServerFilesOrConfiguration() throws Exception {
        HttpResponse<String> list = request(OPERATIONS_USER_ID, "GET", "/server/file", null);
        HttpResponse<String> upload = request(OPERATIONS_USER_ID, "POST", "/server/file/test.txt", "test");
        HttpResponse<String> update = request(OPERATIONS_USER_ID, "PUT", "/server", "{}");

        assertEquals(403, list.statusCode());
        assertEquals(403, upload.statusCode());
        assertEquals(403, update.statusCode());
        verify(storage, never()).updateObject(any(), any());
    }

    @Test
    public void platformOperationsCanReadCacheDiagnosticsButCannotTriggerInfrastructureControl() throws Exception {
        HttpResponse<String> cache = request(OPERATIONS_USER_ID, "GET", "/server/cache", null);
        HttpResponse<String> garbageCollection = request(OPERATIONS_USER_ID, "GET", "/server/gc", null);
        HttpResponse<String> reboot = request(OPERATIONS_USER_ID, "POST", "/server/reboot", null);

        assertEquals(200, cache.statusCode());
        assertEquals("cache diagnostics", cache.body());
        assertEquals(403, garbageCollection.statusCode());
        assertEquals(403, reboot.statusCode());
    }

    @Test
    public void platformTrackingRouteIsNotExposedAsMcpTool() throws Exception {
        McpToolRegistry toolRegistry = new McpToolRegistry();

        assertFalse(toolRegistry.getTools().stream().anyMatch(
                tool -> tool.path().equals("/platform/customers/{customerId}/devices/{deviceId}/positions")));
    }

    private static HttpResponse<String> get(long userId) throws Exception {
        String query = "from=2026-12-20T00:00:00Z&to=2026-12-21T00:00:00Z";
        return request(userId, "GET", "/platform/customers/1/devices/22/positions?" + query, null);
    }

    private static HttpResponse<String> request(long userId, String method, String path, String body)
            throws Exception {
        return request(userId, false, method, path, body);
    }

    private static HttpResponse<String> request(
            long userId, boolean administrator, String method, String path, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("X-Test-User", Long.toString(userId))
                .header("X-Test-Admin", Boolean.toString(administrator));
        if (path.startsWith("/platform/customers/")) {
            builder.header("X-TRAKL-Access-Reason", "runtime authorization test");
        }
        if (body != null) {
            builder.header("Content-Type", "application/json");
        }
        builder.method(method, body == null
                ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return HTTP_CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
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
                    boolean administrator = Boolean.parseBoolean(request.getHeaderString("X-Test-Admin"));
                    return new UserPrincipal(userId, new Date(), 1L, administrator);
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
