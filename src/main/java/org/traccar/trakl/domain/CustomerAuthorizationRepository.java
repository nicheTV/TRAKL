package org.traccar.trakl.domain;

import jakarta.inject.Inject;

import java.sql.SQLException;
import javax.sql.DataSource;

public final class CustomerAuthorizationRepository {

    private static final String FIND_ACTIVE_RESOURCE = """
            SELECT resource_type
            FROM trakl_customer_resources
            WHERE id = ?
              AND customer_id = ?
              AND status = 'ACTIVE'
            """;

    private static final String HAS_ACTIVE_GRANT = """
            SELECT 1
            FROM trakl_membership_resource_grants
            WHERE membership_id = ?
              AND customer_id = ?
              AND resource_id = ?
              AND revoked_at IS NULL
              AND granted_at <= CURRENT_TIMESTAMP
            """;

    private static final String HAS_ACTIVE_ENTITLEMENT = """
            SELECT 1
            FROM trakl_entitlements
            WHERE customer_id = ?
              AND status = 'ACTIVE'
              AND starts_at <= CURRENT_TIMESTAMP
              AND (ends_at IS NULL OR ends_at > CURRENT_TIMESTAMP)
            """;

    private final DataSource dataSource;

    @Inject
    public CustomerAuthorizationRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public String findActiveResourceType(long customerId, long resourceId) {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement(FIND_ACTIVE_RESOURCE)) {
            statement.setLong(1, resourceId);
            statement.setLong(2, customerId);
            try (var resultSet = statement.executeQuery()) {
                return resultSet.next() ? resultSet.getString("resource_type") : null;
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to resolve TRAKL resource", error);
        }
    }

    public boolean hasActiveGrant(long membershipId, long customerId, long resourceId) {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement(HAS_ACTIVE_GRANT)) {
            statement.setLong(1, membershipId);
            statement.setLong(2, customerId);
            statement.setLong(3, resourceId);
            try (var resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to resolve TRAKL resource grant", error);
        }
    }

    public boolean hasActiveEntitlement(long customerId) {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement(HAS_ACTIVE_ENTITLEMENT)) {
            statement.setLong(1, customerId);
            try (var resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to resolve TRAKL entitlement", error);
        }
    }
}
