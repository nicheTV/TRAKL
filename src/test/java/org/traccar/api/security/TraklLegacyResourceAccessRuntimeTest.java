package org.traccar.api.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.inject.AbstractModule;
import com.google.inject.Guice;
import com.google.inject.Injector;
import org.eclipse.jetty.ee10.servlet.ServletContextHandler;
import org.eclipse.jetty.ee10.servlet.ServletHolder;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.glassfish.jersey.jackson.JacksonFeature;
import org.glassfish.jersey.server.ResourceConfig;
import org.glassfish.jersey.servlet.ServletContainer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.traccar.Main;
import org.traccar.api.StreamWriter;
import org.traccar.api.resource.CalendarResource;
import org.traccar.api.resource.CommandResource;
import org.traccar.api.resource.DriverResource;
import org.traccar.api.resource.GeofenceResource;
import org.traccar.api.resource.GroupResource;
import org.traccar.api.resource.MaintenanceResource;
import org.traccar.api.resource.OrderResource;
import org.traccar.broadcast.BroadcastService;
import org.traccar.command.CommandDispatchPolicy;
import org.traccar.command.CommandSenderManager;
import org.traccar.database.CommandsManager;
import org.traccar.ServerManager;
import org.traccar.config.Config;
import org.traccar.helper.LogAction;
import org.traccar.helper.ObjectMapperContextResolver;
import org.traccar.session.cache.CacheManager;
import org.traccar.storage.Storage;
import org.traccar.storage.StorageException;
import org.traccar.trakl.domain.TraklIdentityResolver;
import org.traccar.trakl.domain.TraklReportDeviceAuthorizationService;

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
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class TraklLegacyResourceAccessRuntimeTest {

    private static final long CUSTOMER_USER_ID = 100;
    private static final long CUSTOMER_ADMIN_USER_ID = 101;
    private static final long PLATFORM_STAFF_USER_ID = 200;
    private static final long LEGACY_ADMIN_USER_ID = 300;
    private static final long LEGACY_USER_ID = 400;

    private static final List<String> COLLECTION_PATHS = List.of(
            "/orders?all=true", "/calendars?all=true", "/drivers?all=true", "/maintenance?all=true",
            "/geofences?all=true", "/groups?all=true");

    private static Server server;
    private static int port;
    private static Field injectorField;
    private static Injector previousInjector;
    private static TraklIdentityResolver identityResolver;
    private static Storage storage;
    private static CommandDispatchPolicy commandDispatchPolicy;
    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

    @BeforeAll
    public static void startJerseyRuntime() throws Exception {
        injectorField = Main.class.getDeclaredField("injector");
        injectorField.setAccessible(true);
        previousInjector = (Injector) injectorField.get(null);

        identityResolver = mock(TraklIdentityResolver.class);
        storage = mock(Storage.class);
        commandDispatchPolicy = mock(CommandDispatchPolicy.class);

        Injector injector = Guice.createInjector(new AbstractModule() {
            @Override
            protected void configure() {
                bind(TraklIdentityResolver.class).toInstance(identityResolver);
                bind(Storage.class).toInstance(storage);
                bind(CommandDispatchPolicy.class).toInstance(commandDispatchPolicy);
                bind(CommandsManager.class).toInstance(mock(CommandsManager.class));
                bind(ServerManager.class).toInstance(mock(ServerManager.class));
                bind(CommandSenderManager.class).toInstance(mock(CommandSenderManager.class));
                bind(TraklReportDeviceAuthorizationService.class)
                        .toInstance(mock(TraklReportDeviceAuthorizationService.class));
                bind(PermissionsService.class).toInstance(mock(PermissionsService.class));
                bind(Config.class).toInstance(mock(Config.class));
                bind(CacheManager.class).toInstance(mock(CacheManager.class));
                bind(BroadcastService.class).toInstance(mock(BroadcastService.class));
                bind(LogAction.class).toInstance(mock(LogAction.class));
                bind(ObjectMapper.class).toInstance(new ObjectMapper());
            }
        });
        injectorField.set(null, injector);

        ResourceConfig resourceConfig = new ResourceConfig();
        resourceConfig.register(JacksonFeature.class);
        resourceConfig.register(ObjectMapperContextResolver.class);
        resourceConfig.register(StreamWriter.class);
        resourceConfig.register(OrderResource.class);
        resourceConfig.register(CommandResource.class);
        resourceConfig.register(CalendarResource.class);
        resourceConfig.register(DriverResource.class);
        resourceConfig.register(GeofenceResource.class);
        resourceConfig.register(GroupResource.class);
        resourceConfig.register(MaintenanceResource.class);
        resourceConfig.register(TraklLegacyResourceAccessFilter.class);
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
    public void resetMocks() throws StorageException {
        reset(identityResolver, storage, commandDispatchPolicy);
        when(identityResolver.resolve(CUSTOMER_USER_ID, false)).thenReturn(identity(
                TraklIdentityResolver.Classification.CUSTOMER));
        when(identityResolver.resolve(CUSTOMER_ADMIN_USER_ID, true)).thenReturn(identity(
                TraklIdentityResolver.Classification.CUSTOMER_ADMIN_FLAGGED));
        when(identityResolver.resolve(PLATFORM_STAFF_USER_ID, false)).thenReturn(identity(
                TraklIdentityResolver.Classification.PLATFORM_STAFF));
        when(identityResolver.resolve(LEGACY_ADMIN_USER_ID, true)).thenReturn(identity(
                TraklIdentityResolver.Classification.UNASSIGNED_ADMIN));
    }

    @Test
    public void customerCannotReadAnyInheritedFleetCollectionEvenWithAllSelector() throws Exception {
        for (String path : COLLECTION_PATHS) {
            assertEquals(403, get(CUSTOMER_USER_ID, false, path).statusCode(), path);
        }
        verify(storage, never()).getObjectsStream(ArgumentMatchers.any(), ArgumentMatchers.any());
    }

    @Test
    public void adminFlaggedCustomerCannotUseTraccarAdminAllBypass() throws Exception {
        for (String path : COLLECTION_PATHS) {
            assertEquals(403, get(CUSTOMER_ADMIN_USER_ID, true, path).statusCode(), path);
        }
        verify(storage, never()).getObjectsStream(ArgumentMatchers.any(), ArgumentMatchers.any());
    }

    @Test
    public void platformStaffAndUnenrolledLegacyAdministratorDoNotInheritFleetResourceAccess()
            throws Exception {
        assertEquals(403, get(PLATFORM_STAFF_USER_ID, false, "/orders?all=true").statusCode());
        assertEquals(403, get(LEGACY_ADMIN_USER_ID, true, "/drivers?all=true").statusCode());
        verify(storage, never()).getObjectsStream(ArgumentMatchers.any(), ArgumentMatchers.any());
    }

    @Test
    public void ordinaryUnassignedUserRetainsExistingCollectionAccess() throws Exception {
        when(identityResolver.resolve(LEGACY_USER_ID, false)).thenReturn(identity(
                TraklIdentityResolver.Classification.UNASSIGNED_USER));
        when(storage.getObjectsStream(ArgumentMatchers.any(), ArgumentMatchers.any())).thenReturn(Stream.empty());

        HttpResponse<String> response = get(LEGACY_USER_ID, false, "/orders?all=true");

        assertEquals(200, response.statusCode(), response.body());
        verify(storage).getObjectsStream(ArgumentMatchers.any(), ArgumentMatchers.any());
    }

    @Test
    public void traklIdentitiesCannotDispatchCommandsThroughLegacyEndpoint() throws Exception {
        assertEquals(403, post(CUSTOMER_USER_ID, false, "/commands/send").statusCode());
        assertEquals(403, post(CUSTOMER_ADMIN_USER_ID, true, "/commands/send").statusCode());
        assertEquals(403, post(PLATFORM_STAFF_USER_ID, false, "/commands/send").statusCode());
        assertEquals(403, post(LEGACY_ADMIN_USER_ID, true, "/commands/send").statusCode());
        verify(commandDispatchPolicy, never()).checkDispatchAllowed(ArgumentMatchers.anyLong());
    }

    @Test
    public void identityResolutionFailureFailsClosed() throws Exception {
        when(identityResolver.resolve(CUSTOMER_USER_ID, false))
                .thenThrow(new IllegalStateException("identity store unavailable"));

        HttpResponse<String> response = get(CUSTOMER_USER_ID, false, "/orders?all=true");

        assertEquals(503, response.statusCode(), response.body());
        verify(storage, never()).getObjectsStream(ArgumentMatchers.any(), ArgumentMatchers.any());
    }

    private static TraklIdentityResolver.Identity identity(TraklIdentityResolver.Classification classification) {
        return new TraklIdentityResolver.Identity(classification, null, null);
    }

    private static HttpResponse<String> get(long userId, boolean administrator, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("X-Test-User", Long.toString(userId))
                .header("X-Test-Admin", Boolean.toString(administrator))
                .header("Accept", "application/json")
                .GET()
                .build();
        return HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(long userId, boolean administrator, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("X-Test-User", Long.toString(userId))
                .header("X-Test-Admin", Boolean.toString(administrator))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"deviceId\":987,\"type\":\"engineStop\"}"))
                .build();
        return HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Provider
    @Priority(Priorities.AUTHENTICATION)
    public static class TestPrincipalFilter implements ContainerRequestFilter {

        @Override
        public void filter(ContainerRequestContext request) {
            long userId = Long.parseLong(request.getHeaderString("X-Test-User"));
            boolean administrator = Boolean.parseBoolean(request.getHeaderString("X-Test-Admin"));
            request.setSecurityContext(new SecurityContext() {
                @Override
                public Principal getUserPrincipal() {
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
