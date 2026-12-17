package org.traccar.trakl.domain;

import jakarta.inject.Inject;

public final class CustomerRootGroupProvisioningStepService {

    private static final String STEP_KEY = "customer-root-group";
    private static final String TARGET_TYPE = "GROUP";

    private final ProvisioningStepRepository stepRepository;
    private final CustomerRootGroupService rootGroupService;

    @Inject
    public CustomerRootGroupProvisioningStepService(
            ProvisioningStepRepository stepRepository, CustomerRootGroupService rootGroupService) {
        this.stepRepository = stepRepository;
        this.rootGroupService = rootGroupService;
    }

    public int provision(long operationId, long customerId, String displayName) throws Exception {
        if (operationId <= 0 || customerId <= 0 || displayName == null
                || displayName.isBlank() || displayName.length() > 128) {
            throw new IllegalArgumentException("Invalid TRAKL root-group provisioning request");
        }

        TraklProvisioningStep step = stepRepository.ensureStep(operationId, STEP_KEY);
        if (step.state() == TraklProvisioningStepState.COMPLETED) {
            return verifyCompletedStep(step, customerId, displayName);
        }

        boolean started;
        if (step.state() == TraklProvisioningStepState.PENDING) {
            started = stepRepository.start(step.id());
        } else if (step.state() == TraklProvisioningStepState.RECONCILE_REQUIRED) {
            started = stepRepository.startReconciliation(step.id());
        } else {
            throw new IllegalStateException("Root-group provisioning step is not safe to execute from state "
                    + step.state());
        }
        if (!started) {
            throw new IllegalStateException("Root-group provisioning step could not be claimed safely");
        }

        int groupId;
        try {
            groupId = rootGroupService.ensureRootGroup(customerId, displayName);
        } catch (Exception error) {
            try {
                if (!stepRepository.requireReconciliation(
                        step.id(), "ROOT_GROUP_RESULT_UNCERTAIN", "Root-group operation requires reconciliation")) {
                    error.addSuppressed(new IllegalStateException(
                            "Could not record root-group reconciliation state"));
                }
            } catch (RuntimeException ledgerError) {
                error.addSuppressed(ledgerError);
            }
            throw error;
        }

        if (!stepRepository.complete(step.id(), TARGET_TYPE, Integer.toString(groupId))) {
            IllegalStateException error = new IllegalStateException(
                    "Root group exists but its provisioning step could not be completed");
            try {
                if (!stepRepository.requireReconciliation(
                        step.id(), "ROOT_GROUP_LEDGER_CONFLICT", "Root group exists but ledger completion failed")) {
                    error.addSuppressed(new IllegalStateException(
                            "Could not record root-group reconciliation state"));
                }
            } catch (RuntimeException ledgerError) {
                error.addSuppressed(ledgerError);
            }
            throw error;
        }
        return groupId;
    }

    private int verifyCompletedStep(
            TraklProvisioningStep step, long customerId, String displayName) throws Exception {
        if (!TARGET_TYPE.equals(step.targetType()) || step.targetId() == null) {
            throw new SecurityException("Completed root-group step has an invalid recorded target");
        }
        int recordedGroupId;
        try {
            recordedGroupId = Integer.parseInt(step.targetId());
        } catch (NumberFormatException error) {
            throw new SecurityException("Completed root-group step has an invalid recorded group ID", error);
        }
        int verifiedGroupId = rootGroupService.ensureRootGroup(customerId, displayName);
        if (verifiedGroupId != recordedGroupId) {
            throw new SecurityException("Recorded root-group ID does not match the verified Traccar group");
        }
        return verifiedGroupId;
    }
}
