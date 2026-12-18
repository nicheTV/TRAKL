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
                context.membershipId(), context.customerId(), resourceId);
        if (snapshot == null) {
            throw new SecurityException("Resource is not active within this TRAKL customer");
        }

        if (!snapshot.activeEntitlement()) {
            throw new SecurityException("Customer does not have an active TRAKL entitlement");
        }

        boolean owner = context.role() == TraklRole.RETAIL_OWNER || context.role() == TraklRole.FLEET_OWNER;
        boolean fleetManager = context.role() == TraklRole.FLEET_MANAGER;
        boolean fleetOperator = context.role() == TraklRole.FLEET_OPERATOR;
        boolean familyGuardian = context.role() == TraklRole.FAMILY_GUARDIAN;

        if (!owner && !fleetManager && !fleetOperator && !familyGuardian) {
            throw new SecurityException("TRAKL membership role is not authorized");
        }

        if (owner && !isOwnerRoleValidForCustomerType(context)) {
            throw new SecurityException("TRAKL owner role does not match customer type");
        }

        if ((fleetManager || fleetOperator) && context.customerType() != TraklCustomerType.FLEET) {
            throw new SecurityException("Fleet membership role does not match customer type");
        }

        if (familyGuardian && context.customerType() != TraklCustomerType.FAMILY) {
            throw new SecurityException("Family guardian role does not match customer type");
        }

        if (fleetOperator && !snapshot.activeOperatorService()) {
            throw new SecurityException(
                    "Fleet operator visibility requires an active operator-service entitlement covering the fleet");
        }

        if (familyGuardian && !snapshot.activeGrant()) {
            throw new SecurityException("Family guardian does not have an active grant for this resource");
        }

        if (action == TraklAction.VIEW_TRACKING) {
            return;
        }

        if (fleetManager || fleetOperator || familyGuardian) {
            throw new SecurityException("This TRAKL membership is read-only");
        }

        if (action != TraklAction.ENGINE_STOP && action != TraklAction.ENGINE_RESUME) {
            throw new SecurityException("TRAKL action is not permitted");
        }

        if (!owner || !"DEVICE".equals(snapshot.resourceType())) {
            throw new SecurityException("Only retail and fleet owners may command their own devices");
        }
    }

    private static boolean isOwnerRoleValidForCustomerType(TraklCustomerContext context) {
        return (context.customerType() == TraklCustomerType.RETAIL
                && context.role() == TraklRole.RETAIL_OWNER)
                || (context.customerType() == TraklCustomerType.FLEET
                && context.role() == TraklRole.FLEET_OWNER);
    }
}
