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
package org.traccar.api.resource;

import org.traccar.api.SimpleObjectResource;
import org.traccar.model.Point;
import org.traccar.model.User;
import org.traccar.reports.KmlExportProvider;
import org.traccar.storage.StorageException;
import org.traccar.storage.query.Columns;
import org.traccar.storage.query.Condition;
import org.traccar.storage.query.Order;
import org.traccar.storage.query.Request;
import org.traccar.trakl.domain.TraklIdentityResolver;
import org.traccar.trakl.domain.TraklIdentityResolver.Classification;

import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.ServiceUnavailableException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.StreamingOutput;
import java.util.LinkedList;
import java.util.List;
import java.util.stream.Stream;
import javax.xml.stream.XMLStreamException;

@Path("points")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PointResource extends SimpleObjectResource<Point> {

    @Inject
    private KmlExportProvider kmlExportProvider;

    @Inject
    private TraklIdentityResolver identityResolver;

    public PointResource() {
        super(Point.class, "name", List.of("name"));
    }

    private void checkCustomerAccessDenied() {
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
            throw new ForbiddenException("Point-library access is not available to TRAKL customers");
        }
    }

    @Override
    @GET
    public Stream<Point> get(
            @QueryParam("all") boolean all, @QueryParam("userId") long userId,
            @QueryParam("excludeAttributes") boolean excludeAttributes,
            @QueryParam("limit") int limit, @QueryParam("offset") int offset,
            @QueryParam("keyword") String keyword) throws StorageException {
        checkCustomerAccessDenied();
        var conditions = new LinkedList<Condition>();
        if (all) {
            if (permissionsService.notAdmin(getUserId())) {
                conditions.add(new Condition.Permission(User.class, getUserId(), Point.class));
            }
        } else {
            if (userId == 0) {
                userId = getUserId();
            } else {
                permissionsService.checkUser(getUserId(), userId);
            }
            conditions.add(new Condition.Permission(User.class, userId, Point.class));
        }
        if (keyword != null && !keyword.isEmpty()) {
            conditions.add(new Condition.Contains(List.of("name"), keyword));
        }
        Columns columns = excludeAttributes ? new Columns.Exclude("attributes") : new Columns.All();
        Order order = new Order("name", false, limit, offset);
        return storage.getObjectsStream(Point.class, new Request(columns, Condition.merge(conditions), order));
    }

    @Override
    @Path("{id}")
    @GET
    public Response getSingle(@PathParam("id") long id) throws StorageException {
        checkCustomerAccessDenied();
        return super.getSingle(id);
    }

    @Override
    @POST
    public Response add(Point entity) throws Exception {
        checkCustomerAccessDenied();
        return super.add(entity);
    }

    @Override
    @Path("{id}")
    @PUT
    public Response update(Point entity) throws Exception {
        checkCustomerAccessDenied();
        return super.update(entity);
    }

    @Override
    @Path("{id}")
    @DELETE
    public Response remove(@PathParam("id") long id) throws Exception {
        checkCustomerAccessDenied();
        return super.remove(id);
    }

    @Path("kml")
    @GET
    @Produces("application/vnd.google-earth.kml+xml")
    public Response getKml() {
        checkCustomerAccessDenied();
        long userId = getUserId();
        StreamingOutput stream = output -> {
            try {
                kmlExportProvider.generatePoints(output, userId);
            } catch (XMLStreamException | StorageException e) {
                throw new WebApplicationException(e);
            }
        };
        return Response.ok(stream).build();
    }

}
