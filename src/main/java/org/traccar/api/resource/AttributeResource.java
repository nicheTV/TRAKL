/*
 * Copyright 2017 - 2026 Anton Tananaev (anton@traccar.org)
 * Copyright 2017 - 2018 Andrey Kunitsyn (andrey@traccar.org)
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

import org.traccar.api.ExtendedObjectResource;
import org.traccar.api.security.TraklPlatformAccess;
import org.traccar.handler.ComputedAttributesProvider;
import org.traccar.helper.model.PositionUtil;
import org.traccar.model.Attribute;
import org.traccar.model.Device;
import org.traccar.model.Position;
import org.traccar.session.cache.CacheManager;
import org.traccar.storage.StorageException;
import org.traccar.trakl.domain.TraklPlatformCapability;

import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.List;
import java.util.stream.Stream;

@Path("attributes/computed")
@TraklPlatformAccess(TraklPlatformCapability.PLATFORM_CONFIGURATION_WRITE)
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AttributeResource extends ExtendedObjectResource<Attribute> {

    @Inject
    private CacheManager cacheManager;

    @Inject
    private ComputedAttributesProvider computedAttributesProvider;

    public AttributeResource() {
        super(Attribute.class, "description", List.of("description"));
    }

    @GET
    @TraklPlatformAccess(TraklPlatformCapability.PLATFORM_CONFIGURATION_WRITE)
    public Stream<Attribute> get(
            @QueryParam("all") boolean all, @QueryParam("userId") long userId,
            @QueryParam("groupId") long groupId, @QueryParam("deviceId") long deviceId,
            @QueryParam("excludeAttributes") boolean excludeAttributes,
            @QueryParam("limit") int limit, @QueryParam("offset") int offset,
            @QueryParam("keyword") String keyword) throws StorageException {
        return super.get(all, userId, groupId, deviceId, excludeAttributes, limit, offset, keyword);
    }

    @GET
    @Path("{id}")
    @TraklPlatformAccess(TraklPlatformCapability.PLATFORM_CONFIGURATION_WRITE)
    public Response getSingle(@PathParam("id") long id) throws StorageException {
        return super.getSingle(id);
    }

    @POST
    @TraklPlatformAccess(TraklPlatformCapability.PLATFORM_CONFIGURATION_WRITE)
    @Path("test")
    public Response test(@QueryParam("deviceId") long deviceId, Attribute entity) throws Exception {
        permissionsService.checkPermission(Device.class, getUserId(), deviceId);

        Position position = PositionUtil.getLatestPosition(storage, deviceId);

        return cacheManager.withDevice(position.getDeviceId(), () -> {
            Object result = computedAttributesProvider.compute(entity, position);
            if (result != null) {
                return switch (entity.getType()) {
                    case "number", "boolean" -> Response.ok(result).build();
                    default -> Response.ok(result.toString()).build();
                };
            } else {
                return Response.noContent().build();
            }
        });
    }

    @POST
    @TraklPlatformAccess(TraklPlatformCapability.PLATFORM_CONFIGURATION_WRITE)
    public Response add(Attribute entity) throws Exception {
        return super.add(entity);
    }

    @Path("{id}")
    @PUT
    @TraklPlatformAccess(TraklPlatformCapability.PLATFORM_CONFIGURATION_WRITE)
    public Response update(Attribute entity) throws Exception {
        permissionsService.checkAdmin(getUserId());
        return super.update(entity);
    }

    @Path("{id}")
    @DELETE
    @TraklPlatformAccess(TraklPlatformCapability.PLATFORM_CONFIGURATION_WRITE)
    public Response remove(@PathParam("id") long id) throws Exception {
        permissionsService.checkAdmin(getUserId());
        return super.remove(id);
    }

}
