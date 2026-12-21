package org.traccar.api.resource;

import org.traccar.api.security.TraklPlatformAccess;
import org.traccar.api.security.TraklPlatformAccessFilter;
import org.traccar.trakl.domain.PlatformTrackingPosition;
import org.traccar.trakl.domain.PlatformTrackingRepository;
import org.traccar.trakl.domain.TraklPlatformCapability;
import org.traccar.trakl.domain.TraklPlatformStaff;

import jakarta.inject.Inject;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.ServiceUnavailableException;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

@Path("platform/customers/{customerId}/devices/{deviceId}/positions")
@Produces(MediaType.APPLICATION_JSON)
@TraklPlatformAccess(TraklPlatformCapability.CUSTOMER_TRACKING_READ)
public final class PlatformTrackingResource {

    private static final Duration MAX_RANGE = Duration.ofDays(7);
    private static final int DEFAULT_LIMIT = 200;
    private static final int MAX_LIMIT = 500;
    private static final int MAX_OFFSET = 5000;

    @Context
    private ContainerRequestContext requestContext;

    @Inject
    private PlatformTrackingRepository trackingRepository;

    @GET
    public Response getPositions(
            @PathParam("customerId") long customerId,
            @PathParam("deviceId") int deviceId,
            @QueryParam("from") Date from,
            @QueryParam("to") Date to,
            @QueryParam("limit") Integer requestedLimit,
            @QueryParam("offset") Integer requestedOffset,
            @HeaderParam("X-TRAKL-Access-Reason") String reason) {
        TraklPlatformStaff staff = requirePlatformStaff();
        if (customerId <= 0 || deviceId <= 0 || from == null || to == null
                || reason == null || reason.isBlank() || reason.length() > 500) {
            throw new IllegalArgumentException("Customer, device, bounded dates and access reason are required");
        }

        Instant fromInstant = from.toInstant();
        Instant toInstant = to.toInstant();
        if (!fromInstant.isBefore(toInstant) || Duration.between(fromInstant, toInstant).compareTo(MAX_RANGE) > 0) {
            throw new IllegalArgumentException("Tracking history range must be positive and no longer than 7 days");
        }

        int limit = requestedLimit == null ? DEFAULT_LIMIT : requestedLimit;
        int offset = requestedOffset == null ? 0 : requestedOffset;
        if (limit < 1 || limit > MAX_LIMIT || offset < 0 || offset > MAX_OFFSET) {
            throw new IllegalArgumentException("Tracking history pagination is outside the permitted bounds");
        }

        try {
            List<PlatformTrackingPosition> positions = trackingRepository.readDevicePositions(
                    staff, customerId, deviceId, fromInstant, toInstant, limit, offset, reason.trim());
            return Response.ok(new TrackingHistoryResponse(positions, limit, offset)).build();
        } catch (SecurityException error) {
            throw new ForbiddenException();
        } catch (IllegalStateException error) {
            throw new ServiceUnavailableException("Tracking oversight data is temporarily unavailable");
        }
    }

    private TraklPlatformStaff requirePlatformStaff() {
        Object value = requestContext.getProperty(TraklPlatformAccessFilter.PLATFORM_STAFF_PROPERTY);
        if (value instanceof TraklPlatformStaff staff
                && staff.role().name().equals("PLATFORM_ADMIN")) {
            return staff;
        }
        throw new ForbiddenException();
    }

    public record TrackingHistoryResponse(
            List<PlatformTrackingPosition> positions, int limit, int offset) {
    }
}
