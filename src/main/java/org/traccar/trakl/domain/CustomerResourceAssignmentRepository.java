package org.traccar.trakl.domain;

import jakarta.inject.Inject;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Collections;
import java.util.Set;
import javax.sql.DataSource;

public final class CustomerResourceAssignmentRepository {

    private final DataSource dataSource;

    @Inject
    public CustomerResourceAssignmentRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public boolean containsTraklOwnedResources(Set<Long> deviceIds, Set<Long> groupIds) {
        if (deviceIds.isEmpty() && groupIds.isEmpty()) {
            return false;
        }
        StringBuilder sql = new StringBuilder();
        if (!deviceIds.isEmpty()) {
            sql.append("SELECT 1 FROM trakl_customer_resources WHERE device_id IN (")
                    .append(String.join(",", Collections.nCopies(deviceIds.size(), "?")))
                    .append(")");
        }
        if (!groupIds.isEmpty()) {
            if (!sql.isEmpty()) {
                sql.append(" UNION ALL ");
            }
            sql.append("SELECT 1 FROM trakl_customers WHERE root_group_id IN (")
                    .append(String.join(",", java.util.Collections.nCopies(groupIds.size(), "?")))
                    .append(")");
        }
        sql.append(" LIMIT 1");
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement(sql.toString())) {
            int index = 1;
            for (long id : deviceIds) {
                statement.setLong(index++, id);
            }
            for (long id : groupIds) {
                statement.setLong(index++, id);
            }
            try (var resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to resolve TRAKL resource ownership", error);
        }
    }

    public boolean isTraklDevice(int deviceId) {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement("""
                        SELECT 1
                        FROM trakl_customer_resources
                        WHERE device_id = ?
                        LIMIT 1
                        """)) {
            statement.setInt(1, deviceId);
            try (var resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        } catch (SQLException error) {
            throw new IllegalStateException("Failed to resolve TRAKL device assignment", error);
        }
    }

    public long assignDevice(long customerId, int deviceId) {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                TraklCustomerType customerType = lockActiveCustomer(connection, customerId);
                Long existingResourceId = findCurrentResource(connection, customerId, deviceId);
                if (existingResourceId != null) {
                    connection.commit();
                    return existingResourceId;
                }

                if (isAssignedToAnotherCustomer(connection, deviceId)) {
                    throw new SecurityException("Device is already assigned to another TRAKL customer");
                }

                if (!hasActiveEntitlement(connection, customerId)) {
                    throw new SecurityException("Customer does not have an active entitlement");
                }

                if (customerType != TraklCustomerType.FAMILY) {
                    Integer vehicleLimit = customerType == TraklCustomerType.FLEET
                            ? findActiveVehicleLimit(connection, customerId) : 1;
                    if (vehicleLimit == null || vehicleLimit <= 0) {
                        throw new SecurityException("Fleet entitlement has no valid vehicle limit");
                    }
                    int effectiveLimit = customerType == TraklCustomerType.RETAIL ? 1 : vehicleLimit;
                    int activeDeviceCount = countActiveDevices(connection, customerId);
                    if (activeDeviceCount >= effectiveLimit) {
                        throw new SecurityException("Customer vehicle entitlement limit has been reached");
                    }
                }

                long resourceId = insertDeviceResource(connection, customerId, deviceId);
                connection.commit();
                return resourceId;
            } catch (SQLException | RuntimeException error) {
                connection.rollback();
                throw error;
            }
        } catch (SQLException error) {
            if ("23505".equals(error.getSQLState())) {
                throw new SecurityException("Device is already assigned to an active TRAKL customer", error);
            }
            throw new IllegalStateException("Failed to assign TRAKL device resource", error);
        }
    }

    private static TraklCustomerType lockActiveCustomer(Connection connection, long customerId)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT customer_type
                FROM trakl_customers
                WHERE id = ? AND status = 'ACTIVE'
                FOR UPDATE
                """)) {
            statement.setLong(1, customerId);
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SecurityException("TRAKL customer is missing or inactive");
                }
                return TraklCustomerType.valueOf(resultSet.getString("customer_type"));
            }
        }
    }

    private static Long findCurrentResource(Connection connection, long customerId, int deviceId)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT id
                FROM trakl_customer_resources
                WHERE customer_id = ? AND device_id = ? AND status = 'ACTIVE'
                """)) {
            statement.setLong(1, customerId);
            statement.setInt(2, deviceId);
            try (var resultSet = statement.executeQuery()) {
                return resultSet.next() ? resultSet.getLong("id") : null;
            }
        }
    }

    private static boolean isAssignedToAnotherCustomer(Connection connection, int deviceId)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT 1
                FROM trakl_customer_resources
                WHERE device_id = ? AND status = 'ACTIVE'
                """)) {
            statement.setInt(1, deviceId);
            try (var resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private static boolean hasActiveEntitlement(Connection connection, long customerId)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT 1
                FROM trakl_entitlements
                WHERE customer_id = ?
                  AND status = 'ACTIVE'
                  AND starts_at <= CURRENT_TIMESTAMP
                  AND (ends_at IS NULL OR ends_at > CURRENT_TIMESTAMP)
                """)) {
            statement.setLong(1, customerId);
            try (var resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private static Integer findActiveVehicleLimit(Connection connection, long customerId)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT MAX(vehicle_limit) AS vehicle_limit
                FROM trakl_entitlements
                WHERE customer_id = ?
                  AND status = 'ACTIVE'
                  AND starts_at <= CURRENT_TIMESTAMP
                  AND (ends_at IS NULL OR ends_at > CURRENT_TIMESTAMP)
                """)) {
            statement.setLong(1, customerId);
            try (var resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return null;
                }
                int value = resultSet.getInt("vehicle_limit");
                return resultSet.wasNull() ? null : value;
            }
        }
    }

    private static int countActiveDevices(Connection connection, long customerId) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT COUNT(*) AS active_device_count
                FROM trakl_customer_resources
                WHERE customer_id = ?
                  AND resource_type = 'DEVICE'
                  AND status = 'ACTIVE'
                """)) {
            statement.setLong(1, customerId);
            try (var resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getInt("active_device_count");
            }
        }
    }

    private static long insertDeviceResource(Connection connection, long customerId, int deviceId)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO trakl_customer_resources (customer_id, resource_type, device_id, status)
                VALUES (?, 'DEVICE', ?, 'ACTIVE')
                """, Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, customerId);
            statement.setInt(2, deviceId);
            statement.executeUpdate();
            try (var keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Device resource insert returned no generated ID");
                }
                return keys.getLong(1);
            }
        }
    }
}
