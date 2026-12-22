package org.traccar.trakl.domain;

import jakarta.inject.Inject;
import java.sql.SQLException;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import javax.sql.DataSource;

public final class TraklReportDeviceAuthorizationRepository {

    private static final String FIND_AUTHORIZED_DEVICE_IDS = """
            SELECT r.device_id
            FROM trakl_customer_resources r
            INNER JOIN trakl_customers c ON c.id = r.customer_id
            INNER JOIN trakl_memberships m ON m.id = ?
              AND m.customer_id = c.id
              AND m.traccar_user_id = ?
              AND m.role = ?
              AND m.status = 'ACTIVE'
            WHERE r.customer_id = ?
              AND r.resource_type = 'DEVICE'
              AND r.status = 'ACTIVE'
              AND r.device_id IS NOT NULL
              AND c.status = 'ACTIVE'
              AND c.customer_type = ?
              AND EXISTS (
                SELECT 1 FROM trakl_entitlements e
                WHERE e.customer_id = c.id
                  AND e.status = 'ACTIVE'
                  AND e.starts_at <= CURRENT_TIMESTAMP
                  AND (e.ends_at IS NULL OR e.ends_at > CURRENT_TIMESTAMP)
              )
              AND (
                m.role <> 'FAMILY_GUARDIAN'
                OR EXISTS (
                  SELECT 1 FROM trakl_membership_resource_grants g
                  WHERE g.membership_id = m.id
                    AND g.customer_id = c.id
                    AND g.resource_id = r.id
                    AND g.revoked_at IS NULL
                    AND g.granted_at <= CURRENT_TIMESTAMP
                )
              )
              AND (
                m.role <> 'FLEET_OPERATOR'
                OR (
                  (SELECT COUNT(*) FROM trakl_entitlements oe
                   WHERE oe.customer_id = c.id
                     AND oe.product_code = 'FLEET_OPERATOR_SERVICE'
                     AND oe.status = 'ACTIVE'
                     AND oe.starts_at <= CURRENT_TIMESTAMP
                     AND (oe.ends_at IS NULL OR oe.ends_at > CURRENT_TIMESTAMP)) = 1
                  AND EXISTS (
                    SELECT 1 FROM trakl_entitlements oe
                    WHERE oe.customer_id = c.id
                      AND oe.product_code = 'FLEET_OPERATOR_SERVICE'
                      AND oe.status = 'ACTIVE'
                      AND oe.starts_at <= CURRENT_TIMESTAMP
                      AND (oe.ends_at IS NULL OR oe.ends_at > CURRENT_TIMESTAMP)
                      AND oe.vehicle_limit > 0
                      AND oe.vehicle_limit >= (
                        SELECT COUNT(*) FROM trakl_customer_resources fr
                        WHERE fr.customer_id = c.id
                          AND fr.resource_type = 'DEVICE'
                          AND fr.status = 'ACTIVE'
                      )
                  )
                )
              )
              AND m.role IN (
                'RETAIL_OWNER', 'FLEET_OWNER', 'FLEET_MANAGER',
                'FLEET_OPERATOR', 'FAMILY_GUARDIAN'
              )
            """;

    private final DataSource dataSource;

    @Inject
    public TraklReportDeviceAuthorizationRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public Set<Long> findAuthorizedDeviceIds(TraklCustomerContext context) {
        if (context == null) {
            throw new SecurityException("An active TRAKL customer context is required for reports");
        }
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement(FIND_AUTHORIZED_DEVICE_IDS)) {
            statement.setLong(1, context.membershipId());
            statement.setInt(2, context.traccarUserId());
            statement.setString(3, context.role().name());
            statement.setLong(4, context.customerId());
            statement.setString(5, context.customerType().name());
            try (var resultSet = statement.executeQuery()) {
                Set<Long> result = new HashSet<>();
                while (resultSet.next()) {
                    result.add(resultSet.getLong("device_id"));
                }
                return Set.copyOf(result);
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to resolve TRAKL report device authorization", error);
        }
    }
}
