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
        return createInvitation(
                customerId, email, role, tokenHash, invitedByUserId, expiresAt, resourceIds, false, false);
    }

    public long createInvitation(
            long customerId, String email, TraklRole role, String tokenHash,
            Integer invitedByUserId, Instant expiresAt, Set<Long> resourceIds,
            boolean operatorAdminEnabled, boolean vehicleCommandEnabled) {
        Set<Long> resources = resourceIds == null ? Set.of() : new HashSet<>(resourceIds);
        validateRequest(customerId, email, role, tokenHash, expiresAt, resources);

        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                String customerType = lockEligibleCustomer(connection, customerId);
                validateRole(
                        connection, customerId, customerType, role, resources, invitedByUserId,
                        operatorAdminEnabled, vehicleCommandEnabled);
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
                            invited_by_user_id, expires_at, operator_admin_enabled, vehicle_command_enabled
                        ) VALUES (?, ?, ?, 'PENDING', ?, ?, ?, ?, ?)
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
                    statement.setBoolean(7, operatorAdminEnabled);
                    statement.setBoolean(8, vehicleCommandEnabled);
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

                if (role == TraklRole.FLEET_OPERATOR) {
                    insertOperatorInvitationAudit(
                            connection, customerId, invitedByUserId, invitationId,
                            "FLEET_OPERATOR_INVITATION_CREATED", "Fleet operator invitation issued");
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
                validateRole(connection, invitation.customerId(), customerType, invitation.role(),
                        loadInvitationResourceIds(connection, invitation.id()), invitation.invitedByUserId(),
                        invitation.operatorAdminEnabled(), invitation.vehicleCommandEnabled());
                verifyInvitedUser(connection, traccarUserId, invitation.email());

                long membershipId = insertMembership(connection, invitation, traccarUserId);
                copyInvitationGrants(connection, invitation, membershipId);
                markInvitationAccepted(connection, invitation.id(), traccarUserId);
                if (invitation.role() == TraklRole.FLEET_OPERATOR) {
                    insertOperatorInvitationAudit(
                            connection, invitation.customerId(), traccarUserId, membershipId,
                            "FLEET_OPERATOR_INVITATION_ACCEPTED", "Fleet operator invitation accepted");
                }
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
                SELECT id, customer_id, email, role, invited_by_user_id, operator_admin_enabled, vehicle_command_enabled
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
                        invitedByUserId, resultSet.getBoolean("operator_admin_enabled"),
                        resultSet.getBoolean("vehicle_command_enabled"));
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
                INSERT INTO trakl_memberships (
                    customer_id, traccar_user_id, role, status, operator_admin_enabled, vehicle_command_enabled
                ) VALUES (?, ?, ?, 'ACTIVE', ?, ?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, invitation.customerId());
            statement.setInt(2, traccarUserId);
            statement.setString(3, invitation.role().name());
            statement.setBoolean(4, invitation.operatorAdminEnabled());
            statement.setBoolean(5, invitation.vehicleCommandEnabled());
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

    private static void insertOperatorInvitationAudit(
            Connection connection, long customerId, Integer actorUserId,
            long targetId, String eventType, String reason) throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO trakl_audit_events (
                    customer_id, actor_user_id, event_type, target_type, target_id, reason
                ) VALUES (?, ?, ?, ?, ?, ?)
                """)) {
            statement.setLong(1, customerId);
            if (actorUserId == null) {
                statement.setNull(2, Types.INTEGER);
            } else {
                statement.setInt(2, actorUserId);
            }
            statement.setString(3, eventType);
            statement.setString(4, "FLEET_OPERATOR_INVITATION_CREATED".equals(eventType)
                    ? "INVITATION" : "MEMBERSHIP");
            statement.setString(5, Long.toString(targetId));
            statement.setString(6, reason);
            statement.executeUpdate();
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
            long id, long customerId, String email, TraklRole role, Integer invitedByUserId,
            boolean operatorAdminEnabled, boolean vehicleCommandEnabled) {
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

    private static void validateRole(
            Connection connection, long customerId, String customerType, TraklRole role,
            Set<Long> resourceIds, Integer invitedByUserId,
            boolean operatorAdminEnabled, boolean vehicleCommandEnabled) throws SQLException {
        boolean valid = switch (role) {
            case RETAIL_OWNER, FLEET_OWNER -> false;
            case FLEET_MANAGER -> "FLEET".equals(customerType) && resourceIds.isEmpty()
                    && isActiveFleetOwner(connection, customerId, invitedByUserId);
            case FLEET_OPERATOR -> "FLEET".equals(customerType) && resourceIds.isEmpty()
                    && hasActiveOperatorService(connection, customerId)
                    && isAuthorizedOperatorInviter(connection, customerId, invitedByUserId);
            case FAMILY_GUARDIAN -> !vehicleCommandEnabled && "FAMILY".equals(customerType) && !resourceIds.isEmpty();
        };
        if (!valid || (operatorAdminEnabled || vehicleCommandEnabled) && role != TraklRole.FLEET_MANAGER) {
            throw new SecurityException("Invitation role, inviter authority or service entitlement is invalid");
        }
    }

    private static boolean isActiveFleetOwner(
            Connection connection, long customerId, Integer invitedByUserId) throws SQLException {
        if (invitedByUserId == null) {
            return false;
        }
        try (var statement = connection.prepareStatement("""
                SELECT 1 FROM trakl_memberships
                WHERE customer_id = ? AND traccar_user_id = ?
                  AND role = 'FLEET_OWNER' AND status = 'ACTIVE'
                """)) {
            statement.setLong(1, customerId);
            statement.setInt(2, invitedByUserId);
            try (var resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private static boolean isAuthorizedOperatorInviter(
            Connection connection, long customerId, Integer invitedByUserId) throws SQLException {
        if (invitedByUserId == null) {
            return false;
        }
        try (var statement = connection.prepareStatement("""
                SELECT 1 FROM trakl_memberships
                WHERE customer_id = ? AND traccar_user_id = ? AND status = 'ACTIVE'
                  AND (role = 'FLEET_OWNER'
                       OR (role = 'FLEET_MANAGER' AND operator_admin_enabled = TRUE))
                """)) {
            statement.setLong(1, customerId);
            statement.setInt(2, invitedByUserId);
            try (var resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private static boolean hasActiveOperatorService(Connection connection, long customerId) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT 1
                FROM trakl_entitlements e
                WHERE e.customer_id = ? AND e.product_code = 'FLEET_OPERATOR_SERVICE'
                  AND e.status = 'ACTIVE'
                  AND e.starts_at <= CURRENT_TIMESTAMP
                  AND (e.ends_at IS NULL OR e.ends_at > CURRENT_TIMESTAMP)
                  AND e.vehicle_limit > 0
                  AND e.vehicle_limit >= (
                      SELECT COUNT(*) FROM trakl_customer_resources r
                      WHERE r.customer_id = e.customer_id
                        AND r.status = 'ACTIVE' AND r.resource_type = 'DEVICE'
                  )
                  AND (
                      SELECT COUNT(*) FROM trakl_entitlements active_operator
                      WHERE active_operator.customer_id = e.customer_id
                        AND active_operator.product_code = 'FLEET_OPERATOR_SERVICE'
                        AND active_operator.status = 'ACTIVE'
                        AND active_operator.starts_at <= CURRENT_TIMESTAMP
                        AND (active_operator.ends_at IS NULL OR active_operator.ends_at > CURRENT_TIMESTAMP)
                  ) = 1
                """)) {
            statement.setLong(1, customerId);
            try (var resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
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
