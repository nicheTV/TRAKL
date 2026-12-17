package org.traccar.trakl.domain;

public enum TraklProvisioningState {
    PENDING,
    RUNNING,
    RECONCILE_REQUIRED,
    COMPLETED,
    FAILED,
    CANCELLED
}
