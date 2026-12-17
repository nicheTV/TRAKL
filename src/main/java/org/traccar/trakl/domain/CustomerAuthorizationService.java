package org.traccar.trakl.domain;

import jakarta.inject.Inject;

public final class CustomerAuthorizationService {

    private final CustomerAuthorizationRepository repository;

    @Inject
    public CustomerAuthorizationService(CustomerAuthorizationRepository repository) {
        this.repository = repository;
    }

    public void authorize(TraklCustomerContext context, long resourceId, TraklAction action) {
        if (context == null || action == null) {
            throw new SecurityException("A valid TRAKL customer context and action are required");
        }

        String resourceType = repository.findActiveResourceType(context.customerId(), resourceId);
        if (resourceType == null) {
            throw new SecurityException("Resource is not active within this TRAKL customer");
        }

        if (!repository.hasActiveEntitlement(context.customerId())) {
            throw new SecurityException("Customer does not have an active TRAKL entitlement");
        }

        boolean owner = context.role() == TraklRole.RETAIL_OWNER || context.role() == TraklRole.FLEET_OWNER;
        boolean viewOnlyRole = context.role() == TraklRole.FLEET_OPERATOR
                || context.role() == TraklRole.FAMILY_GUARDIAN;

        if (owner && !isOwnerRoleValidForCustomerType(context)) {
            throw new SecurityException("TRAKL owner role does not match customer type");
        }

        if (viewOnlyRole && !isGrantRequiredRoleValidForCustomerType(context)) {
            throw new SecurityException("TRAKL member role does not match customer type");
        }

        if (viewOnlyRole && !repository.hasActiveGrant(
                context.membershipId(), context.customerId(), resourceId)) {
            throw new SecurityException("Member does not have an active grant for this resource");
        }

        if (action == TraklAction.VIEW_TRACKING) {
            return;
        }

        if (action != TraklAction.ENGINE_STOP && action != TraklAction.ENGINE_RESUME) {
            throw new SecurityException("TRAKL action is not permitted");
        }

        if (!owner || !"DEVICE".equals(resourceType)) {
            throw new SecurityException("Only retail and fleet owners may command their own devices");
        }
    }

    private static boolean isOwnerRoleValidForCustomerType(TraklCustomerContext context) {
        return (context.customerType() == TraklCustomerType.RETAIL
                && context.role() == TraklRole.RETAIL_OWNER)
                || (context.customerType() == TraklCustomerType.FLEET
                && context.role() == TraklRole.FLEET_OWNER);
    }

    private static boolean isGrantRequiredRoleValidForCustomerType(TraklCustomerContext context) {
        return (context.customerType() == TraklCustomerType.FLEET
                && context.role() == TraklRole.FLEET_OPERATOR)
                || (context.customerType() == TraklCustomerType.FAMILY
                && context.role() == TraklRole.FAMILY_GUARDIAN);
    }
}
