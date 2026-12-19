package org.traccar.trakl.domain;

import jakarta.inject.Inject;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

public final class FleetOperatorManagementRepository {

    private final DataSource dataSource;

    @Inject
    public FleetOperatorManagementRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public List<TraklFleetOperatorSummary> findActiveOperators(TraklCustomerContext actor) {
        try (var connection = dataSource.getConnection()) {
            verifyAuthorizedActorForListing(connection, actor);
            try (var statement = connection.prepareStatement("""
                        SELECT m.id AS membership_id, u.name, u.email, m.created_at
                        FROM trakl_memberships m
                        INNER JOIN tc_users u ON u.id = m.traccar_user_id
                        WHERE m.customer_id = ? AND m.role = 'FLEET_OPERATOR' AND m.status = 'ACTIVE'
                          AND EXISTS (
                            SELECT 1
                            FROM trakl_memberships a
                            INNER JOIN trakl_customers c ON c.id = a.customer_id
                            WHERE a.id = ? AND a.customer_id = m.customer_id
                              AND a.traccar_user_id = ? AND a.status = 'ACTIVE'
                              AND c.customer_type = 'FLEET' AND c.status = 'ACTIVE'
                              AND (a.role = 'FLEET_OWNER'
                                   OR (a.role = 'FLEET_MANAGER' AND a.operator_admin_enabled = TRUE))
                          )
                        ORDER BY u.name, m.id
                        """)) {
                statement.setLong(1, actor.customerId());
                statement.setLong(2, actor.membershipId());
                statement.setInt(3, actor.traccarUserId());
                try (var resultSet = statement.executeQuery()) {
                    List<TraklFleetOperatorSummary> operators = new ArrayList<>();
                    while (resultSet.next()) {
                        Timestamp joinedAt = resultSet.getTimestamp("created_at");
                        operators.add(new TraklFleetOperatorSummary(
                                resultSet.getLong("membership_id"),
                                resultSet.getString("name"),
                                resultSet.getString("email"),
                                joinedAt.toInstant()));
                    }
                    return List.copyOf(operators);
                }
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to list TRAKL fleet operators", error);
        }
    }

    public void revokeOperator(
            TraklCustomerContext actor, long operatorMembershipId, String reason) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                verifyAuthorizedActor(connection, actor);
                verifyActiveOperator(connection, actor.customerId(), operatorMembershipId);
                try (var statement = connection.prepareStatement("""
                        UPDATE trakl_memberships
                        SET status = 'REVOKED', revoked_at = CURRENT_TIMESTAMP
                        WHERE id = ? AND customer_id = ?
                          AND role = 'FLEET_OPERATOR' AND status = 'ACTIVE'
                        """)) {
                    statement.setLong(1, operatorMembershipId);
                    statement.setLong(2, actor.customerId());
                    if (statement.executeUpdate() != 1) {
                        throw new SecurityException("Active operator membership was not found");
                    }
                }
                try (var statement = connection.prepareStatement("""
                        INSERT INTO trakl_audit_events (
                            customer_id, actor_user_id, event_type, target_type, target_id, reason
                        ) VALUES (?, ?, 'FLEET_OPERATOR_MEMBERSHIP_REVOKED', 'MEMBERSHIP', ?, ?)
                        """)) {
                    statement.setLong(1, actor.customerId());
                    statement.setInt(2, actor.traccarUserId());
                    statement.setString(3, Long.toString(operatorMembershipId));
                    statement.setString(4, reason);
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException | RuntimeException error) {
                connection.rollback();
                throw error;
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to revoke TRAKL fleet operator", error);
        }
    }

    private static void verifyAuthorizedActorForListing(Connection connection, TraklCustomerContext actor)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT 1
                FROM trakl_memberships a
                INNER JOIN trakl_customers c ON c.id = a.customer_id
                WHERE a.id = ? AND a.customer_id = ? AND a.traccar_user_id = ?
                  AND a.status = 'ACTIVE' AND c.customer_type = 'FLEET' AND c.status = 'ACTIVE'
                  AND (a.role = 'FLEET_OWNER'
                       OR (a.role = 'FLEET_MANAGER' AND a.operator_admin_enabled = TRUE))
                """)) {
            statement.setLong(1, actor.membershipId());
            statement.setLong(2, actor.customerId());
            statement.setInt(3, actor.traccarUserId());
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SecurityException("Operator administration is not delegated to this membership");
                }
            }
        }
    }

    private static void verifyAuthorizedActor(Connection connection, TraklCustomerContext actor)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT 1
                FROM trakl_memberships a
                INNER JOIN trakl_customers c ON c.id = a.customer_id
                WHERE a.id = ? AND a.customer_id = ? AND a.traccar_user_id = ?
                  AND a.status = 'ACTIVE' AND c.customer_type = 'FLEET' AND c.status = 'ACTIVE'
                  AND (a.role = 'FLEET_OWNER'
                       OR (a.role = 'FLEET_MANAGER' AND a.operator_admin_enabled = TRUE))
                FOR UPDATE
                """)) {
            statement.setLong(1, actor.membershipId());
            statement.setLong(2, actor.customerId());
            statement.setInt(3, actor.traccarUserId());
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SecurityException(
                            "Only the fleet owner or a delegated operator administrator may remove operators");
                }
            }
        }
    }

    private static void verifyActiveOperator(
            Connection connection, long customerId, long operatorMembershipId) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT 1
                FROM trakl_memberships
                WHERE id = ? AND customer_id = ?
                  AND role = 'FLEET_OPERATOR' AND status = 'ACTIVE'
                FOR UPDATE
                """)) {
            statement.setLong(1, operatorMembershipId);
            statement.setLong(2, customerId);
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SecurityException("Target is not an active operator in this fleet");
                }
            }
        }
    }
}
