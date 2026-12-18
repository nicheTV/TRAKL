package org.traccar.trakl.domain;

public record TraklFleetManagerSummary(
        long membershipId,
        int traccarUserId,
        String name,
        String email,
        boolean operatorAdministrationEnabled,
        boolean vehicleCommandEnabled) {
}
