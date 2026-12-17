package org.traccar.trakl.domain;

import java.time.Instant;

public record TraklCreatedInvitation(
        long invitationId,
        String email,
        String token,
        Instant expiresAt) {
}
