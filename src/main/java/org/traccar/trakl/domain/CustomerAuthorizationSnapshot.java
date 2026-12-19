package org.traccar.trakl.domain;

public record CustomerAuthorizationSnapshot(
        String resourceType,
        boolean activeMembership,
        boolean activeEntitlement,
        boolean activeGrant,
        boolean activeOperatorService,
        boolean managerVehicleCommandEnabled) {
}
