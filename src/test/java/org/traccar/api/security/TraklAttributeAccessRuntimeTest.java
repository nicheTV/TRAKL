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
import org.traccar.api.resource.AttributeResource;
import org.traccar.broadcast.BroadcastService;
import org.traccar.handler.ComputedAttributesProvider;
import org.traccar.helper.LogAction;
import org.traccar.helper.ObjectMapperContextResolver;
import org.traccar.model.Attribute;
import org.traccar.session.cache.CacheManager;
import org.traccar.storage.Storage;
import org.traccar.trakl.domain.TraklIdentityResolver;
import org.traccar.trakl.domain.TraklPlatformAuthorizationService;
import org.traccar.trakl.domain.TraklPlatformStaff;
import org.traccar.trakl.domain.TraklPlatformStaffRole;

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

public class TraklAttributeAccessRuntimeTest {

    private static final int CUSTOMER_USER_ID = 100;
    private static final int ADMIN_USER_ID = 200;
    private static final int OPERATIONS_USER_ID = 300;

    private static Server server;
    private static int port;
    private static Field injectorField;
    private static Injector previousInjector;
    private static TraklIdentityResolver identityResolver;
    private static Storage storage;
    private static PermissionsService permissionsService;
    private static ComputedAttributesProvider computedAttributesProvider;
    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

    @BeforeAll
    public static void startJerseyRuntime() throws Exception {
        injectorField = Main.class.getDeclaredField("injector");
        injectorField.setAccessible(true);
        previousInjector = (Injector) injectorField.get(null);

        identityResolver = mock(TraklIdentityResolver.class);
        storage = mock(Storage.class);
        permissionsService = mock(PermissionsService.class);
        computedAttributesProvider = mock(ComputedAttributesProvider.class);

        when(identityResolver.resolve(CUSTOMER_USER_ID, false)).thenReturn(
                new TraklIdentityResolver.Identity(TraklIdentityResolver.Classification.CUSTOMER, null, null));
        when(identityResolver.resolve(ADMIN_USER_ID, false)).thenReturn(identity(
                new TraklPlatformStaff(1, ADMIN_USER_ID, TraklPlatformStaffRole.PLATFORM_ADMIN)));
        when(identityResolver.resolve(OPERATIONS_USER_ID, false)).thenReturn(identity(
                new TraklPlatformStaff(2, OPERATIONS_USER_ID, TraklPlatformStaffRole.PLATFORM_OPERATIONS)));

        Injector injector = Guice.createInjector(new AbstractModule() {
            @Override
            protected void configure() {
                bind(TraklIdentityResolver.class).toInstance(identityResolver);
                bind(TraklPlatformAuthorizationService.class).toInstance(new TraklPlatformAuthorizationService());
                bind(Storage.class).toInstance(storage);
                bind(PermissionsService.class).toInstance(permissionsService);
                bind(CacheManager.class).toInstance(mock(CacheManager.class));
                bind(BroadcastService.class).toInstance(mock(BroadcastService.class));
                bind(LogAction.class).toInstance(mock(LogAction.class));
                bind(ComputedAttributesProvider.class).toInstance(computedAttributesProvider);
                bind(ObjectMapper.class).toInstance(new ObjectMapper());
            }
        });
        injectorField.set(null, injector);

        ResourceConfig resourceConfig = new ResourceConfig();
        resourceConfig.register(JacksonFeature.class);
        resourceConfig.register(ObjectMapperContextResolver.class);
        resourceConfig.register(StreamWriter.class);
        resourceConfig.register(AttributeResource.class);
        resourceConfig.register(TraklPlatformAccessDynamicFeature.class);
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
        reset(identityResolver, storage, permissionsService, computedAttributesProvider);
        when(identityResolver.resolve(CUSTOMER_USER_ID, false)).thenReturn(
                new TraklIdentityResolver.Identity(TraklIdentityResolver.Classification.CUSTOMER, null, null));
        when(identityResolver.resolve(ADMIN_USER_ID, false)).thenReturn(identity(
                new TraklPlatformStaff(1, ADMIN_USER_ID, TraklPlatformStaffRole.PLATFORM_ADMIN)));
        when(identityResolver.resolve(OPERATIONS_USER_ID, false)).thenReturn(identity(
                new TraklPlatformStaff(2, OPERATIONS_USER_ID, TraklPlatformStaffRole.PLATFORM_OPERATIONS)));
    }

    @Test
    public void customerCannotManageOrTestComputedAttributes() throws Exception {
        HttpResponse<String> createResponse = post(CUSTOMER_USER_ID, "/attributes/computed", "{}");
        System.err.println("Attribute create response status=" + createResponse.statusCode() + ", body=" + createResponse.body());
        assertEquals(403, createResponse.statusCode(), "status=" + createResponse.statusCode() + ", body=" + createResponse.body());
        assertEquals(403, put(CUSTOMER_USER_ID, "/attributes/computed/17", "{\"id\":17}").statusCode());
        assertEquals(403, delete(CUSTOMER_USER_ID, "/attributes/computed/17").statusCode());
        assertEquals(403, post(CUSTOMER_USER_ID, "/attributes/computed/test?deviceId=22", "{}").statusCode());

        verify(storage, never()).addObject(eq(Attribute.class), any());
        verify(storage, never()).updateObject(any(), any());
        verify(storage, never()).removeObject(eq(Attribute.class), any());
        verify(computedAttributesProvider, never()).compute(any(), any());
        verify(permissionsService, never()).checkAdmin(CUSTOMER_USER_ID);
    }

    @Test
    public void platformOperationsCannotManageComputedAttributes() throws Exception {
        HttpResponse<String> response = post(OPERATIONS_USER_ID, "/attributes/computed", "{}");

        assertEquals(403, response.statusCode(), response.body());
        verify(storage, never()).addObject(eq(Attribute.class), any());
    }

    @Test
    public void platformAdminCanReachComputedAttributeManagement() throws Exception {
        HttpResponse<String> response = post(ADMIN_USER_ID, "/attributes/computed", "{}");

        assertEquals(200, response.statusCode(), response.body());
        verify(storage).addObject(any(Attribute.class), any(org.traccar.storage.query.Request.class));
    }

    @Test
    public void identityResolutionFailureFailsClosed() throws Exception {
        when(identityResolver.resolve(CUSTOMER_USER_ID, false))
                .thenThrow(new IllegalStateException("identity store unavailable"));

        HttpResponse<String> response = post(CUSTOMER_USER_ID, "/attributes/computed", "{}");

        assertEquals(503, response.statusCode(), response.body());
        verify(storage, never()).addObject(eq(Attribute.class), any());
    }

    private static TraklIdentityResolver.Identity identity(TraklPlatformStaff staff) {
        return new TraklIdentityResolver.Identity(
                TraklIdentityResolver.Classification.PLATFORM_STAFF, null, staff);
    }

    private static HttpResponse<String> post(int userId, String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder().uri(URI.create("http://localhost:" + port + path))
                .header("X-Test-User", Long.toString(userId))
                .header("Content-Type", "application/json").header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        return HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> put(int userId, String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder().uri(URI.create("http://localhost:" + port + path))
                .header("X-Test-User", Long.toString(userId))
                .header("Content-Type", "application/json").header("Accept", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(body)).build();
        return HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> delete(int userId, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder().uri(URI.create("http://localhost:" + port + path))
                .header("X-Test-User", Long.toString(userId)).header("Accept", "application/json")
                .DELETE().build();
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
