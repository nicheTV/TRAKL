package org.traccar.trakl.domain;

import org.traccar.command.CommandDispatchPolicy;

import jakarta.inject.Inject;

public final class TraklCommandDispatchPolicy implements CommandDispatchPolicy {

    private final CustomerResourceAssignmentRepository resourceRepository;

    @Inject
    public TraklCommandDispatchPolicy(CustomerResourceAssignmentRepository resourceRepository) {
        this.resourceRepository = resourceRepository;
    }

    @Override
    public void checkDispatchAllowed(long deviceId) {
        if (deviceId <= 0) {
            throw new SecurityException("A valid device is required for command dispatch");
        }
        if (deviceId > Integer.MAX_VALUE) {
            throw new SecurityException("Device identifier is outside the supported range");
        }
        if (resourceRepository.isTraklDevice((int) deviceId)) {
            throw new SecurityException(
                    "Command dispatch to TRAKL-managed devices is disabled until TRAKL safety authorization is active");
        }
    }
}
