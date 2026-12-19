package org.traccar.trakl.domain;

public record TraklFleetOperatorSummary(
        long membershipId,
        String name,
        String email,
        java.time.Instant joinedAt) {
}
