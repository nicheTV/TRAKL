/*
 * Copyright 2015 - 2026 Anton Tananaev (anton@traccar.org)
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
package org.traccar.api.resource;

import org.traccar.api.BaseObjectResource;
import org.traccar.api.security.TraklCustomerAccess;
import org.traccar.api.security.TraklCustomerAccessFilter;
import org.traccar.database.DeviceUpdateManager;
import org.traccar.database.MediaManager;
import org.traccar.helper.LogAction;
import org.traccar.helper.model.PositionUtil;
import org.traccar.model.Device;
import org.traccar.model.DeviceAccumulators;
import org.traccar.model.LinkedDevice;
import org.traccar.model.Position;
import org.traccar.model.User;
import org.traccar.session.ConnectionManager;
import org.traccar.session.cache.CacheManager;
import org.traccar.storage.StorageException;
import org.traccar.storage.query.Columns;
import org.traccar.storage.query.Condition;
import org.traccar.storage.query.Order;
import org.traccar.storage.query.Request;
import org.traccar.trakl.domain.TraklCustomerContext;
import org.traccar.trakl.domain.TraklIdentityResolver;
import org.traccar.trakl.domain.TraklIdentityResolver.Classification;
import org.traccar.trakl.domain.TraklReportDeviceAuthorizationService;

import jakarta.inject.Inject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.ServiceUnavailableException;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Date;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

@Path("devices")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class DeviceResource extends BaseObjectResource<Device> {

    private static final int DEFAULT_BUFFER_SIZE = 8192;
    private static final int IMAGE_SIZE_LIMIT = 500000;

    @Inject
    private CacheManager cacheManager;

    @Inject
    private ConnectionManager connectionManager;

    @Inject
    private DeviceUpdateManager deviceUpdateManager;

    @Inject
    private MediaManager mediaManager;

    @Inject
    private LogAction actionLogger;

    @Context
    private HttpServletRequest request;

    @Inject
    private TraklReportDeviceAuthorizationService reportDeviceAuthorizationService;

    @Inject
    private TraklIdentityResolver identityResolver;

    @Context
    private ContainerRequestContext requestContext;

    public DeviceResource() {
        super(Device.class);
    }

    private void checkCustomerMutationDenied() throws StorageException {
        var principal = getUserPrincipal();
        if (principal == null) {
            throw new ForbiddenException("An authenticated identity is required");
        }

        final TraklIdentityResolver.Identity identity;
        try {
            identity = identityResolver.resolve(principal.getUserId(), principal.isAdministrator());
        } catch (StorageException | RuntimeException error) {
            throw new ServiceUnavailableException(
                    Response.status(Response.Status.SERVICE_UNAVAILABLE)
                            .entity("TRAKL identity could not be verified").build(), error);
        }

        Classification classification = identity.classification();
        if (classification == Classification.CUSTOMER
                || classification == Classification.CUSTOMER_ADMIN_FLAGGED
                || classification == Classification.IDENTITY_CONFLICT) {
            throw new ForbiddenException("Generic device mutation is not available to TRAKL customers");
        }
    }

    @Override
    @POST
    public Response add(Device entity) throws Exception {
        checkCustomerMutationDenied();
        return super.add(entity);
    }

    @Override
    @Path("{id}")
    @PUT
    public Response update(Device entity) throws Exception {
        checkCustomerMutationDenied();
        return super.update(entity);
    }

    @Override
    @Path("{id}")
    @DELETE
    public Response remove(@PathParam("id") long id) throws Exception {
        checkCustomerMutationDenied();
        return super.remove(id);
    }

    private Set<Long> authorizedDeviceIds(List<Long> requestedDeviceIds) throws StorageException {
        TraklCustomerContext context = (TraklCustomerContext) requestContext.getProperty(
                TraklCustomerAccessFilter.CUSTOMER_CONTEXT_PROPERTY);
        if (context == null) {
            throw new ForbiddenException("An active TRAKL customer context is required for devices");
        }
        return reportDeviceAuthorizationService.findAuthorizedDeviceIds(
                context, getUserId(), requestedDeviceIds, List.of());
    }

    @Override
    @Path("{id}")
    @GET
    @TraklCustomerAccess
    public Response getSingle(@PathParam("id") long id) throws StorageException {
        permissionsService.checkPermission(Device.class, getUserId(), id);
        if (!authorizedDeviceIds(List.of(id)).contains(id)) {
            throw new ForbiddenException("Device is not assigned to the active TRAKL customer");
        }
        return super.getSingle(id);
    }

    @GET
    @TraklCustomerAccess
    public Stream<Device> get(
            @QueryParam("all") boolean all, @QueryParam("userId") long userId,
            @QueryParam("uniqueId") List<String> uniqueIds,
            @QueryParam("id") List<Long> deviceIds,
            @QueryParam("deviceId") long linkedFromDeviceId,
            @QueryParam("excludeAttributes") boolean excludeAttributes,
            @QueryParam("limit") int limit, @QueryParam("offset") int offset,
            @QueryParam("keyword") String keyword) throws StorageException {

        Columns columns = excludeAttributes ? new Columns.Exclude("attributes") : new Columns.All();

        List<Device> devices;
        if (!uniqueIds.isEmpty() || !deviceIds.isEmpty()) {
            devices = new LinkedList<>();
            for (String uniqueId : uniqueIds) {
                devices.addAll(storage.getObjects(Device.class, new Request(
                        columns,
                        new Condition.And(
                                new Condition.Equals("uniqueId", uniqueId),
                                new Condition.Permission(User.class, getUserId(), Device.class)))));
            }
            for (Long deviceId : deviceIds) {
                devices.addAll(storage.getObjects(Device.class, new Request(
                        columns,
                        new Condition.And(
                                new Condition.Equals("id", deviceId),
                                new Condition.Permission(User.class, getUserId(), Device.class)))));
            }
        } else {
            var conditions = new LinkedList<Condition>();
            if (all) {
                if (permissionsService.notAdmin(getUserId())) {
                    conditions.add(new Condition.Permission(User.class, getUserId(), baseClass));
                }
            } else if (userId == 0) {
                conditions.add(new Condition.Permission(User.class, getUserId(), baseClass));
            } else {
                permissionsService.checkUser(getUserId(), userId);
                conditions.add(new Condition.Permission(User.class, userId, baseClass).excludeGroups());
            }

            if (linkedFromDeviceId > 0) {
                permissionsService.checkLinkedDeviceAccess(getUserId());
                permissionsService.checkPermission(Device.class, getUserId(), linkedFromDeviceId);
                conditions.add(new Condition.Permission(
                        Device.class, linkedFromDeviceId, LinkedDevice.class).excludeGroups());
            }
            if (keyword != null && !keyword.isEmpty()) {
                conditions.add(new Condition.Contains(
                        List.of("name", "uniqueId", "phone", "model", "contact"), keyword));
            }

            try (var stream = storage.getObjectsStream(baseClass, new Request(
                    columns, Condition.merge(conditions), new Order("name", false, limit, offset)))) {
                devices = stream.toList();
            }
        }

        Set<Long> authorizedIds = authorizedDeviceIds(devices.stream().map(Device::getId).toList());
        return devices.stream().filter(device -> authorizedIds.contains(device.getId()));

    }

    @Path("{id}/accumulators")
    @PUT
    public Response updateAccumulators(DeviceAccumulators entity) throws Exception {
        checkCustomerMutationDenied();
        permissionsService.checkPermission(Device.class, getUserId(), entity.getDeviceId());
        permissionsService.checkEdit(getUserId(), Device.class, false, false);

        Position position = PositionUtil.getLatestPosition(storage, entity.getDeviceId());
        if (position != null) {
            if (entity.getTotalDistance() != null) {
                position.getAttributes().put(Position.KEY_TOTAL_DISTANCE, entity.getTotalDistance());
            }
            if (entity.getHours() != null) {
                position.getAttributes().put(Position.KEY_HOURS, entity.getHours());
            }
            position.setServerTime(new Date());
            position.setId(storage.addObject(position, new Request(new Columns.Exclude("id"))));

            deviceUpdateManager.update(position.getDeviceId(), Map.of("positionId", position.getId()));

            cacheManager.withDevice(position.getDeviceId(), () -> {
                cacheManager.updatePosition(position);
                connectionManager.updatePosition(true, position);
                return null;
            });
        } else {
            throw new IllegalArgumentException();
        }

        actionLogger.resetAccumulators(request, getUserId(), entity.getDeviceId());
        return Response.noContent().build();
    }

    private String imageExtension(String type) {
        return switch (type) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/gif" -> "gif";
            case "image/webp" -> "webp";
            default -> throw new IllegalArgumentException("Unsupported image type");
        };
    }

    @Path("{id}/{type:image|icon}")
    @POST
    @Consumes("image/*")
    public Response uploadImage(
            @PathParam("id") long deviceId, @PathParam("type") String imageType, File file,
            @HeaderParam(HttpHeaders.CONTENT_TYPE) String type) throws StorageException, IOException {

        checkCustomerMutationDenied();

        permissionsService.checkEdit(getUserId(), Device.class, false, false);

        Device device = storage.getObject(Device.class, new Request(
                new Columns.All(),
                new Condition.And(
                        new Condition.Equals("id", deviceId),
                        new Condition.Permission(User.class, getUserId(), Device.class))));
        if (device != null) {
            String name = imageType.equals("image") ? "device" : imageType;
            String extension = imageExtension(type);
            try (var input = new FileInputStream(file);
                    var output = mediaManager.createFileStream(device.getUniqueId(), name, extension)) {

                long transferred = 0;
                byte[] buffer = new byte[DEFAULT_BUFFER_SIZE];
                int read;
                while ((read = input.read(buffer, 0, buffer.length)) >= 0) {
                    output.write(buffer, 0, read);
                    transferred += read;
                    if (transferred > IMAGE_SIZE_LIMIT) {
                        throw new IllegalArgumentException("Image size limit exceeded");
                    }
                }
            }
            return Response.ok(name + "." + extension).build();
        }
        return Response.status(Response.Status.NOT_FOUND).build();
    }

}
