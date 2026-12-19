package org.traccar.trakl.domain;

import jakarta.inject.Inject;

public final class CustomerAuthorizationService {

    private final CustomerAuthorizationRepository repository;

    @Inject
    public CustomerAuthorizationService(CustomerAuthorizationRepository repository) {
        this.repository = repository;
    }

    public void authorize(TraklCustomerContext context, long resourceId, TraklAction action) {
        if (context == null || action == null || resourceId <= 0) {
            throw new SecurityException("A valid TRAKL customer context, resource and action are required");
        }

        CustomerAuthorizationSnapshot snapshot = repository.findSnapshot(
                context.membershipId(), context.traccarUserId(), context.role(),
                context.customerId(), resourceId);
        if (snapshot == null) {
            throw new SecurityException("Resource is not active within this TRAKL customer");
        }
        if (!snapshot.activeMembership()) {
            throw new SecurityException("TRAKL membership is no longer active");
        }
        if (!snapshot.activeEntitlement()) {
            throw new SecurityException("Customer does not have an active TRAKL entitlement");
        }

        boolean owner = context.role() == TraklRole.RETAIL_OWNER
                || context.role() == TraklRole.FLEET_OWNER;
        boolean manager = context.role() == TraklRole.FLEET_MANAGER;
        boolean operator = context.role() == TraklRole.FLEET_OPERATOR;
        boolean guardian = context.role() == TraklRole.FAMILY_GUARDIAN;

        if (!owner && !manager && !operator && !guardian) {
            throw new SecurityException("TRAKL membership role is not authorized");
        }
        if (owner && !((context.customerType() == TraklCustomerType.RETAIL
                && context.role() == TraklRole.RETAIL_OWNER)
                || (context.customerType() == TraklCustomerType.FLEET
                && context.role() == TraklRole.FLEET_OWNER))) {
            throw new SecurityException("TRAKL owner role does not match customer type");
        }
        if ((manager || operator) && context.customerType() != TraklCustomerType.FLEET) {
            throw new SecurityException("Fleet membership role does not match customer type");
        }
        if (guardian && context.customerType() != TraklCustomerType.FAMILY) {
            throw new SecurityException("Family guardian role does not match customer type");
        }
        if (operator && !snapshot.activeOperatorService()) {
            throw new SecurityException(
                    "Fleet operator visibility requires an active operator-service entitlement covering the fleet");
        }
        if (guardian && !snapshot.activeGrant()) {
            throw new SecurityException("Family guardian does not have an active grant for this resource");
        }

        if (operator && !"DEVICE".equals(snapshot.resourceType())) {
            throw new SecurityException("Fleet operators may view only individual fleet vehicle devices");
        }
        if (action == TraklAction.VIEW_TRACKING) {
            return;
        }
        if (action != TraklAction.ENGINE_STOP && action != TraklAction.ENGINE_RESUME) {
            throw new SecurityException("TRAKL action is not permitted");
        }
        if (!"DEVICE".equals(snapshot.resourceType())) {
            throw new SecurityException("Vehicle commands may target only an individual device");
        }
        if (owner || (manager && snapshot.managerVehicleCommandEnabled())) {
            return;
        }
        throw new SecurityException("This TRAKL membership is not authorized to issue vehicle commands");
    }
}
