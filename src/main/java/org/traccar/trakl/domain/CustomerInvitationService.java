package org.traccar.trakl.domain;

import jakarta.inject.Inject;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;

public final class CustomerInvitationService {

    private static final Duration MINIMUM_LIFETIME = Duration.ofHours(1);
    private static final Duration MAXIMUM_LIFETIME = Duration.ofDays(14);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final CustomerInvitationRepository repository;

    @Inject
    public CustomerInvitationService(CustomerInvitationRepository repository) {
        this.repository = repository;
    }

    public TraklCreatedInvitation createInvitation(long customerId, String email, TraklRole role,
            Set<Long> resourceIds, Integer invitedByUserId, Duration lifetime) {
        return createInvitation(customerId, email, role, resourceIds, invitedByUserId, false, false, lifetime);
    }

    public TraklCreatedInvitation createInvitation(long customerId, String email, TraklRole role,
            Set<Long> resourceIds, Integer invitedByUserId, boolean vehicleCommandEnabled, Duration lifetime) {
        return createInvitation(customerId, email, role, resourceIds, invitedByUserId,
                false, vehicleCommandEnabled, lifetime);
    }

    public TraklCreatedInvitation createInvitation(long customerId, String email, TraklRole role,
            Set<Long> resourceIds, Integer invitedByUserId,
            boolean operatorAdminEnabled, boolean vehicleCommandEnabled, Duration lifetime) {
        String normalizedEmail = normalizeEmail(email);
        if (role == null || lifetime == null
                || lifetime.compareTo(MINIMUM_LIFETIME) < 0
                || lifetime.compareTo(MAXIMUM_LIFETIME) > 0
                || invitedByUserId != null && invitedByUserId <= 0) {
            throw new IllegalArgumentException("Invalid TRAKL invitation role, actor or expiry");
        }

        byte[] randomToken = new byte[32];
        RANDOM.nextBytes(randomToken);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(randomToken);
        String tokenHash = sha256(token);
        Instant expiresAt = Instant.now().plus(lifetime);
        long invitationId = repository.createInvitation(
                customerId, normalizedEmail, role, tokenHash, invitedByUserId, expiresAt, resourceIds,
                operatorAdminEnabled, vehicleCommandEnabled);
        return new TraklCreatedInvitation(invitationId, normalizedEmail, token, expiresAt);
    }

    public long acceptInvitation(String token, int traccarUserId) {
        if (token == null || token.length() != 43 || traccarUserId <= 0) {
            throw new IllegalArgumentException("Invalid TRAKL invitation acceptance request");
        }
        return repository.acceptInvitation(sha256(token), traccarUserId);
    }

    static String normalizeEmail(String email) {
        if (email == null) {
            throw new IllegalArgumentException("Invitation email is required");
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (normalized.length() > 320 || !normalized.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalArgumentException("Invitation email is invalid");
        }
        return normalized;
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable", error);
        }
    }
}
