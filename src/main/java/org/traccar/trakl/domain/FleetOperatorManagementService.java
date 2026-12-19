package org.traccar.trakl.domain;

import jakarta.inject.Inject;
import java.util.List;

public final class FleetOperatorManagementService {

    private final FleetOperatorManagementRepository repository;

    @Inject
    public FleetOperatorManagementService(FleetOperatorManagementRepository repository) {
        this.repository = repository;
    }

    public List<TraklFleetOperatorSummary> findActiveOperators(TraklCustomerContext actor) {
        validateOperatorAdministratorContext(actor);
        return repository.findActiveOperators(actor);
    }

    public void revokeOperator(TraklCustomerContext actor, long operatorMembershipId, String reason) {
        validateOperatorAdministratorContext(actor);
        if (operatorMembershipId <= 0 || reason == null || reason.isBlank() || reason.length() > 1000) {
            throw new IllegalArgumentException("A valid operator membership and revocation reason are required");
        }
        repository.revokeOperator(actor, operatorMembershipId, reason.trim());
    }

    private static void validateOperatorAdministratorContext(TraklCustomerContext actor) {
        if (actor == null || actor.customerId() <= 0 || actor.membershipId() <= 0
                || actor.traccarUserId() <= 0 || actor.customerType() != TraklCustomerType.FLEET
                || actor.role() != TraklRole.FLEET_OWNER && actor.role() != TraklRole.FLEET_MANAGER) {
            throw new SecurityException("Fleet owner or manager context is required for operator administration");
        }
    }
}
