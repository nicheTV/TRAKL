package org.traccar.trakl.domain;

public record TraklProvisioningOperation(
        long id,
        String idempotencyKey,
        String requestHash,
        TraklProvisioningState state) {
}
