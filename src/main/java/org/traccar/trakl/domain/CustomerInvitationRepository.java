package org.traccar.trakl.domain;

import jakarta.inject.Inject;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import javax.sql.DataSource;

public final class CustomerInvitationRepository {

    private final DataSource dataSource;

    @Inject
    public CustomerInvitationRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public long createInvitation(
            long customerId,
            String email,
            TraklRole role,
            String tokenHash,
            Integer invitedByUserId,
            Instant expiresAt,
            Set<Long> resourceIds) {
        Set<Long> resources = resourceIds == null ? Set.of() : new HashSet<>(resourceIds);
        validateRequest(customerId, email, role, tokenHash, expiresAt, resources);

        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                String customerType = lockEligibleCustomer(connection, customerId);
                validateRole(customerType, role, resources);
                verifyActiveResources(connection, customerId, resources);

                try (var statement = connection.prepareStatement("""
                        UPDATE trakl_invitations
                        SET status = 'EXPIRED'
                        WHERE customer_id = ? AND email = ?
                          AND status = 'PENDING' AND expires_at <= CURRENT_TIMESTAMP
                        """)) {
                    statement.setLong(1, customerId);
                    statement.setString(2, email);
                    statement.executeUpdate();
                }

                long invitationId;
                try (var statement = connection.prepareStatement("""
                        INSERT INTO trakl_invitations (
                            customer_id, email, role, status, token_hash,
                            invited_by_user_id, expires_at
                        ) VALUES (?, ?, ?, 'PENDING', ?, ?, ?)
                        """, Statement.RETURN_GENERATED_KEYS)) {
                    statement.setLong(1, customerId);
                    statement.setString(2, email);
                    statement.setString(3, role.name());
                    statement.setString(4, tokenHash);
                    if (invitedByUserId == null) {
                        statement.setNull(5, Types.INTEGER);
                    } else {
                        statement.setInt(5, invitedByUserId);
                    }
                    statement.setTimestamp(6, Timestamp.from(expiresAt));
                    statement.executeUpdate();
                    try (var keys = statement.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException("Invitation insert returned no generated ID");
                        }
                        invitationId = keys.getLong(1);
                    }
                }

                if (!resources.isEmpty()) {
                    try (var statement = connection.prepareStatement("""
                            INSERT INTO trakl_invitation_resource_grants (
                                customer_id, invitation_id, resource_id
                            ) VALUES (?, ?, ?)
                            """)) {
                        for (long resourceId : resources) {
                            statement.setLong(1, customerId);
                            statement.setLong(2, invitationId);
                            statement.setLong(3, resourceId);
                            statement.addBatch();
                        }
                        statement.executeBatch();
                    }
                }

