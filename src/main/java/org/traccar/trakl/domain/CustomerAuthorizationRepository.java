package org.traccar.trakl.domain;

import jakarta.inject.Inject;
import java.sql.SQLException;
import javax.sql.DataSource;

public final class CustomerAuthorizationRepository {

    private static final String FIND_AUTHORIZATION_SNAPSHOT = """
            SELECT r.resource_type,
                   EXISTS (SELECT 1 FROM trakl_entitlements e WHERE e.customer_id = r.customer_id
                     AND e.status = 'ACTIVE' AND e.starts_at <= CURRENT_TIMESTAMP
                     AND (e.ends_at IS NULL OR e.ends_at > CURRENT_TIMESTAMP)) AS has_active_entitlement,
                   EXISTS (SELECT 1 FROM trakl_memberships m WHERE m.id = ?
                     AND m.customer_id = r.customer_id AND m.traccar_user_id = ? AND m.role = ?
                     AND m.status = 'ACTIVE') AS has_active_membership,
                   EXISTS (SELECT 1 FROM trakl_membership_resource_grants g WHERE g.membership_id = ?
                     AND g.customer_id = r.customer_id AND g.resource_id = r.id
                     AND g.revoked_at IS NULL AND g.granted_at <= CURRENT_TIMESTAMP) AS has_active_grant,
                   (SELECT COUNT(*) FROM trakl_entitlements oe WHERE oe.customer_id = r.customer_id
                     AND oe.product_code = 'FLEET_OPERATOR_SERVICE' AND oe.status = 'ACTIVE'
                     AND oe.starts_at <= CURRENT_TIMESTAMP
                     AND (oe.ends_at IS NULL OR oe.ends_at > CURRENT_TIMESTAMP)) = 1
                   AND EXISTS (SELECT 1 FROM trakl_entitlements oe WHERE oe.customer_id = r.customer_id
                     AND oe.product_code = 'FLEET_OPERATOR_SERVICE' AND oe.status = 'ACTIVE'
                     AND oe.starts_at <= CURRENT_TIMESTAMP
                     AND (oe.ends_at IS NULL OR oe.ends_at > CURRENT_TIMESTAMP)
                     AND oe.vehicle_limit > 0 AND oe.vehicle_limit >= (
                       SELECT COUNT(*) FROM trakl_customer_resources fr WHERE fr.customer_id = r.customer_id
                         AND fr.status = 'ACTIVE' AND fr.resource_type = 'DEVICE')) AS has_active_operator_service,
                   EXISTS (SELECT 1 FROM trakl_memberships m WHERE m.id = ?
                     AND m.customer_id = r.customer_id AND m.role = 'FLEET_MANAGER'
                     AND m.status = 'ACTIVE' AND m.vehicle_command_enabled = TRUE)
                     AS manager_vehicle_command_enabled
            FROM trakl_customer_resources r
            WHERE r.id = ? AND r.customer_id = ? AND r.status = 'ACTIVE'
            """;

    private final DataSource dataSource;

    @Inject
    public CustomerAuthorizationRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public CustomerAuthorizationSnapshot findSnapshot(
            long membershipId, int traccarUserId, TraklRole role, long customerId, long resourceId) {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement(FIND_AUTHORIZATION_SNAPSHOT)) {
            statement.setLong(1, membershipId);
            statement.setInt(2, traccarUserId);
            statement.setString(3, role.name());
            statement.setLong(4, membershipId);
            statement.setLong(5, membershipId);
            statement.setLong(6, resourceId);
            statement.setLong(7, customerId);
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return null;
                }
                return new CustomerAuthorizationSnapshot(
                        resultSet.getString("resource_type"),
                        resultSet.getBoolean("has_active_membership"),
                        resultSet.getBoolean("has_active_entitlement"),
                        resultSet.getBoolean("has_active_grant"),
                        resultSet.getBoolean("has_active_operator_service"),
                        resultSet.getBoolean("manager_vehicle_command_enabled"));
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to resolve TRAKL authorization state", error);
        }
    }
}
