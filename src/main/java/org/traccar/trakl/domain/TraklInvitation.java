package org.traccar.trakl.domain;

import java.time.Instant;

public record TraklInvitation(
        long id,
        long customerId,
        String email,
        TraklRole role,
        TraklInvitationStatus status,
        Instant expiresAt) {
}
