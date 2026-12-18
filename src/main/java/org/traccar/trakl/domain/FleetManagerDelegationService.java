package org.traccar.trakl.domain;

import jakarta.inject.Inject;

public final class FleetManagerDelegationService {

    private final FleetManagerDelegationRepository repository;

    @Inject
    public FleetManagerDelegationService(FleetManagerDelegationRepository repository) {
        this.repository = repository;
    }

    public void setOperatorAdministration(
            TraklCustomerContext actor, long managerMembershipId, boolean enabled, String reason) {
        validateOwner(actor, managerMembershipId, reason);
        repository.setOperatorAdministration(actor, managerMembershipId, enabled, reason.trim());
    }

    public void setVehicleCommandAuthority(
            TraklCustomerContext actor, long managerMembershipId, boolean enabled, String reason) {
        validateOwner(actor, managerMembershipId, reason);
        repository.setVehicleCommandAuthority(actor, managerMembershipId, enabled, reason.trim());
    }

    private static void validateOwner(TraklCustomerContext actor, long managerMembershipId, String reason) {
        if (actor == null || actor.customerId() <= 0 || actor.membershipId() <= 0 || actor.traccarUserId() <= 0
                || actor.customerType() != TraklCustomerType.FLEET || actor.role() != TraklRole.FLEET_OWNER
                || managerMembershipId <= 0 || reason == null || reason.isBlank() || reason.length() > 1000) {
            throw new SecurityException("A valid fleet owner, manager and delegation reason are required");
        }
    }
}
