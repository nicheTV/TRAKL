package org.traccar.trakl.domain;

import jakarta.inject.Inject;

public final class CustomerResourceAssignmentService {

    private final CustomerResourceAssignmentRepository repository;

    @Inject
    public CustomerResourceAssignmentService(CustomerResourceAssignmentRepository repository) {
        this.repository = repository;
    }

    public long assignDevice(TraklCustomerContext context, int deviceId) {
        if (context == null || deviceId <= 0) {
            throw new SecurityException("A valid TRAKL customer context and device are required");
        }
        if (context.role() != TraklRole.RETAIL_OWNER && context.role() != TraklRole.FLEET_OWNER) {
            throw new SecurityException("Only a TRAKL customer owner can initiate device assignment");
        }
        if ((context.customerType() == TraklCustomerType.RETAIL
                && context.role() != TraklRole.RETAIL_OWNER)
                || (context.customerType() == TraklCustomerType.FLEET
                && context.role() != TraklRole.FLEET_OWNER)
                || context.customerType() == TraklCustomerType.FAMILY) {
            throw new SecurityException("TRAKL owner role does not match customer type");
        }
        return repository.assignDevice(context.customerId(), deviceId);
    }
}
