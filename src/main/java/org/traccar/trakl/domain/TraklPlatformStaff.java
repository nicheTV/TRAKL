package org.traccar.trakl.domain;

public record TraklPlatformStaff(
        long id,
        int traccarUserId,
        TraklPlatformStaffRole role) {
}
