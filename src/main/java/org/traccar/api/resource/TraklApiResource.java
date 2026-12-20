package org.traccar.api.resource;

import org.traccar.api.BaseResource;
import org.traccar.trakl.domain.CustomerContextRepository;
import org.traccar.trakl.domain.CustomerInvitationService;
import org.traccar.trakl.domain.FleetManagerDelegationRepository;
import org.traccar.trakl.domain.FleetManagerDelegationService;
import org.traccar.trakl.domain.FleetOperatorManagementService;
import org.traccar.trakl.domain.TraklCreatedInvitation;
import org.traccar.trakl.domain.TraklCustomerContext;
import org.traccar.trakl.domain.TraklCustomerType;
import org.traccar.trakl.domain.TraklFleetManagerSummary;
import org.traccar.trakl.domain.TraklFleetOperatorSummary;
import org.traccar.trakl.domain.TraklRole;
import org.traccar.api.security.TraklCustomerAccess;
import org.traccar.api.security.TraklCustomerAccessFilter;

import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import java.time.Duration;
import java.util.List;
import java.util.Set;

@Path("trakl")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class TraklApiResource extends BaseResource {

    private static final Duration MANAGER_INVITATION_LIFETIME = Duration.ofDays(7);

    @Context
    private ContainerRequestContext requestContext;

    @Inject
    private CustomerInvitationService invitationService;

    @Inject
    private FleetManagerDelegationRepository delegationRepository;

    @Inject
    private FleetManagerDelegationService delegationService;

    @Inject
    private FleetOperatorManagementService operatorManagementService;

    @TraklCustomerAccess
    @GET
    @Path("context")
    public Response getContext() {
        TraklCustomerContext context = requireContext();
        return Response.ok(new TraklContextResponse(context.customerType().name(), context.role().name())).build();
    }

    @TraklCustomerAccess
    @GET
    @Path("fleet/managers")
    public List<TraklFleetManagerSummary> getFleetManagers() {
        TraklCustomerContext context = requireFleetOwner();
        return delegationRepository.findActiveManagers(context.customerId());
    }

    @TraklCustomerAccess
    @POST
    @Path("fleet/managers/invitations")
    public Response createFleetManagerInvitation(CreateManagerInvitationRequest request) {
        TraklCustomerContext context = requireFleetOwner();
        if (request == null) {
            throw new IllegalArgumentException("Manager invitation details are required");
        }
        TraklCreatedInvitation invitation = invitationService.createInvitation(
                context.customerId(), request.email(), TraklRole.FLEET_MANAGER, Set.of(),
                context.traccarUserId(), request.operatorAdminEnabled(),
                request.vehicleCommandEnabled(), MANAGER_INVITATION_LIFETIME);
        return Response.status(Response.Status.CREATED).entity(invitation).build();
    }

    @TraklCustomerAccess
    @PUT
    @Path("fleet/managers/{membershipId}/operator-administration")
    public Response setManagerOperatorAdministration(
            @PathParam("membershipId") long membershipId, ManagerCapabilityRequest request) {
        TraklCustomerContext context = requireFleetOwner();
        if (request == null) {
            throw new IllegalArgumentException("Manager operator-administration details are required");
        }
        delegationService.setOperatorAdministration(context, membershipId, request.enabled(), request.reason());
        return Response.noContent().build();
    }

    @TraklCustomerAccess
    @PUT
    @Path("fleet/managers/{membershipId}/vehicle-command")
    public Response setManagerVehicleCommandAuthority(
            @PathParam("membershipId") long membershipId, ManagerCapabilityRequest request) {
        TraklCustomerContext context = requireFleetOwner();
        if (request == null) {
            throw new IllegalArgumentException("Manager command permission details are required");
        }
        delegationService.setVehicleCommandAuthority(
                context, membershipId, request.enabled(), request.reason());
        return Response.noContent().build();
    }

    @TraklCustomerAccess
    @GET
    @Path("fleet/operators")
    public List<TraklFleetOperatorSummary> getFleetOperators() {
        return operatorManagementService.findActiveOperators(requireFleetOperatorAdministrator());
    }

    @TraklCustomerAccess
    @POST
    @Path("fleet/operators/invitations")
    public Response createFleetOperatorInvitation(CreateFleetOperatorInvitationRequest request) {
        TraklCustomerContext context = requireFleetOperatorAdministrator();
        if (request == null) {
            throw new IllegalArgumentException("Fleet operator invitation details are required");
        }
        TraklCreatedInvitation invitation = invitationService.createInvitation(
                context.customerId(), request.email(), TraklRole.FLEET_OPERATOR,
                Set.of(), context.traccarUserId(), MANAGER_INVITATION_LIFETIME);
        return Response.status(Response.Status.CREATED).entity(invitation).build();
    }

    @TraklCustomerAccess
    @PUT
    @Path("fleet/operators/{membershipId}/revoke")
    public Response revokeFleetOperator(
            @PathParam("membershipId") long membershipId, OperatorRevocationRequest request) {
        TraklCustomerContext context = requireFleetOperatorAdministrator();
        if (request == null) {
            throw new IllegalArgumentException("Fleet operator revocation details are required");
        }
        operatorManagementService.revokeOperator(context, membershipId, request.reason());
        return Response.noContent().build();
    }

    @POST
    @Path("invitations/accept")
    public Response acceptInvitation(AcceptInvitationRequest request) {
        if (getUserId() <= 0 || request == null) {
            throw new SecurityException("An authenticated user and invitation token are required");
        }
        long membershipId = invitationService.acceptInvitation(request.token(), Math.toIntExact(getUserId()));
        return Response.ok(new InvitationAcceptanceResponse(membershipId)).build();
    }

    private TraklCustomerContext requireContext() {
        if (getUserId() <= 0) {
            throw new SecurityException("Authentication is required");
        }
        Object context = requestContext.getProperty(TraklCustomerAccessFilter.CUSTOMER_CONTEXT_PROPERTY);
        if (context instanceof TraklCustomerContext customerContext) {
            return customerContext;
        }
        throw new SecurityException("A verified TRAKL customer context is required");
    }

    private TraklCustomerContext requireFleetOperatorAdministrator() {
        TraklCustomerContext context = requireContext();
        if (context.customerType() != TraklCustomerType.FLEET
                || context.role() != TraklRole.FLEET_OWNER
                && context.role() != TraklRole.FLEET_MANAGER) {
            throw new SecurityException("Fleet owner or delegated manager context is required");
        }
        return context;
    }

    private TraklCustomerContext requireFleetOwner() {
        TraklCustomerContext context = requireContext();
        if (context.customerType() != TraklCustomerType.FLEET || context.role() != TraklRole.FLEET_OWNER) {
            throw new SecurityException("Only the fleet owner can manage fleet managers");
        }
        return context;
    }

    public record TraklContextResponse(String customerType, String role) {
    }

    public record CreateManagerInvitationRequest(
            String email, boolean operatorAdminEnabled, boolean vehicleCommandEnabled) {
    }

    public record CreateFleetOperatorInvitationRequest(String email) {
    }

    public record OperatorRevocationRequest(String reason) {
    }

    public record ManagerCapabilityRequest(boolean enabled, String reason) {
    }

    public record AcceptInvitationRequest(String token) {
    }

    public record InvitationAcceptanceResponse(long membershipId) {
    }
}
