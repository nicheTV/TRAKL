package org.traccar.trakl.domain;

import jakarta.inject.Inject;

public final class CustomerResourceAssignmentService {

    private final CustomerResourceAssignmentRepository repository;

    @Inject
    public CustomerResourceAssignmentService(CustomerResourceAssignmentRepository repository) {
        this.repository = repository;
    }

    long assignDevice(long customerId, int deviceId) {
        if (customerId <= 0 || deviceId <= 0) {
            throw new IllegalArgumentException("A valid TRAKL customer and Traccar device are required");
        }
        return repository.assignDevice(customerId, deviceId);
    }
}
