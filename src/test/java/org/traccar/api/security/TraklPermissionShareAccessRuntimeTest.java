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
import org.mockito.ArgumentMatchers;
import org.traccar.Main;
import org.traccar.api.StreamWriter;
import org.traccar.api.resource.PermissionsResource;
import org.traccar.api.resource.ShareResource;
import org.traccar.broadcast.BroadcastService;
import org.traccar.config.Config;
import org.traccar.helper.LogAction;
import org.traccar.helper.ObjectMapperContextResolver;
import org.traccar.model.Device;
import org.traccar.model.Server;
import org.traccar.model.User;
import org.traccar.session.cache.CacheManager;
import org.traccar.api.signature.TokenManager;
import org.traccar.storage.Storage;
import org.traccar.trakl.domain.CustomerResourceAssignmentRepository;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class TraklPermissionShareAccessRuntimeTest {

    private static final long CUSTOMER_USER_ID = 100;

    private static Server server;
    private static int port;
    private static Field injectorField;
    private static Injector previousInjector;
    private static Storage storage;
    private static PermissionsService permissionsService;
    private static CustomerResourceAssignmentRepository ownershipRepository;
    private static CacheManager cacheManager;
    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

    @BeforeAll
    public static void startJerseyRuntime() throws Exception {
        injectorField = Main.class.getDeclaredField("injector");
        injectorField.setAccessible(true);
        previousInjector = (Injector) injectorField.get(null);

        storage = mock(Storage.class);
        permissionsService = mock(PermissionsService.class);
        ownershipRepository = mock(CustomerResourceAssignmentRepository.class);
        cacheManager = mock(CacheManager.class);
        BroadcastService broadcastService = mock(BroadcastService.class);
        LogAction logAction = mock(LogAction.class);
        TokenManager tokenManager = mock(TokenManager.class);
        Config config = mock(Config.class);

        User owner = new User();
        owner.setId(CUSTOMER_USER_ID);
        when(permissionsService.getUser(CUSTOMER_USER_ID)).thenReturn(owner);

        Server serverConfig = mock(Server.class);
        when(permissionsService.getServer()).thenReturn(serverConfig);
        when(serverConfig.getBoolean(any())).thenReturn(false);

        Injector injector = Guice.createInjector(new AbstractModule() {
            @Override
            protected void configure() {
                bind(Storage.class).toInstance(storage);
                bind(PermissionsService.class).toInstance(permissionsService);
                bind(CustomerResourceAssignmentRepository.class).toInstance(ownershipRepository);
                bind(BroadcastService.class).toInstance(broadcastService);
                bind(LogAction.class).toInstance(logAction);
                bind(CacheManager.class).toInstance(cacheManager);
                bind(TokenManager.class).toInstance(tokenManager);
                bind(Config.class).toInstance(config);
                bind(ObjectMapper.class).toInstance(new ObjectMapper());
            }
        });
        injectorField.set(null, injector);

        ResourceConfig resourceConfig = new ResourceConfig();
        resourceConfig.register(JacksonFeature.class);
        resourceConfig.register(ObjectMapperContextResolver.class);
        resourceConfig.register(StreamWriter.class);
        resourceConfig.register(PermissionsResource.class);
        resourceConfig.register(ShareResource.class);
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
    public void resetMocks() {
        clearInvocations(storage, permissionsService, ownershipRepository, cacheManager);
        when(ownershipRepository.containsTraklOwnedResources(any(), any())).thenReturn(true);
    }

    @Test
    public void permissionAdditionForTraklDeviceIsDeniedBeforeWrite() throws Exception {
        HttpResponse<String> response = post(
                "/permissions", "{\"deviceId\":11,\"userId\":200}");

        assertEquals(403, response.statusCode(), response.body());
        verify(storage, never()).addPermission(any());
    }

    @Test
    public void bulkPermissionAdditionContainingTraklDeviceIsDeniedBeforeAnyWrite() throws Exception {
        HttpResponse<String> response = post(
                "/permissions/bulk",
                "[{\"deviceId\":11,\"userId\":200},{\"deviceId\":22,\"userId\":200}]");

        assertEquals(403, response.statusCode(), response.body());
        verify(storage, never()).addPermission(any());
    }

    @Test
    public void permissionRemovalForTraklDeviceIsDenied() throws Exception {
        HttpResponse<String> response = delete(
                "/permissions", "{\"deviceId\":11,\"userId\":200}");

        assertEquals(403, response.statusCode(), response.body());
        verify(storage, never()).removePermission(any());
    }

    @Test
    public void unrelatedPermissionAdditionRetainsExistingTraccarBehavior() throws Exception {
        when(ownershipRepository.containsTraklOwnedResources(any(), any())).thenReturn(false);

        HttpResponse<String> response = post(
                "/permissions", "{\"deviceId\":22,\"userId\":200}");

        assertEquals(204, response.statusCode(), response.body());
        verify(storage).addPermission(any());
    }

    @Test
    public void shareLinkCreationAndRetrievalForTraklDeviceAreDenied() throws Exception {
        HttpResponse<String> create = postForm("/share/device", "deviceId=11");
        HttpResponse<String> retrieve = get("/share/device?deviceId=11");

        assertEquals(403, create.statusCode(), create.body());
        assertEquals(403, retrieve.statusCode(), retrieve.body());
        verify(storage, never()).addObject(eq(User.class), any());
        verify(storage, never()).addPermission(any());
    }

    @Test
    public void legacyShareRevocationRemainsAvailableForTraklDevice() throws Exception {
        Device device = new Device();
        device.setId(11);
        User share = new User();
        share.setId(300);
        share.setTemporary(true);
        when(storage.getObject(eq(Device.class), any())).thenReturn(device);
        when(storage.getObject(eq(User.class), any())).thenReturn(share);

        HttpResponse<String> response = delete("/share/device/11", null);

        assertEquals(204, response.statusCode(), response.body());
        verify(storage).removeObject(eq(User.class), any());
        verify(cacheManager).invalidateObject(eq(true), eq(User.class), eq(300L), any(), any());
        verify(ownershipRepository, never()).containsTraklOwnedResources(any(), any());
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
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> postForm(String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("X-Test-User", Long.toString(CUSTOMER_USER_ID))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> delete(String path, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("X-Test-User", Long.toString(CUSTOMER_USER_ID));
        if (body == null) {
            builder.DELETE();
        } else {
            builder.header("Content-Type", "application/json")
                    .method("DELETE", HttpRequest.BodyPublishers.ofString(body));
        }
        return HTTP_CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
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
