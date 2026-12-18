package org.traccar.trakl.domain;

import jakarta.inject.Inject;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

public final class FleetManagerDelegationRepository {

    private final DataSource dataSource;

    @Inject
    public FleetManagerDelegationRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public List<TraklFleetManagerSummary> findActiveManagers(long customerId) {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement("""
                        SELECT m.id AS membership_id, u.name, u.email,
                               m.operator_admin_enabled, m.vehicle_command_enabled
                        FROM trakl_memberships m
                        INNER JOIN tc_users u ON u.id = m.traccar_user_id
                        WHERE m.customer_id = ? AND m.role = 'FLEET_MANAGER' AND m.status = 'ACTIVE'
                        ORDER BY u.name, m.id
                        """)) {
            statement.setLong(1, customerId);
            try (var resultSet = statement.executeQuery()) {
                List<TraklFleetManagerSummary> managers = new ArrayList<>();
                while (resultSet.next()) {
                    managers.add(new TraklFleetManagerSummary(
                            resultSet.getLong("membership_id"),
                            resultSet.getString("name"),
                            resultSet.getString("email"),
                            resultSet.getBoolean("operator_admin_enabled"),
                            resultSet.getBoolean("vehicle_command_enabled")));
                }
                return List.copyOf(managers);
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to list TRAKL fleet managers", error);
        }
    }

    public void setOperatorAdministration(
            TraklCustomerContext actor, long managerMembershipId, boolean enabled, String reason) {
        updateCapability(actor, managerMembershipId, enabled, reason, true);
    }

    public void setVehicleCommandAuthority(
            TraklCustomerContext actor, long managerMembershipId, boolean enabled, String reason) {
        updateCapability(actor, managerMembershipId, enabled, reason, false);
    }

    private void updateCapability(
            TraklCustomerContext actor, long managerMembershipId, boolean enabled,
            String reason, boolean operatorAdmin) {
        String column = operatorAdmin ? "operator_admin_enabled" : "vehicle_command_enabled";
        String event = operatorAdmin
                ? (enabled ? "FLEET_MANAGER_OPERATOR_ADMIN_ENABLED" : "FLEET_MANAGER_OPERATOR_ADMIN_DISABLED")
                : (enabled ? "FLEET_MANAGER_VEHICLE_COMMAND_ENABLED" : "FLEET_MANAGER_VEHICLE_COMMAND_DISABLED");

        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                verifyFleetOwner(connection, actor);
                verifyActiveManager(connection, actor.customerId(), managerMembershipId);
                if (enabled) {
                    verifyActiveEntitlement(connection, actor.customerId());
                }

                String updateSql = "UPDATE trakl_memberships SET " + column
                        + " = ? WHERE id = ? AND customer_id = ?"
                        + " AND role = 'FLEET_MANAGER' AND status = 'ACTIVE'";
                try (var statement = connection.prepareStatement(updateSql)) {
                    statement.setBoolean(1, enabled);
                    statement.setLong(2, managerMembershipId);
                    statement.setLong(3, actor.customerId());
                    if (statement.executeUpdate() != 1) {
                        throw new SecurityException("Active fleet manager membership was not found");
                    }
                }

                try (var statement = connection.prepareStatement("""
                        INSERT INTO trakl_audit_events (
                            customer_id, actor_user_id, event_type, target_type, target_id, reason
                        ) VALUES (?, ?, ?, 'MEMBERSHIP', ?, ?)
                        """)) {
                    statement.setLong(1, actor.customerId());
                    statement.setInt(2, actor.traccarUserId());
                    statement.setString(3, event);
                    statement.setString(4, Long.toString(managerMembershipId));
                    statement.setString(5, reason);
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException | RuntimeException error) {
                connection.rollback();
                throw error;
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to update fleet manager capability", error);
        }
    }

    private static void verifyFleetOwner(Connection connection, TraklCustomerContext actor) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT 1
                FROM trakl_memberships m
                INNER JOIN trakl_customers c ON c.id = m.customer_id
                WHERE m.id = ? AND m.customer_id = ? AND m.traccar_user_id = ?
                  AND m.role = 'FLEET_OWNER' AND m.status = 'ACTIVE'
                  AND c.customer_type = 'FLEET' AND c.status = 'ACTIVE'
                FOR UPDATE
                """)) {
            statement.setLong(1, actor.membershipId());
            statement.setLong(2, actor.customerId());
            statement.setInt(3, actor.traccarUserId());
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SecurityException("Only the active fleet owner may delegate manager capabilities");
                }
            }
        }
    }

    private static void verifyActiveEntitlement(Connection connection, long customerId) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT 1
                FROM trakl_entitlements
                WHERE customer_id = ? AND status = 'ACTIVE'
                  AND starts_at <= CURRENT_TIMESTAMP
                  AND (ends_at IS NULL OR ends_at > CURRENT_TIMESTAMP)
                LIMIT 1
                """)) {
            statement.setLong(1, customerId);
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SecurityException("An active TRAKL entitlement is required to grant manager authority");
                }
            }
        }
    }

    private static void verifyActiveManager(
            Connection connection, long customerId, long managerMembershipId) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT 1
                FROM trakl_memberships
                WHERE id = ? AND customer_id = ?
                  AND role = 'FLEET_MANAGER' AND status = 'ACTIVE'
                FOR UPDATE
                """)) {
            statement.setLong(1, managerMembershipId);
            statement.setLong(2, customerId);
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SecurityException("Target is not an active manager in this fleet");
                }
            }
        }
    }
}
