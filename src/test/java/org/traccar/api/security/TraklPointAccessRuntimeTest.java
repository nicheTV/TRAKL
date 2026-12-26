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
import org.traccar.api.resource.PointResource;
import org.traccar.broadcast.BroadcastService;
import org.traccar.helper.LogAction;
import org.traccar.helper.ObjectMapperContextResolver;
import org.traccar.model.Point;
import org.traccar.reports.KmlExportProvider;
import org.traccar.session.cache.CacheManager;
import org.traccar.storage.Storage;
import org.traccar.storage.StorageException;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class TraklPointAccessRuntimeTest {

    private static final long CUSTOMER_USER_ID = 100;

    private static Server server;
    private static int port;
    private static Field injectorField;
    private static Injector previousInjector;
    private static Storage storage;
    private static TraklIdentityResolver identityResolver;
    private static KmlExportProvider kmlExportProvider;
    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

    @BeforeAll
    public static void startJerseyRuntime() throws Exception {
        injectorField = Main.class.getDeclaredField("injector");
        injectorField.setAccessible(true);
        previousInjector = (Injector) injectorField.get(null);

        storage = mock(Storage.class);
        identityResolver = mock(TraklIdentityResolver.class);
        kmlExportProvider = mock(KmlExportProvider.class);

        Injector injector = Guice.createInjector(new AbstractModule() {
            @Override
            protected void configure() {
                bind(Storage.class).toInstance(storage);
                bind(TraklIdentityResolver.class).toInstance(identityResolver);
                bind(KmlExportProvider.class).toInstance(kmlExportProvider);
                bind(PermissionsService.class).toInstance(mock(PermissionsService.class));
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
        resourceConfig.register(PointResource.class);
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
        reset(storage, identityResolver, kmlExportProvider);
        when(identityResolver.resolve(CUSTOMER_USER_ID, false)).thenReturn(
                new TraklIdentityResolver.Identity(
                        TraklIdentityResolver.Classification.CUSTOMER, null, null));
    }

    @Test
    public void customerCannotListReadOrExportPoints() throws Exception {
        HttpResponse<String> collection = get("/points");
        HttpResponse<String> single = get("/points/17");
        HttpResponse<String> kml = get("/points/kml", "application/vnd.google-earth.kml+xml");

        assertEquals(403, collection.statusCode(), collection.body());
        assertEquals(403, single.statusCode(), single.body());
        assertEquals(403, kml.statusCode(), kml.body());
        verify(storage, never()).getObjectsStream(eq(Point.class), any());
        verify(storage, never()).getObject(eq(Point.class), any());
        verify(kmlExportProvider, never()).generatePoints(any(), eq(CUSTOMER_USER_ID));
    }

    @Test
    public void customerCannotCreateUpdateOrDeletePoints() throws Exception {
        HttpResponse<String> create = post("/points", "{}");
        HttpResponse<String> update = put("/points/17", "{\"id\":17}");
        HttpResponse<String> delete = delete("/points/17");

        assertEquals(403, create.statusCode(), create.body());
        assertEquals(403, update.statusCode(), update.body());
        assertEquals(403, delete.statusCode(), delete.body());
        verify(storage, never()).addObject(eq(Point.class), any());
        verify(storage, never()).updateObject(any(), any());
        verify(storage, never()).removeObject(eq(Point.class), any());
    }

    @Test
    public void identityResolutionFailureFailsClosedWithServiceUnavailable() throws Exception {
        when(identityResolver.resolve(CUSTOMER_USER_ID, false))
                .thenThrow(new IllegalStateException("identity store unavailable"));

        HttpResponse<String> response = get("/points");

        assertEquals(503, response.statusCode(), response.body());
        verify(storage, never()).getObjectsStream(eq(Point.class), any());
    }

    private static HttpResponse<String> get(String path) throws Exception {
        return get(path, "application/json");
    }

    private static HttpResponse<String> get(String path, String accept) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("X-Test-User", Long.toString(CUSTOMER_USER_ID))
                .header("Accept", accept)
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
