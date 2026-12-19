package org.traccar.trakl.domain;

import java.time.Instant;

public record TraklFleetOperatorSummary(
        long membershipId,
        String name,
        String email,
        Instant joinedAt) {
}
