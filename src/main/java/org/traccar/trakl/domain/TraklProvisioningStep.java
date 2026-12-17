package org.traccar.trakl.domain;

public record TraklProvisioningStep(
        long id,
        long operationId,
        String stepKey,
        TraklProvisioningStepState state,
        int attemptCount,
        String targetType,
        String targetId,
        String errorCode,
        String errorMessage) {
}
