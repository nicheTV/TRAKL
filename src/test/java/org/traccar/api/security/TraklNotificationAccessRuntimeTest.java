/*
 * Copyright 2026 Anton Tananaev (anton@traccar.org)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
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
import org.traccar.api.StreamWriter;
import org.traccar.api.resource.NotificationResource;
import org.traccar.broadcast.BroadcastService;
import org.traccar.helper.LogAction;
import org.traccar.helper.ObjectMapperContextResolver;
import org.traccar.model.Notification;
import org.traccar.notification.NotificatorManager;
import org.traccar.session.cache.CacheManager;
import org.traccar.storage.Storage;
import org.traccar.trakl.domain.TraklIdentityResolver;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class TraklNotificationAccessRuntimeTest {

    private static final long CUSTOMER_USER_ID = 100;

    private static Server server;
    private static int port;
    private static Field injectorField;
    private static Injector previousInjector;
    private static Storage storage;
    private static PermissionsService permissionsService;
    private static TraklIdentityResolver identityResolver;
    private static NotificatorManager notificatorManager;
    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

    @BeforeAll
    public static void startJerseyRuntime() throws Exception {
        injectorField = Main.class.getDeclaredField("injector");
        injectorField.setAccessible(true);
        previousInjector = (Injector) injectorField.get(null);

        storage = mock(Storage.class);
        permissionsService = mock(PermissionsService.class);
        identityResolver = mock(TraklIdentityResolver.class);
        notificatorManager = mock(NotificatorManager.class);

        when(identityResolver.resolve(CUSTOMER_USER_ID, false)).thenReturn(
                new TraklIdentityResolver.Identity(
                        TraklIdentityResolver.Classification.CUSTOMER, null, null));

        Injector injector = Guice.createInjector(new AbstractModule() {
            @Override
            protected void configure() {
                bind(Storage.class).toInstance(storage);
                bind(PermissionsService.class).toInstance(permissionsService);
                bind(TraklIdentityResolver.class).toInstance(identityResolver);
                bind(NotificatorManager.class).toInstance(notificatorManager);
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
        resourceConfig.register(NotificationResource.class);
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
    public void resetMocks() throws Exception {
        clearInvocations(storage, permissionsService, identityResolver, notificatorManager);
        when(identityResolver.resolve(CUSTOMER_USER_ID, false)).thenReturn(
                new TraklIdentityResolver.Identity(
                        TraklIdentityResolver.Classification.CUSTOMER, null, null));
    }

    @Test
    public void customerCannotListOrReadNotifications() throws Exception {
        HttpResponse<String> collection = get("/notifications");
        HttpResponse<String> single = get("/notifications/17");

        assertEquals(403, collection.statusCode(), collection.body());
        assertEquals(403, single.statusCode(), single.body());
        verify(storage, never()).getObjectsStream(eq(Notification.class), any());
        verify(storage, never()).getObject(eq(Notification.class), any());
    }

    @Test
    public void customerCannotCreateUpdateOrDeleteNotifications() throws Exception {
        HttpResponse<String> create = post("/notifications", "{}");
        HttpResponse<String> update = put("/notifications/17", "{\"id\":17}");
        HttpResponse<String> delete = delete("/notifications/17");

        assertEquals(403, create.statusCode(), create.body());
        assertEquals(403, update.statusCode(), update.body());
        assertEquals(403, delete.statusCode(), delete.body());
        verify(storage, never()).addObject(eq(Notification.class), any());
        verify(storage, never()).updateObject(any(), any());
        verify(storage, never()).removeObject(eq(Notification.class), any());
    }

    @Test
    public void customerCannotTriggerNotificationTestsOrSendMessages() throws Exception {
        HttpResponse<String> testAll = post("/notifications/test", "");
        HttpResponse<String> testOne = post("/notifications/test/email", "");
        HttpResponse<String> send = post("/notifications/send/email", "{}");

        assertEquals(403, testAll.statusCode(), testAll.body());
        assertEquals(403, testOne.statusCode(), testOne.body());
        assertEquals(403, send.statusCode(), send.body());
        verify(permissionsService, never()).checkWrite(CUSTOMER_USER_ID);
        verify(notificatorManager, never()).getNotificator(any());
    }

    @Test
    public void notificationTypeMetadataRemainsAvailable() throws Exception {
        HttpResponse<String> types = get("/notifications/types");
        HttpResponse<String> notificators = get("/notifications/notificators");

        assertEquals(200, types.statusCode(), types.body());
        assertEquals(200, notificators.statusCode(), notificators.body());
        verify(identityResolver, never()).resolve(CUSTOMER_USER_ID, false);
    }

    @Test
    public void identityResolutionFailureFailsClosedWithServiceUnavailable() throws Exception {
        when(identityResolver.resolve(CUSTOMER_USER_ID, false))
                .thenThrow(new IllegalStateException("identity store unavailable"));

        HttpResponse<String> response = get("/notifications");

        assertEquals(503, response.statusCode(), response.body());
        verify(storage, never()).getObjectsStream(eq(Notification.class), any());
    }

    private static HttpResponse<String> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("X-Test-User", Long.toString(CUSTOMER_USER_ID))
                .header("Accept", "application/json")
                .GET()
                .build();
        return HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("X-Test-User", Long.toString(CUSTOMER_USER_ID))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> put(String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("X-Test-User", Long.toString(CUSTOMER_USER_ID))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> delete(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("X-Test-User", Long.toString(CUSTOMER_USER_ID))
                .header("Accept", "application/json")
                .DELETE()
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
