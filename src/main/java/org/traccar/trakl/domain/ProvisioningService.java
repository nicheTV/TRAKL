package org.traccar.trakl.domain;

import jakarta.inject.Inject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;

public final class ProvisioningService {

    private static final Map<TraklProvisioningState, Set<TraklProvisioningState>> ALLOWED_TRANSITIONS = Map.of(
            TraklProvisioningState.PENDING,
            Set.of(TraklProvisioningState.RUNNING, TraklProvisioningState.CANCELLED),
            TraklProvisioningState.RUNNING,
            Set.of(TraklProvisioningState.RECONCILE_REQUIRED, TraklProvisioningState.COMPLETED,
                    TraklProvisioningState.FAILED),
            TraklProvisioningState.RECONCILE_REQUIRED,
            Set.of(TraklProvisioningState.RUNNING, TraklProvisioningState.FAILED,
                    TraklProvisioningState.CANCELLED),
            TraklProvisioningState.COMPLETED, Set.of(),
            TraklProvisioningState.FAILED, Set.of(),
            TraklProvisioningState.CANCELLED, Set.of());

    private final ProvisioningOperationRepository repository;

    @Inject
    public ProvisioningService(ProvisioningOperationRepository repository) {
        this.repository = repository;
    }

    public TraklProvisioningOperation begin(
            Long customerId,
            Integer actorUserId,
            String operationType,
            String idempotencyKey,
            String canonicalRequestPayload) {
        if (operationType == null || operationType.isBlank() || operationType.length() > 48
                || idempotencyKey == null || idempotencyKey.length() < 8 || idempotencyKey.length() > 128
                || canonicalRequestPayload == null || canonicalRequestPayload.length() > 8000) {
            throw new IllegalArgumentException("Invalid TRAKL provisioning request metadata");
        }

        String customerScope = customerId != null
                ? "customer:" + customerId
                : actorUserId != null ? "user:" + actorUserId : "system";
        String scopedIdempotencyKey = sha256(customerScope + ":" + idempotencyKey);
        String customerValue = String.valueOf(customerId);
        String actorValue = String.valueOf(actorUserId);
        String requestHashInput = operationType.length() + ":" + operationType
                + customerValue.length() + ":" + customerValue
                + actorValue.length() + ":" + actorValue
                + canonicalRequestPayload.length() + ":" + canonicalRequestPayload;
        return repository.begin(
                customerId, actorUserId, operationType, scopedIdempotencyKey,
                sha256(requestHashInput), canonicalRequestPayload);
    }

    public void transition(
            TraklProvisioningOperation operation,
            TraklProvisioningState target,
            String resultPayload) {
        if (operation == null || target == null
                || !ALLOWED_TRANSITIONS.get(operation.state()).contains(target)) {
            throw new IllegalStateException("Invalid TRAKL provisioning state transition");
        }
        if (resultPayload != null && resultPayload.length() > 8000) {
            throw new IllegalArgumentException("Provisioning result payload exceeds storage limit");
        }
        if (!repository.transition(operation.id(), operation.state(), target, resultPayload)) {
            throw new IllegalStateException("Provisioning operation state changed concurrently");
        }
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable", error);
        }
    }
}