                connection.commit();
                return invitationId;
            } catch (SQLException | RuntimeException error) {
                connection.rollback();
                throw error;
            }
        } catch (SQLException error) {
            if ("23505".equals(error.getSQLState())) {
                throw new IllegalStateException(
                        "A pending invitation already exists for this customer and email", error);
            }
            throw new IllegalStateException("Failed to create TRAKL invitation", error);
        }
    }

    public long acceptInvitation(String tokenHash, int traccarUserId) {
        if (tokenHash == null || !tokenHash.matches("[0-9a-f]{64}") || traccarUserId <= 0) {
            throw new IllegalArgumentException("Invalid TRAKL invitation acceptance request");
        }
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                InvitationAcceptance invitation = lockPendingInvitation(connection, tokenHash);
                String customerType = lockEligibleCustomer(connection, invitation.customerId());
                validateRole(customerType, invitation.role(), loadInvitationResourceIds(connection, invitation.id()));
                verifyInvitedUser(connection, traccarUserId, invitation.email());

                long membershipId = insertMembership(connection, invitation, traccarUserId);
                copyInvitationGrants(connection, invitation, membershipId);
                markInvitationAccepted(connection, invitation.id(), traccarUserId);
                connection.commit();
                return membershipId;
            } catch (SQLException | RuntimeException error) {
                connection.rollback();
                throw error;
            }
        } catch (SQLException error) {
            if ("23505".equals(error.getSQLState())) {
                throw new SecurityException("Traccar account is already linked to a TRAKL customer", error);
            }
            throw new IllegalStateException("Failed to activate TRAKL invitation", error);
        }
    }

    private static InvitationAcceptance lockPendingInvitation(Connection connection, String tokenHash)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT id, customer_id, email, role, invited_by_user_id
                FROM trakl_invitations
                WHERE token_hash = ? AND status = 'PENDING'
                  AND expires_at > CURRENT_TIMESTAMP
                FOR UPDATE
                """)) {
            statement.setString(1, tokenHash);
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SecurityException("Invitation is invalid, expired or already used");
                }
                int inviterId = resultSet.getInt("invited_by_user_id");
                Integer invitedByUserId = resultSet.wasNull() ? null : inviterId;
                return new InvitationAcceptance(
                        resultSet.getLong("id"),
                        resultSet.getLong("customer_id"),
                        resultSet.getString("email"),
                        TraklRole.valueOf(resultSet.getString("role")),
                        invitedByUserId);
            }
        }
    }

    private static void verifyInvitedUser(Connection connection, int traccarUserId, String email)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT email, administrator, user_limit, disabled
                FROM tc_users
                WHERE id = ?
                FOR UPDATE
                """)) {
            statement.setInt(1, traccarUserId);
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next()
                        || !email.equals(resultSet.getString("email"))
                        || resultSet.getBoolean("administrator")
                        || resultSet.getInt("user_limit") != 0
                        || resultSet.getBoolean("disabled")) {
                    throw new SecurityException(
                            "Invitation email does not match an eligible non-manager TRAKL account");
                }
            }
        }
    }

    private static Set<Long> loadInvitationResourceIds(Connection connection, long invitationId)
            throws SQLException {
        Set<Long> resourceIds = new HashSet<>();
        try (var statement = connection.prepareStatement("""
                SELECT resource_id
                FROM trakl_invitation_resource_grants
                WHERE invitation_id = ?
                """)) {
            statement.setLong(1, invitationId);
            try (var resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    resourceIds.add(resultSet.getLong("resource_id"));
                }
            }
        }
        return resourceIds;
    }

    private static long insertMembership(
            Connection connection, InvitationAcceptance invitation, int traccarUserId) throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO trakl_memberships (customer_id, traccar_user_id, role, status)
                VALUES (?, ?, ?, 'ACTIVE')
                """, Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, invitation.customerId());
            statement.setInt(2, traccarUserId);
            statement.setString(3, invitation.role().name());
            statement.executeUpdate();
            try (var keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Membership insert returned no generated ID");
                }
                return keys.getLong(1);
            }
        }
    }

    private static void copyInvitationGrants(
            Connection connection, InvitationAcceptance invitation, long membershipId) throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO trakl_membership_resource_grants (
                    customer_id, membership_id, resource_id, granted_by_user_id
                )
                SELECT g.customer_id, ?, g.resource_id, ?
                FROM trakl_invitation_resource_grants g
                INNER JOIN trakl_customer_resources r
                    ON r.id = g.resource_id AND r.customer_id = g.customer_id
                WHERE g.invitation_id = ? AND r.status = 'ACTIVE' AND r.resource_type = 'DEVICE'
                """)) {
            statement.setLong(1, membershipId);
            if (invitation.invitedByUserId() == null) {
                statement.setNull(2, Types.INTEGER);
            } else {
                statement.setInt(2, invitation.invitedByUserId());
            }
            statement.setLong(3, invitation.id());
            int copied = statement.executeUpdate();
            Set<Long> expected = loadInvitationResourceIds(connection, invitation.id());
            if (copied != expected.size()) {
                throw new SecurityException("One or more invited resources are no longer active");
            }
        }
    }

    private static void markInvitationAccepted(Connection connection, long invitationId, int traccarUserId)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                UPDATE trakl_invitations
                SET status = 'ACCEPTED', accepted_at = CURRENT_TIMESTAMP, accepted_by_user_id = ?
                WHERE id = ? AND status = 'PENDING' AND expires_at > CURRENT_TIMESTAMP
                """)) {
            statement.setInt(1, traccarUserId);
            statement.setLong(2, invitationId);
            if (statement.executeUpdate() != 1) {
                throw new SecurityException("Invitation state changed during activation");
            }
        }
    }

    private record InvitationAcceptance(
            long id, long customerId, String email, TraklRole role, Integer invitedByUserId) {
    }

    private static String lockEligibleCustomer(Connection connection, long customerId) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT customer_type, status, root_group_id
                FROM trakl_customers
                WHERE id = ?
                FOR UPDATE
                """)) {
            statement.setLong(1, customerId);
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next() || !"ACTIVE".equals(resultSet.getString("status"))
                        || resultSet.getObject("root_group_id") == null) {
                    throw new SecurityException(
                            "Only active customers with a verified root group can receive invitations");
                }
                try (var entitlement = connection.prepareStatement("""
                        SELECT 1
                        FROM trakl_entitlements
                        WHERE customer_id = ? AND status = 'ACTIVE'
                          AND starts_at <= CURRENT_TIMESTAMP
                          AND (ends_at IS NULL OR ends_at > CURRENT_TIMESTAMP)
                        """)) {
                    entitlement.setLong(1, customerId);
                    try (var active = entitlement.executeQuery()) {
                        if (!active.next()) {
                            throw new SecurityException("Customer does not have an active TRAKL entitlement");
                        }
                    }
                }
                return resultSet.getString("customer_type");
            }
        }
    }

    private static void validateRole(String customerType, TraklRole role, Set<Long> resourceIds) {
        boolean valid = switch (role) {
            case RETAIL_OWNER -> "RETAIL".equals(customerType) && resourceIds.isEmpty();
            case FLEET_OWNER -> "FLEET".equals(customerType) && resourceIds.isEmpty();
            case FLEET_MANAGER -> "FLEET".equals(customerType) && resourceIds.isEmpty();
            case FLEET_OPERATOR -> "FLEET".equals(customerType) && resourceIds.isEmpty();
            case FAMILY_GUARDIAN -> "FAMILY".equals(customerType) && !resourceIds.isEmpty();
        };
        if (!valid) {
            throw new SecurityException("Invitation role or resource scope does not match customer type");
        }
    }

    private static void verifyActiveResources(
            Connection connection, long customerId, Set<Long> resourceIds) throws SQLException {
        if (resourceIds.isEmpty()) {
            return;
        }
        try (var statement = connection.prepareStatement("""
                SELECT COUNT(*)
                FROM trakl_customer_resources
                WHERE customer_id = ? AND status = 'ACTIVE'
                  AND resource_type = 'DEVICE' AND id = ?
                """)) {
            for (long resourceId : resourceIds) {
                statement.setLong(1, customerId);
                statement.setLong(2, resourceId);
                try (var resultSet = statement.executeQuery()) {
                    resultSet.next();
                    if (resultSet.getLong(1) != 1) {
                        throw new SecurityException("Invitation resource is not active within this customer");
                    }
                }
            }
        }
    }

    private static void validateRequest(
            long customerId, String email, TraklRole role, String tokenHash,
            Instant expiresAt, Set<Long> resourceIds) {
        if (customerId <= 0 || email == null || email.isBlank() || email.length() > 320
                || role == null || tokenHash == null || !tokenHash.matches("[0-9a-f]{64}")
                || expiresAt == null || !expiresAt.isAfter(Instant.now())
                || resourceIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new IllegalArgumentException("Invalid TRAKL invitation details");
        }
    }
}
