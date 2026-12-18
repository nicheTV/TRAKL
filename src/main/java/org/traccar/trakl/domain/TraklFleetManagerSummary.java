package org.traccar.trakl.domain;

public record TraklFleetManagerSummary(
        long membershipId,
        String name,
        String email,
        boolean operatorAdministrationEnabled,
        boolean vehicleCommandEnabled) {
}
