package org.traccar.trakl.domain;

import jakarta.inject.Inject;
import java.sql.SQLException;
import javax.sql.DataSource;

public final class CustomerAuthorizationRepository {

    private static final String FIND_AUTHORIZATION_SNAPSHOT = """
            SELECT r.resource_type,
                   EXISTS (
                       SELECT 1
                       FROM trakl_entitlements e
                       WHERE e.customer_id = r.customer_id
                         AND e.status = 'ACTIVE'
                         AND e.starts_at <= CURRENT_TIMESTAMP
                         AND (e.ends_at IS NULL OR e.ends_at > CURRENT_TIMESTAMP)
                   ) AS has_active_entitlement,
                   EXISTS (
                       SELECT 1
                       FROM trakl_membership_resource_grants g
                       WHERE g.membership_id = ?
                         AND g.customer_id = r.customer_id
                         AND g.resource_id = r.id
                         AND g.revoked_at IS NULL
                         AND g.granted_at <= CURRENT_TIMESTAMP
                   ) AS has_active_grant,
                   EXISTS (
                       SELECT 1 FROM trakl_operator_tracking_grants og
                       WHERE og.membership_id = ? AND og.customer_id = r.customer_id
                         AND og.resource_id = r.id AND og.status = 'ACTIVE'
                         AND og.revoked_at IS NULL AND og.granted_at <= CURRENT_TIMESTAMP
                   ) AS has_trakl_approved_operator_tracking
            FROM trakl_customer_resources r
            WHERE r.id = ?
              AND r.customer_id = ?
              AND r.status = 'ACTIVE'
            """;

    private final DataSource dataSource;

    @Inject
    public CustomerAuthorizationRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public CustomerAuthorizationSnapshot findSnapshot(
            long membershipId, long customerId, long resourceId) {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement(FIND_AUTHORIZATION_SNAPSHOT)) {
            statement.setLong(1, membershipId);
            statement.setLong(2, membershipId);
            statement.setLong(3, resourceId);
            statement.setLong(4, customerId);
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return null;
                }
                return new CustomerAuthorizationSnapshot(
                        resultSet.getString("resource_type"),
                        resultSet.getBoolean("has_active_entitlement"),
                        resultSet.getBoolean("has_active_grant"),
                        resultSet.getBoolean("has_trakl_approved_operator_tracking"));
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to resolve TRAKL authorization state", error);
        }
    }
}
