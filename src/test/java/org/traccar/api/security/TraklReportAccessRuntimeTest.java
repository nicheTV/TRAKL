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
import org.traccar.Main;
import org.traccar.ServerManager;
import org.traccar.api.StreamWriter;
import org.traccar.api.resource.CommandResource;
import org.traccar.api.resource.DeviceResource;
import org.traccar.api.resource.EventResource;
import org.traccar.api.resource.ReportResource;
import org.traccar.broadcast.BroadcastService;
import org.traccar.command.CommandDispatchPolicy;
import org.traccar.command.CommandSenderManager;
import org.traccar.config.Config;
import org.traccar.config.Keys;
import org.traccar.database.CommandsManager;
import org.traccar.database.DeviceUpdateManager;
import org.traccar.database.MediaManager;
import org.traccar.helper.LogAction;
import org.traccar.helper.ObjectMapperContextResolver;
import org.traccar.model.Device;
import org.traccar.model.Event;
import org.traccar.reports.CombinedReportProvider;
import org.traccar.reports.CsvExportProvider;
import org.traccar.reports.DevicesReportProvider;
import org.traccar.reports.EventsReportProvider;
import org.traccar.reports.GeofenceReportProvider;
import org.traccar.reports.GpxExportProvider;
import org.traccar.reports.KmlExportProvider;
import org.traccar.reports.RouteReportProvider;
import org.traccar.reports.StopsReportProvider;
import org.traccar.reports.SummaryReportProvider;
import org.traccar.reports.TripsReportProvider;
import org.traccar.reports.common.ReportMailer;
import org.traccar.session.ConnectionManager;
import org.traccar.session.cache.CacheManager;
import org.traccar.storage.Storage;
import org.traccar.trakl.domain.TraklCustomerContext;
import org.traccar.trakl.domain.TraklCustomerType;
import org.traccar.trakl.domain.TraklIdentityResolver;
import org.traccar.trakl.domain.TraklReportDeviceAuthorizationService;
import org.traccar.trakl.domain.TraklRole;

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
import static org.mockito.ArgumentMatchers.anyBoolean;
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
    private static Server positionServer;
    private static int positionPort;
    private static Server deviceServer;
    private static int devicePort;
    private static Server eventServer;
    private static int eventPort;
    private static Server commandServer;
    private static int commandPort;
    private static Field injectorField;
    private static Injector previousInjector;
    private static TraklIdentityResolver identityResolver;
    private static TraklReportDeviceAuthorizationService authorizationService;
    private static SummaryReportProvider summaryReportProvider;
    private static Storage storage;
    private static Config config;
    private static PermissionsService permissionsService;
    private static TraklCustomerContext customerContext;
    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

    @BeforeAll
    public static void startJerseyRuntime() throws Exception {
        injectorField = Main.class.getDeclaredField("injector");
        injectorField.setAccessible(true);
        previousInjector = (Injector) injectorField.get(null);

        identityResolver = mock(TraklIdentityResolver.class);
        authorizationService = mock(TraklReportDeviceAuthorizationService.class);
        summaryReportProvider = mock(SummaryReportProvider.class);
        storage = mock(Storage.class);
        permissionsService = mock(PermissionsService.class);
        config = mock(Config.class);
        when(config.getBoolean(Keys.REPORT_EXCEL_ENABLED)).thenReturn(true);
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
        when(authorizationService.findAuthorizedDeviceIds(
                eq(customerContext), eq(CUSTOMER_USER_ID), eq(List.of(22L)), anyCollection()))
                .thenReturn(Set.of());
        when(summaryReportProvider.getObjects(
                anyLong(), anyCollection(), anyCollection(), any(), any(), anyBoolean())).thenReturn(List.of());

        Injector injector = Guice.createInjector(new AbstractModule() {
            @Override
            protected void configure() {
                bind(TraklIdentityResolver.class).toInstance(identityResolver);
                bind(TraklReportDeviceAuthorizationService.class).toInstance(authorizationService);
                bind(SummaryReportProvider.class).toInstance(summaryReportProvider);
                bind(KmlExportProvider.class).toInstance(mock(KmlExportProvider.class));
                bind(CsvExportProvider.class).toInstance(mock(CsvExportProvider.class));
                bind(GpxExportProvider.class).toInstance(mock(GpxExportProvider.class));
                bind(Config.class).toInstance(config);
                bind(ObjectMapper.class).toInstance(new ObjectMapper());
                bind(CombinedReportProvider.class).toInstance(mock(CombinedReportProvider.class));
                bind(EventsReportProvider.class).toInstance(mock(EventsReportProvider.class));
                bind(GeofenceReportProvider.class).toInstance(mock(GeofenceReportProvider.class));
                bind(RouteReportProvider.class).toInstance(mock(RouteReportProvider.class));
                bind(StopsReportProvider.class).toInstance(mock(StopsReportProvider.class));
                bind(TripsReportProvider.class).toInstance(mock(TripsReportProvider.class));
                bind(DevicesReportProvider.class).toInstance(mock(DevicesReportProvider.class));
                bind(ReportMailer.class).toInstance(mock(ReportMailer.class));
                bind(LogAction.class).toInstance(mock(LogAction.class));
                bind(CacheManager.class).toInstance(mock(CacheManager.class));
                bind(ConnectionManager.class).toInstance(mock(ConnectionManager.class));
                bind(DeviceUpdateManager.class).toInstance(mock(DeviceUpdateManager.class));
                bind(MediaManager.class).toInstance(mock(MediaManager.class));
                bind(CommandsManager.class).toInstance(mock(CommandsManager.class));
                bind(CommandDispatchPolicy.class).toInstance(mock(CommandDispatchPolicy.class));
                bind(CommandSenderManager.class).toInstance(mock(CommandSenderManager.class));
                bind(ServerManager.class).toInstance(mock(ServerManager.class));
                bind(BroadcastService.class).toInstance(mock(BroadcastService.class));
                bind(Storage.class).toInstance(storage);
                bind(PermissionsService.class).toInstance(permissionsService);
            }
        });
        injectorField.set(null, injector);

        ResourceConfig resourceConfig = new ResourceConfig();
        resourceConfig.register(JacksonFeature.class);
        resourceConfig.register(ObjectMapperContextResolver.class);
        resourceConfig.register(StreamWriter.class);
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

        ResourceConfig positionResourceConfig = new ResourceConfig();
        positionResourceConfig.register(JacksonFeature.class);
        positionResourceConfig.register(ObjectMapperContextResolver.class);
        positionResourceConfig.register(StreamWriter.class);
        positionResourceConfig.register(org.traccar.api.resource.PositionResource.class);
        positionResourceConfig.register(TraklCustomerAccessFilter.class);
        positionResourceConfig.register(TestPrincipalFilter.class);

        positionServer = new Server(0);
        ServletContextHandler positionContext = new ServletContextHandler();
        positionContext.setContextPath("/");
        positionContext.addServlet(new ServletHolder(new ServletContainer(positionResourceConfig)), "/*");
        positionServer.setHandler(positionContext);
        positionServer.start();
        positionPort = ((ServerConnector) positionServer.getConnectors()[0]).getLocalPort();

        ResourceConfig deviceResourceConfig = new ResourceConfig();
        deviceResourceConfig.register(JacksonFeature.class);
        deviceResourceConfig.register(ObjectMapperContextResolver.class);
        deviceResourceConfig.register(StreamWriter.class);
        deviceResourceConfig.register(DeviceResource.class);
        deviceResourceConfig.register(TraklCustomerAccessFilter.class);
        deviceResourceConfig.register(TestPrincipalFilter.class);

        deviceServer = new Server(0);
        ServletContextHandler deviceContext = new ServletContextHandler();
        deviceContext.setContextPath("/");
        deviceContext.addServlet(new ServletHolder(new ServletContainer(deviceResourceConfig)), "/*");
        deviceServer.setHandler(deviceContext);
        deviceServer.start();
        devicePort = ((ServerConnector) deviceServer.getConnectors()[0]).getLocalPort();

        ResourceConfig eventResourceConfig = new ResourceConfig();
        eventResourceConfig.register(JacksonFeature.class);
        eventResourceConfig.register(ObjectMapperContextResolver.class);
        eventResourceConfig.register(StreamWriter.class);
        eventResourceConfig.register(EventResource.class);
        eventResourceConfig.register(TraklCustomerAccessFilter.class);
        eventResourceConfig.register(TestPrincipalFilter.class);

        eventServer = new Server(0);
        ServletContextHandler eventContext = new ServletContextHandler();
        eventContext.setContextPath("/");
        eventContext.addServlet(new ServletHolder(new ServletContainer(eventResourceConfig)), "/*");
        eventServer.setHandler(eventContext);
        eventServer.start();
        eventPort = ((ServerConnector) eventServer.getConnectors()[0]).getLocalPort();

        ResourceConfig commandResourceConfig = new ResourceConfig();
        commandResourceConfig.register(JacksonFeature.class);
        commandResourceConfig.register(ObjectMapperContextResolver.class);
        commandResourceConfig.register(StreamWriter.class);
        commandResourceConfig.register(CommandResource.class);
        commandResourceConfig.register(TraklCustomerAccessFilter.class);
        commandResourceConfig.register(TestPrincipalFilter.class);

        commandServer = new Server(0);
        ServletContextHandler commandContext = new ServletContextHandler();
        commandContext.setContextPath("/");
        commandContext.addServlet(new ServletHolder(new ServletContainer(commandResourceConfig)), "/*");
        commandServer.setHandler(commandContext);
        commandServer.start();
        commandPort = ((ServerConnector) commandServer.getConnectors()[0]).getLocalPort();
    }

    @AfterAll
    public static void stopJerseyRuntime() throws Exception {
        if (commandServer != null) {
            commandServer.stop();
        }
        if (eventServer != null) {
            eventServer.stop();
        }
        if (deviceServer != null) {
            deviceServer.stop();
        }
        if (positionServer != null) {
            positionServer.stop();
        }
        if (server != null) {
            server.stop();
        }
        if (injectorField != null) {
            injectorField.set(null, previousInjector);
        }
    }

    @BeforeEach
    public void clearRepositoryInvocations() {
        clearInvocations(authorizationService, summaryReportProvider, storage, permissionsService, identityResolver);
    }

    @Test
    public void customerReportUsesOnlyAuthorizedDeviceIntersection() throws Exception {
        HttpResponse<String> response = get(CUSTOMER_USER_ID);
        assertEquals(200, response.statusCode(), response.body());
        verify(authorizationService).findAuthorizedDeviceIds(
                eq(customerContext), eq(CUSTOMER_USER_ID), anyCollection(), anyCollection());
        verify(summaryReportProvider).getObjects(
                eq(CUSTOMER_USER_ID), org.mockito.ArgumentMatchers.argThat(ids ->
                        Set.copyOf(ids).equals(Set.of(11L, 33L))),
                eq(List.of()), any(), any(), eq(false));
        assertTrue(response.body().isEmpty() || response.body().equals("[]"));
    }

    @Test
    public void platformIdentityCannotUseCustomerReports() throws Exception {
        HttpResponse<String> response = get(NON_CUSTOMER_USER_ID);

        assertEquals(403, response.statusCode());
        verify(authorizationService, never()).findAuthorizedDeviceIds(
                any(), anyLong(), anyCollection(), anyCollection());
        verify(summaryReportProvider, never()).getObjects(
                anyLong(), anyCollection(), anyCollection(), any(), any(), anyBoolean());
    }

    @Test
    public void traccarPermittedButUnassignedPositionDeviceIsDenied() throws Exception {
        HttpResponse<String> response = get(positionPort, CUSTOMER_USER_ID, "/positions?deviceId=22");

        assertEquals(403, response.statusCode());
        verify(authorizationService).findAuthorizedDeviceIds(
                eq(customerContext), eq(CUSTOMER_USER_ID), eq(List.of(22L)), anyCollection());
    }

    @Test
    public void deviceCollectionReturnsOnlyTraklAssignedDevices() throws Exception {
        when(storage.getObjectsStream(eq(Device.class), any())).thenAnswer(invocation -> {
            Device assigned = new Device();
            assigned.setId(11);
            assigned.setName("Assigned");
            Device unassigned = new Device();
            unassigned.setId(22);
            unassigned.setName("Unassigned");
            return Stream.of(assigned, unassigned);
        });

        HttpResponse<String> response = get(devicePort, CUSTOMER_USER_ID, "/devices");

        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.body().contains("\"id\":11"));
        assertTrue(!response.body().contains("\"id\":22"));
        verify(authorizationService).findAuthorizedDeviceIds(
                eq(customerContext), eq(CUSTOMER_USER_ID), eq(List.of(11L, 22L)), anyCollection());
    }

    @Test
    public void traccarPermittedButUnassignedDeviceIsDenied() throws Exception {
        HttpResponse<String> response = get(devicePort, CUSTOMER_USER_ID, "/devices/22");

        assertEquals(403, response.statusCode());
        verify(authorizationService).findAuthorizedDeviceIds(
                eq(customerContext), eq(CUSTOMER_USER_ID), eq(List.of(22L)), anyCollection());
    }

    @Test
    public void traccarPermittedButUnassignedEventDeviceIsDenied() throws Exception {
        when(storage.getObject(eq(Event.class), any())).thenReturn(new Event("alarm", 22));

        HttpResponse<String> response = get(eventPort, CUSTOMER_USER_ID, "/events/77");

        assertEquals(403, response.statusCode());
        verify(authorizationService).findAuthorizedDeviceIds(
                eq(customerContext), eq(CUSTOMER_USER_ID), eq(List.of(22L)), anyCollection());
    }

    @Test
    public void traccarPermittedButUnassignedCommandMetadataDeviceIsDenied() throws Exception {
        HttpResponse<String> sendResponse = get(commandPort, CUSTOMER_USER_ID, "/commands/send?deviceId=22");
        assertEquals(403, sendResponse.statusCode(), sendResponse.body());
        verify(authorizationService).findAuthorizedDeviceIds(
                eq(customerContext), eq(CUSTOMER_USER_ID), eq(List.of(22L)), anyCollection());

        clearInvocations(authorizationService);
        HttpResponse<String> typesResponse = get(commandPort, CUSTOMER_USER_ID, "/commands/types?deviceId=22");
        assertEquals(403, typesResponse.statusCode(), typesResponse.body());
        verify(authorizationService).findAuthorizedDeviceIds(
                eq(customerContext), eq(CUSTOMER_USER_ID), eq(List.of(22L)), anyCollection());
    }

    @Test
    public void authorizedCommandMetadataDeviceRemainsReadable() throws Exception {
        HttpResponse<String> response = get(commandPort, CUSTOMER_USER_ID, "/commands/send?deviceId=11");
        assertEquals(200, response.statusCode(), response.body());
        verify(authorizationService).findAuthorizedDeviceIds(
                eq(customerContext), eq(CUSTOMER_USER_ID), eq(List.of(11L)), anyCollection());
    }


    @Test
    public void customerCannotCreateGenericDevice() throws Exception {
        HttpResponse<String> response = postJson(devicePort, CUSTOMER_USER_ID, "/devices",
                "{\"name\":\"New device\",\"uniqueId\":\"new-device\"}");

        assertEquals(403, response.statusCode(), response.body());
        verify(storage, never()).addObject(eq(Device.class), any());
    }

    @Test
    public void customerCannotUpdateOrDeleteGenericDevice() throws Exception {
        HttpResponse<String> update = putJson(devicePort, CUSTOMER_USER_ID, "/devices/11",
                "{\"id\":11,\"name\":\"Changed\"}");
        assertEquals(403, update.statusCode(), update.body());

        HttpResponse<String> delete = delete(devicePort, CUSTOMER_USER_ID, "/devices/11");
        assertEquals(403, delete.statusCode(), delete.body());

        verify(storage, never()).updateObject(eq(Device.class), any());
        verify(storage, never()).removeObject(eq(Device.class), any());
    }

    @Test
    public void customerCannotUpdateDeviceAccumulators() throws Exception {
        HttpResponse<String> response = putJson(devicePort, CUSTOMER_USER_ID, "/devices/11/accumulators",
                "{\"deviceId\":11,\"totalDistance\":1200}");

        assertEquals(403, response.statusCode(), response.body());
        verify(storage, never()).addObject(eq(org.traccar.model.Position.class), any());
    }

    @Test
    public void platformIdentityCannotUseDeviceRoutes() throws Exception {
        HttpResponse<String> response = get(devicePort, NON_CUSTOMER_USER_ID, "/devices");

        assertEquals(403, response.statusCode());
        verify(authorizationService, never()).findAuthorizedDeviceIds(
                any(), anyLong(), anyCollection(), anyCollection());
    }


    private static HttpResponse<String> postJson(int targetPort, long userId, String path, String body)
            throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + targetPort + path))
                .header("X-Test-User", Long.toString(userId))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> putJson(int targetPort, long userId, String path, String body)
            throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + targetPort + path))
                .header("X-Test-User", Long.toString(userId))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> delete(int targetPort, long userId, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + targetPort + path))
                .header("X-Test-User", Long.toString(userId))
                .header("Accept", "application/json")
                .DELETE()
                .build();
        return HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> get(long userId) throws Exception {
        return get(userId, "/reports/summary?deviceId=11&deviceId=22&deviceId=33");
    }

    private static HttpResponse<String> get(long userId, String path) throws Exception {
        return get(port, userId, path);
    }

    private static HttpResponse<String> get(int targetPort, long userId, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + targetPort + path))
                .header("X-Test-User", Long.toString(userId))
                .header("Accept", "application/json")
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
